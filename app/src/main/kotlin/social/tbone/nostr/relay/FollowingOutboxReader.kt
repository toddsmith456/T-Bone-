package social.tbone.nostr.relay

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onSubscription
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
)

data class OutboxReadStatus(
    val phase: String = "Idle — active only while Home is visible",
    val publishedLists: Int = 0,
    val selectedRelays: Int = 0,
    val coveredAuthors: Int = 0,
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
        // Empty means empty: do not invent a fallback for an intentionally empty account.
        val seeds = request.seeds.mapNotNull { RelayHintPolicy.sanitizeHintUrl(it, request.torEnabled, allowMetadataOnly = true) }
            .distinct().sortedByDescending(RelayHintPolicy::isMetadataOnlyRelay).take(3).toSet()
        if (seeds.isEmpty() || request.follows.isEmpty()) return@coroutineScope
        val snapshot = PublishedOutboxSnapshot(request.follows + request.self, request.torEnabled)
        val discovery = linkedMapOf<String, Set<String>>()
        (request.follows + request.self).sorted().chunked(100).forEach { chunk ->
            discovery[UUID.randomUUID().toString()] = chunk.toSet()
        }
        val notes = linkedMapOf<String, Pair<String, Set<String>>>()
        val allSubs = mutableSetOf<String>()
        val pendingEose = discovery.keys.flatMap { id -> seeds.map { id to it } }.toMutableSet()
        val discoveryDone = CompletableDeferred<Unit>()
        val ready = CompletableDeferred<Unit>()
        val lock = Any()
        var discovering = true
        _status.value = OutboxReadStatus(phase = "Looking for existing published relay lists…")
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            pool.messages.onSubscription { ready.complete(Unit) }.collect { incoming ->
                synchronized(lock) {
                    when (val message = incoming.message) {
                        is RelayMessage.EventMessage -> {
                            val event = message.event
                            if (discovering && event.pubkey in discovery[message.subscriptionId].orEmpty() &&
                                RelayPool.normalize(incoming.relayUrl) in seeds
                            ) {
                                snapshot.accept(event, System.currentTimeMillis() / 1000L)
                            } else {
                                val target = notes[message.subscriptionId]
                                if (target != null && RelayPool.normalize(incoming.relayUrl) == target.first &&
                                    event.pubkey in target.second && event.kind in NOTE_KINDS &&
                                    event.createdAt <= System.currentTimeMillis() / 1000L + 600 && event.verify()
                                ) onEvent(event)
                            }
                        }
                        is RelayMessage.EndOfStoredEvents -> {
                            pendingEose.remove(message.subscriptionId to RelayPool.normalize(incoming.relayUrl))
                            if (pendingEose.isEmpty()) discoveryDone.complete(Unit)
                        }
                        else -> Unit // Never sign AUTH or respond to a payment demand.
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
            // A single fast/empty EOSE must not hide slower relays' newer lists.
            // Dead seed relays cannot block the normal Home feed or this session forever.
            withTimeoutOrNull(8_000L) { discoveryDone.await() }
            val plan = synchronized(lock) {
                discovering = false
                snapshot.plan(request.follows)
            }
            discovery.keys.forEach(pool::unsubscribe)
            allSubs.removeAll(discovery.keys)
            pool.setPersonalRelays(plan.keys)
            plan.forEach { (relay, authors) ->
                // Short author filters avoid giant REQs. Each relay sees only its authors.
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
            _status.value = OutboxReadStatus(
                phase = if (plan.isEmpty()) "No usable published outboxes found — using personal relays" else "Reading followed authors’ published outboxes",
                publishedLists = snapshot.lists.size,
                selectedRelays = plan.size,
                coveredAuthors = plan.values.flatten().toSet().size,
            )
            awaitCancellation()
        } finally {
            collector.cancel()
            synchronized(lock) { notes.clear() }
            allSubs.forEach(pool::unsubscribe)
            pool.setPersonalRelays(emptyList())
            _status.value = OutboxReadStatus()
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
