package social.tbone.nostr.relay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import social.tbone.Tunables
import social.tbone.nostr.Filter
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class RelayStatus { CONNECTING, CONNECTED, DISCONNECTED }

/**
 * Manages a set of [RelayConnection]s and multiplexes their messages into a
 * single [messages] flow.
 *
 * Subscriptions opened via [subscribe] are automatically re-sent to a relay
 * when it reconnects. Call [unsubscribe] or cancel the returned [Job] to stop.
 */
class RelayPool(
    private val scope: CoroutineScope,
    private var connectionFactory: (url: String) -> RelayConnection,
    // Keep optional parameters after (scope, connectionFactory) for existing callers.
    /** Optional sink so a diagnostics screen can report real pool numbers. */
    private val metrics: social.tbone.logging.StartupMetrics? = null,
    private val readOnly: Boolean = false,
) {
    private val connections = ConcurrentHashMap<String, RelayEntry>()
    private val activeSubscriptions = ConcurrentHashMap<String, Subscription>()
    // Cross-relay dedup for unscoped subscriptions: if 8 relays return the same
    // (subscriptionId, event.id), emit it once instead of fanning out 8 duplicates
    // to every repository and ViewModel collector. Scoped subscriptions (search,
    // bunker, geohash) keep per-relay delivery intact.
    private val dedupLock = Any()
    private val seenUnscopedEvents = object : LinkedHashMap<String, Unit>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>): Boolean =
            size > Tunables.RELAY_DEDUP_CACHE_SIZE
    }

    /**
     * Multiplexed relay messages.
     *
     * This used to be a plain suspending MutableSharedFlow, and every relay
     * collector published into it inline. That made the whole multiplexer run at
     * the speed of its slowest subscriber: one busy consumer — notifications
     * persisting a 24 h backfill, a steak ledger refresh, a quote batch — would
     * suspend the collector for *all* relays, the buffer would fill, and the
     * per-socket channels upstream (512 slots, `trySend`, so they cannot wait)
     * would start silently dropping messages while every socket still reported
     * CONNECTED. That is the "relays look connected but nothing ever arrives"
     * failure on a bad network, and it is why the feed could spin until the
     * 14 s watchdog gave up.
     *
     * DROP_OLDEST makes `emit` non-suspending: a slow consumer now loses its own
     * backlog instead of starving every other relay. Delivery is identical
     * whenever subscribers keep up, which is the normal case; the buffer is
     * still bounded, so overload costs dropped messages (counted below) rather
     * than unbounded memory.
     */
    private val mutableMessages = MutableSharedFlow<PoolMessage>(
        extraBufferCapacity = Tunables.RELAY_POOL_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val messages: SharedFlow<PoolMessage> = mutableMessages.asSharedFlow()

    private val _relayStatuses = MutableStateFlow<Map<String, RelayStatus>>(emptyMap())
    val relayStatuses: StateFlow<Map<String, RelayStatus>> = _relayStatuses.asStateFlow()

    // ── Diagnostics ─────────────────────────────────────────────────────────────
    // Counts EVENT/EOSE messages multiplexed out of the pool, dumped every 5s with
    // the active-subscription breakdown, so subscription leaks and event floods are
    // visible in logcat without a profiler.
    private val eventCounter = AtomicLong(0)
    private val eoseCounter = AtomicLong(0)
    /** Emissions that found the multiplexed buffer full and displaced the oldest entry. */
    private val droppedMessageCounter = AtomicLong(0)

    init {
        scope.launch {
            while (true) {
                delay(STATS_INTERVAL_MS)
                val events = eventCounter.getAndSet(0)
                val eose = eoseCounter.getAndSet(0)
                val dropped = droppedMessageCounter.getAndSet(0)
                if (events == 0L && activeSubscriptions.isEmpty() && dropped == 0L) continue
                val byLabel = activeSubscriptions.values
                    .groupingBy { it.label }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .joinToString(", ") { "${it.key}=${it.value}" }
                metrics?.relaySnapshot(
                    events = events,
                    dropped = dropped,
                    subscriptions = activeSubscriptions.size,
                    relays = _relayStatuses.value.count { it.value == RelayStatus.CONNECTED },
                )
                Timber.d(
                    "PoolStats: ${events / (STATS_INTERVAL_MS / 1000)} evt/s, " +
                        "${eose / (STATS_INTERVAL_MS / 1000)} eose/s, " +
                        "activeSubs=${activeSubscriptions.size} [$byLabel], " +
                        "relays=${connections.size}, dropped=$dropped",
                )
            }
        }
    }

    // ── Relay management ──────────────────────────────────────────────────────

    // Personal relays and temporary leases have independent ownership. Closing a
    // search/thread/tool must never disconnect a personal relay or another owner.
    private val personalRelays = mutableSetOf<String>()
    private val relayRefCounts = mutableMapOf<String, Int>()

    @Synchronized
    fun addRelay(url: String) {
        val normalized = normalize(url)
        if (!isValidRelayUrl(normalized) || connections.containsKey(normalized)) return
        val connection = connectionFactory(normalized)
        // Register before launching, so a fast connection cannot miss its entry.
        val job = scope.launch(start = CoroutineStart.LAZY) { connectWithRetry(normalized, connection) }
        connections[normalized] = RelayEntry(connection, job)
        _relayStatuses.update { it + (normalized to RelayStatus.CONNECTING) }
        job.start()
    }

    @Synchronized
    fun removeRelay(url: String) {
        val normalized = normalize(url)
        if (normalized in personalRelays || (relayRefCounts[normalized] ?: 0) > 0) return
        disconnect(normalized)
    }

    private fun disconnect(normalized: String) {
        connections.remove(normalized)?.job?.cancel()
        _relayStatuses.update { it - normalized }
    }

    @Synchronized
    fun setPersonalRelays(urls: Collection<String>) {
        val next = urls.map(::normalize).filter(::isValidRelayUrl).toSet()
        val removed = personalRelays - next
        personalRelays.clear()
        personalRelays.addAll(next)
        removed.forEach { removeRelay(it) }
        next.forEach { addRelay(it) }
    }

    @Synchronized
    fun acquireRelay(url: String) {
        val normalized = normalize(url)
        if (!isValidRelayUrl(normalized)) return
        val isNewConnection = !connections.containsKey(normalized)
        val ephemeralConnections = relayRefCounts.keys.count { relay ->
            relay !in personalRelays && connections.containsKey(relay)
        }
        if (isNewConnection && normalized !in personalRelays &&
            ephemeralConnections >= Tunables.MAX_EPHEMERAL_RELAYS
        ) {
            Timber.w("Ephemeral relay budget reached; not opening %s", normalized)
            return
        }
        relayRefCounts[normalized] = (relayRefCounts[normalized] ?: 0) + 1
        if (connections.containsKey(normalized)) {
            // If this relay is sitting in exponential reconnect backoff (up to 60s),
            // wake it immediately so active quote/thread lookups don't time out waiting.
            if (_relayStatuses.value[normalized] == RelayStatus.DISCONNECTED) {
                disconnect(normalized)
                addRelay(normalized)
            }
        } else {
            addRelay(normalized)
        }
    }

    @Synchronized
    fun releaseRelay(url: String) {
        val normalized = normalize(url)
        val count = relayRefCounts[normalized] ?: return
        if (count <= 1) relayRefCounts.remove(normalized) else relayRefCounts[normalized] = count - 1
        removeRelay(normalized)
    }

    fun updateTransport(client: okhttp3.OkHttpClient) = updateTransportFactory { client }

    /** Reconnect without losing owners; loopback relay routing is preserved. */
    fun updateTransportFactory(clientFactory: (url: String) -> okhttp3.OkHttpClient) =
        updateConnectionFactory { url -> RelayConnection(url, clientFactory(url)) }

    @Synchronized
    internal fun updateConnectionFactory(factory: (url: String) -> RelayConnection) {
        connectionFactory = factory
        val urls = connections.keys.toList()
        urls.forEach { disconnect(it) }
        urls.forEach { addRelay(it) }
    }

    fun relayUrls(): Set<String> = connections.keys.toSet()

    companion object {
        /**
         * Canonicalizes a relay URL: strips whitespace and trailing slashes, and
         * lowercases scheme + host so `WSS://Relay.Ditto.Pub/` and
         * `wss://relay.ditto.pub` share the same connection and subscription key.
         * URLs containing userInfo are returned unchanged so [isValidRelayUrl]
         * still sees and rejects embedded credentials.
         */
        fun normalize(url: String): String {
            val trimmed = url.trim().trimEnd('/')
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return trimmed
            if (uri.rawUserInfo != null) return trimmed
            val scheme = uri.scheme?.lowercase() ?: return trimmed
            val host = uri.host?.lowercase() ?: return trimmed
            val port = if (uri.port != -1) ":${uri.port}" else ""
            val path = uri.rawPath?.trimEnd('/').orEmpty()
            val query = uri.rawQuery?.let { "?$it" }.orEmpty()
            return "$scheme://$host$port$path$query"
        }

        /** Accept only actual Nostr WebSocket relay URLs, including local ws:// relays. */
        fun isValidRelayUrl(url: String): Boolean {
            val uri = runCatching { java.net.URI(normalize(url)) }.getOrNull() ?: return false
            return uri.scheme?.lowercase() in setOf("ws", "wss") &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null
        }

        private const val STATS_INTERVAL_MS = 5_000L
    }

    // ── Subscriptions ─────────────────────────────────────────────────────────

    /**
     * Opens a subscription on all current (and future) relays.
     * Returns the subscription ID so callers can filter [messages] by it.
     */
    fun subscribe(filters: List<Filter>, id: String = newSubId(), label: String = "sub"): String =
        subscribeTo(filters, id, label, relays = null)

    /**
     * Opens a subscription scoped to [relays] only — used by location channels
     * so each channel talks only to its own handful of relays instead of every
     * connected relay. Returns the subscription ID.
     */
    fun subscribeTo(
        filters: List<Filter>,
        id: String = newSubId(),
        label: String = "sub",
        relays: Set<String>?,
    ): String {
        val sub = Subscription(id, filters, label, relays?.map { normalize(it) }?.toSet())
        activeSubscriptions[id] = sub
        val req = ClientMessage.Req(id, filters)
        if (sub.relays != null) {
            sub.relays.forEach { url -> connections[url]?.connection?.send(req) }
        } else {
            connections.values.forEach { it.connection.send(req) }
        }
        Timber.d("Subscribed: $id [$label] relays=${sub.relays?.size ?: "all"} active=${activeSubscriptions.size}")
        return id
    }

    /** Broadcasts an event to all connected relays. */
    fun publish(event: social.tbone.nostr.Event) {
        if (readOnly) return
        val msg = ClientMessage.Publish(event)
        connections.values.forEach { it.connection.send(msg) }
        Timber.d("Published event ${event.id.take(8)}… to ${connections.size} relay(s)")
    }

    /** Publishes an event to a specific set of relays (location channels).
     * Returns the number of currently connected relays that accepted it. */
    fun publishTo(event: social.tbone.nostr.Event, urls: Set<String>): Int {
        if (readOnly) return 0
        val msg = ClientMessage.Publish(event)
        var sent = 0
        urls.forEach { url ->
            if (connections[normalize(url)]?.connection?.send(msg) == true) sent++
        }
        Timber.d("Published event ${event.id.take(8)}… to $sent/${urls.size} relay(s)")
        return sent
    }

    /** Sends a message to a specific relay by URL. Returns false if not connected. */
    fun send(relayUrl: String, message: ClientMessage): Boolean =
        if (readOnly && message !is ClientMessage.Req && message !is ClientMessage.Close) false
        else connections[relayUrl]?.connection?.send(message) ?: false

    fun unsubscribe(subscriptionId: String) {
        val sub = activeSubscriptions.remove(subscriptionId) ?: return
        val close = ClientMessage.Close(subscriptionId)
        // A scoped subscription must not emit CLOSE on unrelated personal or
        // feed sockets.  Unscoped subscriptions retain the original broadcast.
        val targets = sub.relays ?: connections.keys
        targets.forEach { relay ->
            connections[normalize(relay)]?.connection?.send(close)
        }
        Timber.d("Unsubscribed: $subscriptionId [${sub.label}] active=${activeSubscriptions.size}")
    }

    // ── Internal ──────────────────────────────────────────────────────────────

    private fun isDuplicateUnscopedEvent(msg: RelayMessage.EventMessage): Boolean {
        val sub = activeSubscriptions[msg.subscriptionId] ?: return false
        if (sub.relays != null) return false
        val key = "${msg.subscriptionId}:${msg.event.id}"
        synchronized(dedupLock) {
            if (seenUnscopedEvents.containsKey(key)) return true
            seenUnscopedEvents[key] = Unit
            return false
        }
    }

    private suspend fun connectWithRetry(url: String, connection: RelayConnection) {
        val reconnectPolicy = RelayReconnectPolicy()
        while (true) {
            Timber.d("Connecting: $url")
            var connectedAtMs = 0L
            try {
                connection.messages.collect { message ->
                    when (message) {
                        is RelayMessage.Connected -> {
                            connectedAtMs = System.currentTimeMillis()
                            _relayStatuses.update { it + (url to RelayStatus.CONNECTED) }
                            activeSubscriptions.values.forEach { sub ->
                                // A scoped subscription is only sent to its own relays.
                                if (sub.relays == null || normalize(url) in sub.relays) {
                                    connection.send(ClientMessage.Req(sub.id, sub.filters))
                                }
                            }
                            Timber.d("Replayed ${activeSubscriptions.size} subscription(s) to $url")
                        }
                        else -> {
                            when (message) {
                                is RelayMessage.EventMessage -> {
                                    eventCounter.incrementAndGet()
                                    if (isDuplicateUnscopedEvent(message)) return@collect
                                }
                                is RelayMessage.EndOfStoredEvents -> eoseCounter.incrementAndGet()
                                else -> Unit
                            }
                            if (connectedAtMs > 0L &&
                                System.currentTimeMillis() - connectedAtMs >= Tunables.RELAY_HEALTHY_SESSION_MS
                            ) {
                                reconnectPolicy.recordHealthySession()
                            }
                            // Non-blocking: a slow consumer must never stall the
                            // multiplexer shared by every relay.
                            if (!mutableMessages.tryEmit(PoolMessage(url, message))) {
                                droppedMessageCounter.incrementAndGet()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Collection error on $url")
            }

            if (!connections.containsKey(url)) break

            val now = System.currentTimeMillis()
            val sessionMs = if (connectedAtMs > 0L) (now - connectedAtMs).coerceAtLeast(0L) else 0L
            val decision = reconnectPolicy.onDisconnect(nowMs = now, sessionDurationMs = sessionMs)

            _relayStatuses.update { it + (url to RelayStatus.DISCONNECTED) }
            if (decision.inCooldown) {
                Timber.w("Relay $url entered ${decision.delayMs / 1000}s cooldown after repeated rapid failures")
            } else {
                Timber.d("Reconnecting $url in ${decision.delayMs}ms")
            }
            delay(decision.delayMs)
        }
    }

    private fun newSubId(): String = UUID.randomUUID().toString().take(8)

    // ── Data classes ──────────────────────────────────────────────────────────

    private data class RelayEntry(val connection: RelayConnection, val job: Job)
    private data class Subscription(
        val id: String,
        val filters: List<Filter>,
        val label: String,
        /** When set, this subscription only talks to these relays (null = all). */
        val relays: Set<String>? = null,
    )
}

internal data class ReconnectDecision(
    val delayMs: Long,
    val inCooldown: Boolean,
)

/**
 * Exponential reconnect backoff with a rapid-failure cooldown circuit breaker.
 *
 * A relay that connects and drops immediately (or refuses connections repeatedly)
 * without sustaining a healthy session is parked for [cooldownMs] after
 * [failureThreshold] failures within [failureWindowMs], preventing broken relays
 * from wasting CPU and battery hammering reconnect loops.
 */
internal class RelayReconnectPolicy(
    private val initialDelayMs: Long = Tunables.RECONNECT_DELAY_MS,
    private val maxDelayMs: Long = Tunables.MAX_RECONNECT_DELAY_MS,
    private val healthySessionMs: Long = Tunables.RELAY_HEALTHY_SESSION_MS,
    private val failureWindowMs: Long = Tunables.RELAY_FAILURE_WINDOW_MS,
    private val failureThreshold: Int = Tunables.RELAY_FAILURE_THRESHOLD,
    private val cooldownMs: Long = Tunables.RELAY_COOLDOWN_MS,
) {
    private var nextDelayMs: Long = initialDelayMs
    private val recentFailureTimes = ArrayDeque<Long>()

    fun recordHealthySession() {
        nextDelayMs = initialDelayMs
        recentFailureTimes.clear()
    }

    fun onDisconnect(nowMs: Long, sessionDurationMs: Long): ReconnectDecision {
        if (sessionDurationMs >= healthySessionMs) {
            recordHealthySession()
            val delay = nextDelayMs
            nextDelayMs = (nextDelayMs * 2).coerceAtMost(maxDelayMs)
            return ReconnectDecision(delayMs = delay, inCooldown = false)
        }

        val windowStart = nowMs - failureWindowMs
        while (recentFailureTimes.isNotEmpty() && recentFailureTimes.first() < windowStart) {
            recentFailureTimes.removeFirst()
        }
        recentFailureTimes.addLast(nowMs)

        if (recentFailureTimes.size >= failureThreshold) {
            recentFailureTimes.clear()
            nextDelayMs = initialDelayMs
            return ReconnectDecision(delayMs = cooldownMs, inCooldown = true)
        }

        val delay = nextDelayMs
        nextDelayMs = (nextDelayMs * 2).coerceAtMost(maxDelayMs)
        return ReconnectDecision(delayMs = delay, inCooldown = false)
    }
}

/**
 * A relay message tagged with the relay URL it arrived from.
 */
data class PoolMessage(
    val relayUrl: String,
    val message: RelayMessage,
)
