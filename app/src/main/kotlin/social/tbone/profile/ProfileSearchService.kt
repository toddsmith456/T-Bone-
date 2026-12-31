package social.tbone.profile

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import social.tbone.Tunables
import social.tbone.account.AccountRepository
import social.tbone.lists.MuteListRepository
import social.tbone.nostr.EventKind
import social.tbone.nostr.Filter
import social.tbone.nostr.ProfileContent
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import social.tbone.settings.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Returns the subscription ID only when this message belongs to a search
 * subscription. Relay control messages such as AUTH, NOTICE, OK, and Unknown
 * have no subscription ID and must be ignored rather than looked up in a
 * null-keyed concurrent map.
 */
internal fun trackedSubscriptionId(
    subscriptions: Map<String, String>,
    message: RelayMessage,
): String? {
    val id = when (message) {
        is RelayMessage.EventMessage -> message.subscriptionId
        is RelayMessage.EndOfStoredEvents -> message.subscriptionId
        is RelayMessage.Closed -> message.subscriptionId
        else -> null
    } ?: return null
    return id.takeIf { subscriptions.containsKey(it) }
}

/** Literal people results are separate from semantic/related discovery results. */
data class ProfileSearchBatch(
    val matches: List<ProfileSearchCandidate>,
    val related: List<ProfileSearchCandidate> = emptyList(),
)

/**
 * Shared local + relay profile-search pipeline for the Search screen and the
 * composer mention picker.  Every relay subscription is scoped explicitly;
 * Brainstorm is an overlay, never a personal or publishing relay.
 */
