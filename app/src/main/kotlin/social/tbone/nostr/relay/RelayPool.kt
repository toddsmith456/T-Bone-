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
 *
 * Phase 1 lifecycle governance is opt-in through [relayWork]. A requested relay
 * can have a lazy entry while the app is backgrounded; its connection factory is
 * not called and its socket is not opened until the governor allows work. The
 * requested URL and its lease remain owned, so releasing the lease still cancels
 * the deferred connection.
 */
class RelayPool(
    private val scope: CoroutineScope,
    private var connectionFactory: (url: String) -> RelayConnection,
    // Keep optional parameters after (scope, connectionFactory) for existing callers.
    /** Optional sink so a diagnostics screen can report real pool numbers. */
    private val metrics: social.tbone.logging.StartupMetrics? = null,
    private val readOnly: Boolean = false,
    private val relayWork: RelayWorkGovernor? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val backgroundIdleCleanupMs: Long = DEFAULT_BACKGROUND_IDLE_CLEANUP_MS,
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
     * DROP_OLDEST makes [MutableSharedFlow.tryEmit] non-suspending: a slow consumer now loses its own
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
    private var lastReportedRelayWork = RelayWorkMetrics()

    init {
        scope.launch {
            while (true) {
                delay(STATS_INTERVAL_MS)
                val events = eventCounter.getAndSet(0)
                val eose = eoseCounter.getAndSet(0)
                val dropped = droppedMessageCounter.getAndSet(0)
                val work = relayWork?.metrics?.value
                if (work != null && work != lastReportedRelayWork) {
                    lastReportedRelayWork = work
                    // Counts only: relay URLs, subscription IDs, keys, and event
                    // content must never appear in this diagnostic report.
                    Timber.d(
                        "RelayWork: temporaryDeferred=${work.temporaryAcquisitionsDeferred}, " +
                            "reconnectsSuppressed=${work.reconnectsSuppressed}, " +
                            "periodicDeferred=${work.periodicWorkDeferred}, " +
                            "speculativeDeferred=${work.speculativeWorkDeferred}, " +
                            "idleClosed=${work.idleRelaysClosed}, " +
                            "subscriptionsPaused=${work.subscriptionsPaused}, " +
                            "resumeReconnects=${work.resumeReconnects}",
                    )
                }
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

    /** Desired connections, including lazy/deferred entries and leases. */
    private val requestedRelays = ConcurrentHashMap.newKeySet<String>()
    /** URLs explicitly configured through addRelay/setPersonalRelays. */
    private val configuredRelays = ConcurrentHashMap.newKeySet<String>()

    // Phase 1 lifecycle bookkeeping. These contain URLs/IDs only in memory;
    // no lifecycle state or identifying data is persisted or reported.
    private val relayLastActivity = ConcurrentHashMap<String, Long>()
    private val subscriptionLastActivity = ConcurrentHashMap<String, Long>()
    private val backgroundClosedRelays = ConcurrentHashMap.newKeySet<String>()
    private val pausedSubscriptions = ConcurrentHashMap.newKeySet<String>()
    private var backgroundCleanupJob: Job? = null
    private var resumeJob: Job? = null
    @Volatile private var lifecycleBackgrounded = false
    private var resumeInProgress = false
    private var lifecycleGeneration = 0L

    init {
        relayWork?.state?.let { state ->
            scope.launch {
                state.collect { snapshot ->
                    // StateFlow may conflate a rapid background/foreground pair.
                    // Paused subscriptions are the durable signal that a resume
                    // is still needed even if the intermediate state was skipped.
                    val needsResume = !snapshot.backgrounded &&
                        (lifecycleBackgrounded || pausedSubscriptions.isNotEmpty())
                    if (snapshot.backgrounded == lifecycleBackgrounded && !needsResume) return@collect
                    if (snapshot.backgrounded) onBackgrounded() else onForegrounded()
                }
            }
        }
    }

    @Synchronized
    fun addRelay(url: String) {
        val normalized = normalize(url)
        if (!isValidRelayUrl(normalized)) return
        configuredRelays += normalized
        requestedRelays += normalized
        relayLastActivity[normalized] = clock()
        if (!lifecycleBackgrounded) backgroundClosedRelays.remove(normalized)
        openRelay(normalized)
    }

    @Synchronized
    fun removeRelay(url: String) {
        val normalized = normalize(url)
        if (normalized in personalRelays || (relayRefCounts[normalized] ?: 0) > 0) return
        configuredRelays.remove(normalized)
        requestedRelays.remove(normalized)
        backgroundClosedRelays.remove(normalized)
        disconnect(normalized)
        relayLastActivity.remove(normalized)
    }

    /** Disconnects an actual entry without forgetting its requested ownership. */
    @Synchronized
    private fun disconnect(normalized: String) {
        connections.remove(normalized)?.job?.cancel()
        _relayStatuses.update { it - normalized }
        relayLastActivity.remove(normalized)
    }

    @Synchronized
    fun setPersonalRelays(urls: Collection<String>) {
        val next = urls.map(::normalize).filter(::isValidRelayUrl).toSet()
        val removed = personalRelays - next
        personalRelays.clear()
        personalRelays.addAll(next)
        removed.forEach {
            configuredRelays.remove(it)
            removeRelay(it)
        }
        next.forEach {
            configuredRelays += it
            requestedRelays += it
            relayLastActivity[it] = clock()
            if (!lifecycleBackgrounded) backgroundClosedRelays.remove(it)
            openRelay(it)
        }
    }

    @Synchronized
    fun acquireRelay(url: String) {
        val normalized = normalize(url)
        if (!isValidRelayUrl(normalized)) return
        val newRequest = normalized !in requestedRelays
        val temporary = normalized !in personalRelays && normalized !in configuredRelays
        val ephemeralConnections = relayRefCounts.keys.count { relay ->
            relay !in personalRelays && relay !in configuredRelays && relay in requestedRelays
        }
        if (newRequest && temporary && ephemeralConnections >= Tunables.MAX_EPHEMERAL_RELAYS) {
            Timber.w("Ephemeral relay budget reached; not opening %s", normalized)
            return
        }

        // A backgrounded acquisition is recorded as a lazy owned entry, not as
        // a socket. This lets the existing search/lookup callers keep their
        // ownership and cleanup semantics while the governor defers network I/O.
        if (newRequest && temporary) relayWork?.allowTemporaryRelay()
        relayRefCounts[normalized] = (relayRefCounts[normalized] ?: 0) + 1
        requestedRelays += normalized
        relayLastActivity[normalized] = clock()

        if (!connections.containsKey(normalized)) {
            openRelay(normalized)
        } else if (!lifecycleBackgrounded &&
            _relayStatuses.value[normalized] == RelayStatus.DISCONNECTED
        ) {
            // If this relay is sitting in exponential reconnect backoff (up to 60s),
            // wake it immediately so active quote/thread lookups don't time out waiting.
            restartRelay(normalized)
        }
    }

    @Synchronized
    fun releaseRelay(url: String) {
        val normalized = normalize(url)
        val count = relayRefCounts[normalized] ?: return
        if (count <= 1) relayRefCounts.remove(normalized) else relayRefCounts[normalized] = count - 1
        if ((relayRefCounts[normalized] ?: 0) == 0) removeRelayIfUnowned(normalized)
    }

    /** Last-release cleanup must not remove a personal or explicitly configured relay. */
    @Synchronized
    private fun removeRelayIfUnowned(normalized: String) {
        if (normalized in personalRelays || normalized in configuredRelays) return
        requestedRelays.remove(normalized)
        backgroundClosedRelays.remove(normalized)
        disconnect(normalized)
        relayLastActivity.remove(normalized)
    }

    fun updateTransport(client: okhttp3.OkHttpClient) = updateTransportFactory { client }

    /** Reconnect without losing owners; loopback relay routing is preserved. */
    fun updateTransportFactory(clientFactory: (url: String) -> okhttp3.OkHttpClient) =
        updateConnectionFactory { url -> RelayConnection(url, clientFactory(url)) }

    @Synchronized
    internal fun updateConnectionFactory(factory: (url: String) -> RelayConnection) {
        connectionFactory = factory
        val urls = (requestedRelays + connections.keys).toSet()
        urls.forEach { disconnect(it) }
        if (lifecycleBackgrounded) {
            // Transport changes still take effect, but no socket is opened until
            // the lifecycle governor permits it again.
            backgroundClosedRelays.addAll(urls)
        } else {
            urls.forEach { openRelay(it) }
        }
    }

    /** Actual/lazy entries, retained for compatibility with existing callers. */
    fun relayUrls(): Set<String> = connections.keys.toSet()

    /** Desired entries, including a deferred relay whose socket is not open yet. */
    fun managedRelayUrls(): Set<String> = requestedRelays.toSet()

    @Synchronized
    private fun openRelay(normalized: String) {
        if (!isValidRelayUrl(normalized) || connections.containsKey(normalized)) return
        relayLastActivity[normalized] = clock()
        // Preserve the original eager transport construction whenever work is
        // allowed. Only the opt-in lifecycle gate defers even construction of
        // the RelayConnection, so disabling the test really restores old behavior.
        val initialConnection = if (isRelayWorkSuspended()) null else connectionFactory(normalized)
        val job = scope.launch(start = CoroutineStart.LAZY) { connectWithRetry(normalized) }
        connections[normalized] = RelayEntry(initialConnection, job)
        _relayStatuses.update { it + (normalized to RelayStatus.CONNECTING) }
        job.start()
    }

    @Synchronized
    private fun restartRelay(normalized: String) {
        backgroundClosedRelays.remove(normalized)
        disconnect(normalized)
        openRelay(normalized)
    }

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
        private const val BACKGROUND_CLEANUP_INTERVAL_MS = 5_000L
        internal const val DEFAULT_BACKGROUND_IDLE_CLEANUP_MS = 30_000L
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
    @Synchronized
    fun subscribeTo(
        filters: List<Filter>,
        id: String = newSubId(),
        label: String = "sub",
        relays: Set<String>?,
    ): String {
        val sub = Subscription(id, filters, label, relays?.map { normalize(it) }?.toSet())
        activeSubscriptions[id] = sub
        subscriptionLastActivity[id] = clock()
        if (isRelayWorkSuspended()) {
            // Keep the subscription definition for resume, but do not send REQ
            // on a background or debounce-paused socket.
            pausedSubscriptions += id
        } else {
            pausedSubscriptions.remove(id)
            sendSubscription(sub, ClientMessage.Req(id, filters))
        }
        Timber.d("Subscribed: $id [$label] relays=${sub.relays?.size ?: "all"} active=${activeSubscriptions.size}")
        return id
    }

    /** Broadcasts an event to all connected relays. */
    fun publish(event: social.tbone.nostr.Event) {
        if (readOnly) return
        val msg = ClientMessage.Publish(event)
        connections.values.forEach { it.connection?.send(msg) }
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
        else connections[normalize(relayUrl)]?.connection?.send(message) ?: false

    @Synchronized
    fun unsubscribe(subscriptionId: String) {
        val sub = activeSubscriptions.remove(subscriptionId)
        pausedSubscriptions.remove(subscriptionId)
        subscriptionLastActivity.remove(subscriptionId)
        if (sub == null) return
        // CLOSE is an explicit cancellation, not an automatic reconnect or a
        // new search. Send it even during a lifecycle transition so a paused
        // subscription cannot be left behind on a healthy socket.
        sendSubscription(sub, ClientMessage.Close(subscriptionId))
        Timber.d("Unsubscribed: $subscriptionId [${sub.label}] active=${activeSubscriptions.size}")
    }

    private fun sendSubscription(
        sub: Subscription,
        message: ClientMessage,
        connectedOnly: Boolean = false,
    ) {
        val targets = sub.relays ?: connections.keys
        targets.forEach { relay ->
            val normalized = normalize(relay)
            if (connectedOnly && _relayStatuses.value[normalized] != RelayStatus.CONNECTED) return@forEach
            connections[normalized]?.connection?.send(message)
        }
    }

    // ── Lifecycle governance ──────────────────────────────────────────────────

    private fun isRelayWorkSuspended(): Boolean {
        val governor = relayWork ?: return lifecycleBackgrounded
        val snapshot = governor.state.value
        return lifecycleBackgrounded ||
            snapshot.backgrounded ||
            governor.isResumeDebounceActive()
    }

    @Synchronized
    private fun onBackgrounded() {
        if (lifecycleBackgrounded) return
        lifecycleBackgrounded = true
        resumeInProgress = false
        lifecycleGeneration++
        resumeJob?.cancel()
        resumeJob = null

        // CLOSE stops relay-side delivery but retains each Subscription so it
        // can be restored on resume. There is deliberately no DM exception.
        activeSubscriptions.values.forEach { sub ->
            if (pausedSubscriptions.add(sub.id)) {
                relayWork?.recordSubscriptionPaused()
            }
            // CLOSE is required even if an earlier transition left this ID in
            // the paused set; the relay must not retain background delivery.
            sendSubscription(sub, ClientMessage.Close(sub.id))
        }

        // Leave healthy sockets alone. Cancel only attempts/backoff which have
        // not established a healthy session; their requested URLs remain owned.
        val healthy = _relayStatuses.value
        connections.keys.toList().forEach { url ->
            val entry = connections[url]
            if (healthy[url] != RelayStatus.CONNECTED || entry?.connection == null) {
                disconnect(url)
                backgroundClosedRelays += url
            }
        }

        backgroundCleanupJob?.cancel()
        backgroundCleanupJob = scope.launch {
            cleanupIdleTemporaryRelays()
            while (lifecycleBackgrounded) {
                delay(BACKGROUND_CLEANUP_INTERVAL_MS)
                cleanupIdleTemporaryRelays()
            }
        }
    }

    @Synchronized
    private fun onForegrounded() {
        if (!lifecycleBackgrounded && (resumeInProgress || pausedSubscriptions.isEmpty())) return
        val governor = relayWork ?: return
        // Set the guard before clearing the lifecycle flag. If the test is
        // being disabled, this closes the reconnect window before rollback.
        resumeInProgress = true
        lifecycleBackgrounded = false
        lifecycleGeneration++
        val generation = lifecycleGeneration
        backgroundCleanupJob?.cancel()
        backgroundCleanupJob = null
        resumeJob?.cancel()
        resumeJob = scope.launch {
            try {
                // awaitForeground also covers the resume debounce. Re-check after
                // every wakeup so a rapid background/foreground flip cannot restore
                // work into the wrong lifecycle state.
                while (governor.state.value.testEnabled && isRelayWorkSuspended()) {
                    governor.awaitForeground()
                }
                if (generation == lifecycleGeneration) restoreRelayWork(generation)
            } finally {
                synchronized(this@RelayPool) {
                    // restoreRelayWork clears this on its normal path. Also
                    // release it on an early return for the same generation.
                    if (generation == lifecycleGeneration) resumeInProgress = false
                }
            }
        }
    }

    @Synchronized
    private fun restoreRelayWork(generation: Long) {
        if (generation != lifecycleGeneration || lifecycleBackgrounded || isRelayWorkSuspended()) return

        // Reopen deferred/closed requested entries and interrupt stale reconnect
        // backoff. Healthy CONNECTED entries are intentionally left untouched.
        requestedRelays.toList().forEach { url ->
            val entry = connections[url]
            if (entry == null) {
                openRelay(url)
                relayWork?.recordResumeReconnect()
            } else if (_relayStatuses.value[url] == RelayStatus.DISCONNECTED) {
                restartRelay(url)
                relayWork?.recordResumeReconnect()
            }
        }
        backgroundClosedRelays.clear()

        // Replay only subscriptions paused by the lifecycle governor. New
        // foreground subscriptions may already have been sent directly.
        val paused = pausedSubscriptions.filter { activeSubscriptions.containsKey(it) }.toSet()
        pausedSubscriptions.clear()
        paused.forEach { id ->
            activeSubscriptions[id]?.let { sub ->
                sendSubscription(sub, ClientMessage.Req(sub.id, sub.filters), connectedOnly = true)
            }
        }
        // Connected callbacks use this flag to avoid replaying the same
        // subscriptions a second time while this restore is in progress.
        resumeInProgress = false
    }

    @Synchronized
    private fun cleanupIdleTemporaryRelays() {
        if (!lifecycleBackgrounded) return
        val now = clock()
        relayRefCounts.keys.toList().forEach { url ->
            if (url in personalRelays || url in configuredRelays || url !in requestedRelays) return@forEach
            if (connections[url] == null) {
                backgroundClosedRelays += url
                return@forEach
            }
            val subscriptionActivity = activeSubscriptions.values
                .filter { sub -> sub.relays == null || url in sub.relays }
                .mapNotNull { subscriptionLastActivity[it.id] }
                .maxOrNull() ?: 0L
            val lastActivity = maxOf(relayLastActivity[url] ?: 0L, subscriptionActivity)
            if (now - lastActivity >= backgroundIdleCleanupMs) {
                // Keep requestedRelays and relayRefCounts intact: resume uses
                // them to reopen the lease and replay its subscriptions.
                disconnect(url)
                backgroundClosedRelays += url
                relayWork?.recordIdleRelayClosed()
            }
        }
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

    private suspend fun connectWithRetry(url: String) {
        val reconnectPolicy = RelayReconnectPolicy()
        while (true) {
            val entry = connections[url] ?: break
            val governor = relayWork
            if (governor != null) {
                // This covers both the initial lazy connection and automatic
                // reconnects. Disabling the test releases the wait immediately.
                while (!governor.allowReconnect()) governor.awaitForeground()
                if (connections[url] !== entry) break
            }

            val connection = try {
                entry.connection ?: connectionFactory(url).also { entry.connection = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Could not create relay connection for $url")
                _relayStatuses.update { it + (url to RelayStatus.DISCONNECTED) }
                delay(Tunables.RECONNECT_DELAY_MS)
                continue
            }

            var connectedAtMs = 0L
            try {
                connection.messages.collect { message ->
                    if (connections[url] !== entry) return@collect
                    when (message) {
                        is RelayMessage.Connected -> {
                            synchronized(this@RelayPool) {
                                if (connections[url] === entry) {
                                    connectedAtMs = clock()
                                    relayLastActivity[url] = connectedAtMs
                                    _relayStatuses.update { it + (url to RelayStatus.CONNECTED) }
                                    if (isRelayWorkSuspended() || resumeInProgress) {
                                        // A socket which connects during a pause or
                                        // resume must not replay work independently of
                                        // restoreRelayWork. Keep the IDs for that path.
                                        activeSubscriptions.keys.forEach { pausedSubscriptions += it }
                                    } else {
                                        activeSubscriptions.values.forEach { sub ->
                                            if (sub.relays == null || normalize(url) in sub.relays) {
                                                connection.send(ClientMessage.Req(sub.id, sub.filters))
                                            }
                                        }
                                    }
                                    Timber.d("Replayed ${activeSubscriptions.size} subscription(s) to $url")
                                }
                            }
                        }
                        else -> {
                            synchronized(this@RelayPool) {
                                if (connections[url] !== entry) return@collect
                                val isSubscriptionMessage = message is RelayMessage.EventMessage ||
                                    message is RelayMessage.EndOfStoredEvents ||
                                    message is RelayMessage.Closed
                                if (isSubscriptionMessage && isRelayWorkSuspended()) {
                                    // A healthy socket can still deliver events after CLOSE.
                                    // Do not leak subscription data into repositories while
                                    // the lifecycle governor is paused. Control messages stay
                                    // visible so RelayAuthManager can enforce its own race gate.
                                    return@collect
                                }
                                relayLastActivity[url] = clock()
                                when (message) {
                                    is RelayMessage.EventMessage -> {
                                        subscriptionLastActivity[message.subscriptionId] = clock()
                                        eventCounter.incrementAndGet()
                                        if (isDuplicateUnscopedEvent(message)) return@collect
                                    }
                                    is RelayMessage.EndOfStoredEvents -> {
                                        subscriptionLastActivity[message.subscriptionId] = clock()
                                        eoseCounter.incrementAndGet()
                                    }
                                    is RelayMessage.Closed -> {
                                        subscriptionLastActivity[message.subscriptionId] = clock()
                                    }
                                    else -> Unit
                                }
                                if (connectedAtMs > 0L &&
                                    clock() - connectedAtMs >= Tunables.RELAY_HEALTHY_SESSION_MS
                                ) {
                                    reconnectPolicy.recordHealthySession()
                                }
                                // Non-blocking: a slow consumer must never stall the
                                // multiplexer shared by every relay. The lifecycle check
                                // and emission share the pool monitor with onBackgrounded.
                                if (!mutableMessages.tryEmit(PoolMessage(url, message))) {
                                    droppedMessageCounter.incrementAndGet()
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Collection error on $url")
            }

            if (connections[url] !== entry) break

            val now = clock()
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

    private class RelayEntry(initialConnection: RelayConnection?, val job: Job) {
        @Volatile var connection: RelayConnection? = initialConnection
    }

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
