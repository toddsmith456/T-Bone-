package social.tbone.nostr.relay

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import social.tbone.Tunables
import social.tbone.di.OutboxReadPool
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.nostr.Filter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A transient Home-read request. Never a replacement for Account.relays. */
data class FollowingOutboxRequest(
    val self: String,
    val follows: Set<String>,
    val seeds: List<String>,
    val torEnabled: Boolean,
    val readNotes: Boolean = true,
    val discoveryTimeoutMs: Long = 15_000L,
)

data class OutboxReadStatus(
    val phase: String = "Waiting — open Home or check published lists below",
    val owner: String? = null,
    val running: Boolean = false,
    val publishedLists: Int = 0,
    val selectedRelays: Int = 0,
    val coveredAuthors: Int = 0,
    val totalAuthors: Int = 0,
    val seedRelays: Int = 0,
    val answeredSeeds: Int = 0,
    val connectedRelays: Int = 0,
    val verifiedNotes: Int = 0,
    val restrictedRelays: Int = 0,
    val selectedUrls: List<String> = emptyList(),
)

/**
 * Verified NIP-65 snapshot. Stores both directions, but this beta only consumes
 * followed authors' write relays. No list synthesis, publishing or persistence.
 */
internal class PublishedOutboxSnapshot(
    private val authors: Set<String>,
    private val torEnabled: Boolean,
) {
    data class Roles(val event: Event, val inboxes: Set<String>, val outboxes: Set<String>)
    val lists = linkedMapOf<String, Roles>()

    fun accept(event: Event, now: Long): Boolean {
        if (event.kind != EventKind.RELAY_LIST || event.pubkey !in authors ||
            event.createdAt > now + 600 || !event.verify()
        ) return false
        val previous = lists[event.pubkey]?.event
        // NIP-01: newest timestamp, then lexicographically lowest ID wins.
        if (previous != null && (previous.createdAt > event.createdAt ||
                (previous.createdAt == event.createdAt && previous.id <= event.id))) return false
        val inboxes = linkedSetOf<String>()
        val outboxes = linkedSetOf<String>()
        event.parsedTags.asSequence().filter { it.name == "r" }.take(100).forEach { tag ->
            val marker = tag.value(2)
            if (marker != null && marker != "read" && marker != "write") return@forEach
            val url = RelayHintPolicy.sanitizeHintUrl(tag.value(), torEnabled) ?: return@forEach
            if (marker == null || marker == "read") inboxes.add(url)
            if (marker == null || marker == "write") outboxes.add(url)
        }
        // An intentionally empty newer event replaces older populated data too.
        lists[event.pubkey] = Roles(event, inboxes, outboxes)
        return true
    }

    fun plan(follows: Set<String>, maxDiscovered: Int = Tunables.MAX_OUTBOX_RELAYS): Map<String, Set<String>> {
        val candidates = linkedMapOf<String, MutableSet<String>>()
        follows.sorted().forEach { author ->
            lists[author]?.outboxes.orEmpty().forEach { relay ->
                candidates.getOrPut(relay) { linkedSetOf() }.add(author)
            }
        }
        val uncovered = follows.toMutableSet()
        val selected = linkedMapOf<String, Set<String>>()
        while (uncovered.isNotEmpty() && selected.size < maxDiscovered) {
            val best = candidates.entries.filter { it.key !in selected }
                .sortedWith(compareByDescending<Map.Entry<String, MutableSet<String>>> {
                    it.value.count(uncovered::contains)
                }.thenBy { it.key }).firstOrNull() ?: break
            if (best.value.none(uncovered::contains)) break
            selected[best.key] = best.value.toSet()
            uncovered.removeAll(best.value)
        }
        return selected
    }
}

/**
 * Dedicated, structurally read-only pool: discovery cannot accidentally become
 * an EVENT/AUTH destination for Compose or another personal-pool publisher.
 * run() must be collected with collectLatest, so old-session cleanup completes
 * before a new account/follow set starts. Personal and Global pools are untouched.
 */