@Singleton
class ProfileSearchService @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val pool: RelayPool,
    private val appSettings: AppSettings,
    private val accountRepository: AccountRepository,
    private val muteRepository: MuteListRepository,
) {
    /**
     * Run one search.  [onBatch] receives incremental literal/related batches;
     * the final call has [searching] false.  The caller owns cancellation of the
     * surrounding coroutine, which also closes all subscriptions in [finally].
     */
    suspend fun search(
        query: String,
        limit: Int = 50,
        strict: Boolean = false,
        includeRelated: Boolean = !strict,
        includeSpamFallback: Boolean = false,
        onBatch: (ProfileSearchBatch, Boolean) -> Unit,
    ): ProfileSearchBatch {
        val cleanQuery = query.trim()
        if (ProfileSearch.normalize(cleanQuery).isBlank()) {
            val empty = ProfileSearchBatch(emptyList())
            onBatch(empty, false)
            return empty
        }

        val account = accountRepository.activeAccount.first()
        val followed = buildSet {
            account?.follows.orEmpty().forEach(::add)
            account?.followEntries.orEmpty().map { it.pubkey }.forEach(::add)
        }
        val muted = muteRepository.effectiveMuted.value + appSettings.blockedPubkeys.value
        val localCandidates = localCandidates(cleanQuery, strict)
        // One newest candidate per pubkey is the source of truth for both
        // sections. A newer rename can therefore remove an older literal match
        // instead of leaving a stale result on screen.
        val latest = LinkedHashMap<String, ProfileSearchCandidate>()
        val relatedPubkeys = mutableSetOf<String>()
        localCandidates.forEach { candidate -> latest[candidate.pubkey] = candidate }

        fun batch(): ProfileSearchBatch {
            val literalCandidates = latest.values.filter { candidate ->
                ProfileSearch.matchesCandidate(cleanQuery, candidate, strict)
            }
            val literalPubkeys = literalCandidates.mapTo(HashSet<String>()) { it.pubkey }
            val matches = ProfileSearch.rank(
                query = cleanQuery,
                candidates = literalCandidates,
                followed = followed,
                muted = muted,
                limit = limit,
            )
            val relatedMatches = latest.values
                .filter { it.pubkey in relatedPubkeys && it.pubkey !in literalPubkeys }
                .sortedWith(
                    compareByDescending<ProfileSearchCandidate> { it.pubkey in followed }
                        .thenBy { it.pubkey in muted }
                        .thenByDescending { it.createdAt }
                        .thenBy { ProfileSearch.normalize(it.profile.bestName.orEmpty()) }
                        .thenBy { it.pubkey },
                )
                .take(limit)
            return ProfileSearchBatch(matches, relatedMatches)
        }

        fun publish(searching: Boolean) = onBatch(batch(), searching)

        publish(true)

        val personalObserver = account?.pubkey
            ?.takeIf { appSettings.brainstormPersonalObserver.value && HEX_64.matches(it) }
        val observer = personalObserver ?: Tunables.BRAINSTORM_HOUSE_OBSERVER
        val relays = linkedSetOf(Tunables.SEARCH_RELAY)
        if (appSettings.brainstormSearchEnabled.value) relays += Tunables.BRAINSTORM_SEARCH_RELAY

        val acquiredRelays = mutableListOf<String>()
        val subscriptions = ConcurrentHashMap<String, String>() // subscription id -> relay
        try {
            coroutineScope {
                val setupComplete = AtomicBoolean(false)
                val answered = ConcurrentHashMap.newKeySet<String>()
                // Attach the SharedFlow collector before sending REQ messages.
                // UNDISPATCHED makes it reach the flow suspension before this
                // coroutine creates subscriptions, so fast relays cannot win
                // the race and deliver EOSE/events with no collector attached.
                val collector = launch(start = CoroutineStart.UNDISPATCHED) {
                    withTimeoutOrNull(Tunables.SEARCH_EOSE_TIMEOUT_MS) {
                        pool.messages.takeWhile { poolMessage ->
                            val message = poolMessage.message
                            val subscriptionId = trackedSubscriptionId(subscriptions, message)
                            if (subscriptionId == null) return@takeWhile true
                            // Record terminal messages even while setup is in
                            // progress, but do not finish on the first relay's
                            // EOSE before the other subscriptions exist.
                            when (message) {
                                is RelayMessage.EndOfStoredEvents,
                                is RelayMessage.Closed,
                                -> answered += subscriptionId
                                else -> Unit
                            }
                            if (!setupComplete.get()) return@takeWhile true
                            when (message) {
                                is RelayMessage.EndOfStoredEvents,
                                is RelayMessage.Closed,
                                -> answered.size < subscriptions.size
                                else -> true
                            }
                        }.collect { poolMessage ->
                            val message = poolMessage.message
                            if (message !is RelayMessage.EventMessage) return@collect
                            val relay = subscriptions[message.subscriptionId] ?: return@collect
                            val event = message.event
                            if (event.kind != EventKind.METADATA || !event.verify() || !HEX_64.matches(event.pubkey)) {
                                return@collect
                            }
                            val incoming = ProfileContent.parse(event.content) ?: return@collect
                            val effective = profileRepository.applyDisplayOverrides(event.pubkey, incoming)
                            val candidate = ProfileSearchCandidate(
                                pubkey = event.pubkey,
                                profile = effective,
                                createdAt = event.createdAt,
                                verified = true,
                                rawProfile = incoming,
                            )
                            val previous = latest[event.pubkey]
                            // Equal timestamps are not allowed to overwrite the
                            // candidate already selected; older events are stale.
                            if (previous != null && event.createdAt <= previous.createdAt) return@collect
                            val isRelated = ProfileSearch.isRelatedResult(
                                query = cleanQuery,
                                candidate = candidate,
                                strict = strict,
                                includeRelated = includeRelated,
                                brainstormResult = RelayPool.normalize(relay) ==
                                    RelayPool.normalize(Tunables.BRAINSTORM_SEARCH_RELAY),
                            )
                            latest[event.pubkey] = candidate
                            if (isRelated) relatedPubkeys += event.pubkey else relatedPubkeys -= event.pubkey
                            // Repository timestamps independently reject older
                            // kind-0 writes; a semantic/non-match still refreshes cache.
                            profileRepository.processEvent(event)
                            publish(true)
                        }
                    }
                }
                try {
                    relays.forEach { relay ->
                        pool.acquireRelay(relay)
                        // A connection budget may decline a new ephemeral relay.  Do
                        // not create a subscription which can never receive messages.
                        val normalizedRelay = RelayPool.normalize(relay)
                        if (normalizedRelay !in pool.relayUrls()) return@forEach
                        acquiredRelays += normalizedRelay
                        val filters = filtersForRelay(
                            query = cleanQuery,
                            relay = relay,
                            observer = observer,
                            includeSpam = includeSpamFallback,
                        )
                        if (filters.isEmpty()) return@forEach
                        val id = UUID.randomUUID().toString()
                        // Register before subscribeTo sends the REQ. A relay can
                        // answer synchronously, before the call returns.
                        subscriptions[id] = relay
                        try {
                            pool.subscribeTo(
                                filters = filters,
                                id = id,
                                label = if (strict) "mention-profiles" else "profile-search",
                                relays = setOf(relay),
                            )
                        } catch (failure: Throwable) {
                            subscriptions.remove(id)
                            pool.unsubscribe(id)
                            throw failure
                        }
                    }
                    setupComplete.set(true)
                    // If every relay answered while setup was in progress, the
                    // collector may already have seen all terminal messages.
                    if (subscriptions.isEmpty() || subscriptions.keys.all { it in answered }) {
                        collector.cancel()
                    } else {
                        collector.join()
                    }
                } finally {
                    collector.cancel()
                }
            }

            val final = batch()
            onBatch(final, false)
            return final
        } finally {
            subscriptions.keys.forEach(pool::unsubscribe)
            acquiredRelays.forEach(pool::releaseRelay)
        }
    }

    /** Offline-only entry point useful for mention suggestions and tests. */
    suspend fun searchLocal(query: String, limit: Int = 10, strict: Boolean = true): ProfileSearchBatch {
        val account = accountRepository.activeAccount.first()
        val followed = buildSet {
            account?.follows.orEmpty().forEach(::add)
            account?.followEntries.orEmpty().map { it.pubkey }.forEach(::add)
        }
        val muted = muteRepository.effectiveMuted.value + appSettings.blockedPubkeys.value
        val candidates = localCandidates(query.trim(), strict)
        return ProfileSearchBatch(
            matches = ProfileSearch.rank(query, candidates, followed, muted, limit),
        )
    }

    private suspend fun localCandidates(query: String, strict: Boolean): List<ProfileSearchCandidate> =
        profileRepository.searchCachedProfileCandidates(query, strict = strict)

    /**
     * Build one filter set per relay.  Observer/spam tokens are never sent to
     * Nostr Band or another ordinary NIP-50 relay.
     */
    fun filtersForRelay(
        query: String,
        relay: String,
        observer: String? = null,
        includeSpam: Boolean = false,
    ): List<Filter> {
        val variants = ProfileSearch.relayQueryVariants(query)
        if (variants.isEmpty()) return emptyList()
        val isBrainstorm = RelayPool.normalize(relay) ==
            RelayPool.normalize(Tunables.BRAINSTORM_SEARCH_RELAY)
        val terms = if (!isBrainstorm) {
            variants
        } else {
            variants.mapNotNull { variant ->
                ProfileSearch.brainstormFilterTerm(variant, observer, includeSpam)
            }
        }
        return terms.map { term ->
            Filter(kinds = listOf(EventKind.METADATA), search = term, limit = RELAY_PROFILE_LIMIT)
        }
    }

    private companion object {
        const val RELAY_PROFILE_LIMIT = 20
        val HEX_64 = Regex("[0-9a-fA-F]{64}")
    }
}