@Singleton
class FollowingOutboxReader @Inject constructor(@OutboxReadPool private val pool: RelayPool) {
    private val sessionMutex = Mutex()
    private val _status = MutableStateFlow(OutboxReadStatus())
    val status = _status.asStateFlow()

    suspend fun run(request: FollowingOutboxRequest, onEvent: (Event) -> Unit) {
        sessionMutex.withLock { runSession(request, onEvent) }
    }

    private suspend fun runSession(request: FollowingOutboxRequest, onEvent: (Event) -> Unit): Unit = coroutineScope {
        // Query every configured safe seed, not an arbitrary first three (which
        // could all be paid/curated/offline). No invented relays for an empty list.
        val seeds = request.seeds.mapNotNull { RelayHintPolicy.sanitizeHintUrl(it, request.torEnabled, allowMetadataOnly = true) }
            .distinct().toSet()
        _status.value = OutboxReadStatus(owner = request.self, totalAuthors = request.follows.size, seedRelays = seeds.size)
        if (seeds.isEmpty() || request.follows.isEmpty()) {
            _status.update { it.copy(phase = if (seeds.isEmpty()) "No safe configured seed relays — personal settings kept" else "No followed authors — nothing to discover") }
            return@coroutineScope
        }
        val snapshot = PublishedOutboxSnapshot(request.follows + request.self, request.torEnabled)
        val discovery = linkedMapOf<String, Set<String>>()
        (request.follows + request.self).sorted().chunked(100).forEach { chunk ->
            discovery[UUID.randomUUID().toString()] = chunk.toSet()
        }
        val notes = linkedMapOf<String, Pair<String, Set<String>>>()
        val allSubs = mutableSetOf<String>()
        val pendingEose = discovery.keys.flatMap { id -> seeds.map { id to it } }.toMutableSet()
        val restricted = mutableSetOf<String>()
        val seenNotes = linkedSetOf<String>()
        val discoveryDone = CompletableDeferred<Unit>()
        val ready = CompletableDeferred<Unit>()
        val lock = Any()
        var discovering = true
        var completedDiscovery = false
        _status.update { it.copy(phase = "Looking for existing published relay lists…", running = true) }
        val connections = launch {
            pool.relayStatuses.collect { statuses ->
                _status.update { it.copy(connectedRelays = statuses.values.count { value -> value == RelayStatus.CONNECTED }) }
            }
        }
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            pool.messages.onSubscription { ready.complete(Unit) }.collect { incoming ->
                synchronized(lock) {
                    when (val message = incoming.message) {
                        is RelayMessage.EventMessage -> {
                            val event = message.event
                            if (discovering && event.pubkey in discovery[message.subscriptionId].orEmpty() &&
                                RelayPool.normalize(incoming.relayUrl) in seeds
                            ) {
                                if (snapshot.accept(event, System.currentTimeMillis() / 1000L)) {
                                    _status.update { it.copy(publishedLists = snapshot.lists.size) }
                                }
                            } else {
                                val target = notes[message.subscriptionId]
                                if (target != null && RelayPool.normalize(incoming.relayUrl) == target.first &&
                                    event.pubkey in target.second && event.kind in NOTE_KINDS &&
                                    event.createdAt <= System.currentTimeMillis() / 1000L + 600 && event.verify() && seenNotes.add(event.id)
                                ) {
                                    if (seenNotes.size > 4096) seenNotes.remove(seenNotes.first())
                                    _status.update { it.copy(verifiedNotes = it.verifiedNotes + 1) }
                                    onEvent(event)
                                }
                            }
                        }
                        is RelayMessage.EndOfStoredEvents -> {
                            pendingEose.remove(message.subscriptionId to RelayPool.normalize(incoming.relayUrl))
                            if (discovering) _status.update { state ->
                                state.copy(answeredSeeds = seeds.count { seed -> pendingEose.none { it.second == seed } })
                            }
                            if (pendingEose.isEmpty()) discoveryDone.complete(Unit)
                        }
                        is RelayMessage.Closed, is RelayMessage.Auth -> {
                            restricted.add(incoming.relayUrl)
                            _status.update { it.copy(restrictedRelays = restricted.size) }
                        }
                        else -> Unit // No EVENT/AUTH responses, payments or list writes.
                    }
                }
            }
        }
        try {
            ready.await()
            pool.setPersonalRelays(seeds)
            discovery.forEach { (id, authors) ->
                allSubs.add(id)
                pool.subscribeTo(
                    listOf(Filter(authors = authors.toList(), kinds = listOf(EventKind.RELAY_LIST), limit = authors.size)),
                    id = id, relays = seeds, label = "outbox-discovery",
                )
            }
            // One empty EOSE is not enough. A hard deadline keeps dead seeds from
            // blocking discovery, while the ordinary personal feed stays independent.
            withTimeoutOrNull(request.discoveryTimeoutMs) { discoveryDone.await() }
            val plan = synchronized(lock) {
                discovering = false
                snapshot.plan(request.follows)
            }
            discovery.keys.forEach(pool::unsubscribe)
            allSubs.removeAll(discovery.keys)
            pool.setPersonalRelays(if (request.readNotes) plan.keys else emptySet())
            completedDiscovery = true
            _status.update { it.copy(
                phase = when {
                    plan.isEmpty() && snapshot.lists.isEmpty() -> "No published lists returned — personal relays remain in use"
                    plan.isEmpty() -> "Published lists have no usable followed-author outboxes — personal relays remain in use"
                    !request.readNotes -> "Check complete — return to Home to read these outboxes"
                    else -> "Reading followed authors’ published outboxes"
                },
                publishedLists = snapshot.lists.size,
                selectedRelays = plan.size,
                coveredAuthors = plan.values.flatten().toSet().size,
                selectedUrls = plan.keys.toList(),
            ) }
            if (!request.readNotes) return@coroutineScope
            plan.forEach { (relay, authors) ->
                authors.sorted().chunked(100).forEach { chunk ->
                    val id = UUID.randomUUID().toString()
                    synchronized(lock) { notes[id] = relay to chunk.toSet() }
                    allSubs.add(id)
                    pool.subscribeTo(
                        listOf(Filter(authors = chunk, kinds = NOTE_KINDS, limit = 100)),
                        id = id, relays = setOf(relay), label = "following-outbox-read",
                    )
                }
            }
            awaitCancellation()
        } catch (error: Exception) {
            if (error !is kotlinx.coroutines.CancellationException) {
                _status.update { it.copy(phase = "Outbox read failed — personal relays remain in use") }
            }
            throw error
        } finally {
            collector.cancel()
            connections.cancel()
            synchronized(lock) { notes.clear() }
            allSubs.forEach(pool::unsubscribe)
            pool.setPersonalRelays(emptyList())
            // Keep the account-scoped results for inspection in Relay settings.
            _status.update { it.copy(
                running = false, connectedRelays = 0,
                phase = if (request.readNotes) {
                    if (completedDiscovery) "Paused — last Home result: ${it.phase}"
                    else "Paused before discovery completed — check now or return to Home"
                } else it.phase,
            ) }
        }
    }

    companion object {
        private val NOTE_KINDS = listOf(EventKind.TEXT_NOTE, EventKind.REPOST, EventKind.GENERIC_REPOST, EventKind.POLL)
    }
}

/** Kept pure so every opt-in/lifecycle boundary is regression-tested. */
internal fun followingOutboxReadsAllowed(
    ready: Boolean,
    enabled: Boolean,
    visible: Boolean,
    followingSlot: Boolean,
    activeAccount: String?,
    followOwner: String?,
): Boolean = ready && enabled && visible && followingSlot && activeAccount != null && activeAccount == followOwner
