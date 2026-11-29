package social.tbone.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import social.tbone.Tunables
import social.tbone.db.EventRepository
import social.tbone.notes.BookmarksRepository
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.nostr.Filter
import social.tbone.nostr.Nip19
import social.tbone.nostr.ProfileContent
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import social.tbone.profile.ProfileRepository
import social.tbone.profile.ProfileSearch
import social.tbone.ui.feed.EventOpenCoordinator
import javax.inject.Inject

data class ProfileMatch(val pubkey: String, val profile: ProfileContent?)

/** A parsed note/nevent search reference. [hexId] is null when the bech32 is invalid. */
internal data class EventQuery(
    val hexId: String?,
    val relayHints: List<String>,
    val display: String,
)

private val HEX_64 = Regex("""[0-9a-f]{64}""")
private val EVENT_TOKEN = Regex("""(note1|nevent1)[0-9a-z]+""")

/**
 * Pulls a note/nevent reference out of the search box.
 *
 * Accepts a bare `note1…`/`nevent1…`, a raw 64-char hex id, a `nostr:` URI,
 * and — what pasting actually produces — a bech32 token embedded in a link
 * such as `https://njump.me/nevent1…`. Queries that start with `#` or that
 * are profile searches are never treated as event references.
 */
internal fun extractEventQuery(rawQuery: String): EventQuery? {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return null
    val q = when {
        trimmed.startsWith("nostr:", ignoreCase = true) ->
            trimmed.substring(6).trim()
        else -> trimmed
    }
    val lowered = q.lowercase()
    if (lowered.matches(HEX_64)) return EventQuery(lowered, emptyList(), q)
    if (q.startsWith("#")) return null
    val token = when {
        lowered.startsWith("note1") || lowered.startsWith("nevent1") -> lowered
        // A pasted link/URI: hunt for the embedded bech32 token.
        trimmed.contains("://", ignoreCase = true) ->
            EVENT_TOKEN.find(lowered)?.value ?: return null
        else -> return null
    }
    return if (token.startsWith("nevent1")) {
        val ref = Nip19.neventToReference(token)
        EventQuery(ref?.idHex, ref?.relayHints.orEmpty(), q)
    } else {
        EventQuery(Nip19.noteToHex(token), emptyList(), q)
    }
}

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data class EventInput(
        val eventId: String,
        val event: Event? = null,
        val loading: Boolean = true,
        val error: String? = null,
    ) : SearchUiState
    data class NpubInput(val pubkey: String, val profile: ProfileContent?) : SearchUiState
    data class HashtagInput(val tag: String) : SearchUiState
    data object Searching : SearchUiState
    data class Results(
        val profiles: List<ProfileMatch>,
        val query: String = "",
        val isSearching: Boolean = false,
    ) : SearchUiState
}

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val pool: RelayPool,
    private val profileRepository: ProfileRepository,
    private val eventRepository: EventRepository,
    private val bookmarksRepository: BookmarksRepository,
    private val eventOpenCoordinator: EventOpenCoordinator,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchRelayAdded = false
    private var eventLookupJob: Job? = null
    private var profileLookupJob: Job? = null

    /** Hint relays leased for the current session; released in [onCleared]. */
    private val acquiredHintRelays = mutableListOf<String>()

    init {
        viewModelScope.launch {
            _query.debounce(300).collectLatest { q -> processQuery(q.trim()) }
        }
    }

    fun onQueryChange(q: String) = _query.update { q }

    private suspend fun processQuery(q: String) {
        eventLookupJob?.cancel()
        eventLookupJob = null
        profileLookupJob?.cancel()
        profileLookupJob = null
        if (q.isEmpty()) {
            _uiState.update { SearchUiState.Idle }
            return
        }

        // Bare note/nevent references, nostr: URIs, raw 32-byte hex IDs, and
        // bech32 tokens pasted inside links (njump.me/nevent1…, …).
        val eventQuery = extractEventQuery(q)
        if (eventQuery != null) {
            val hexId = eventQuery.hexId
            if (hexId == null) {
                _uiState.update {
                    SearchUiState.EventInput(
                        eventQuery.display,
                        event = null,
                        loading = false,
                        error = "That note/nevent reference is invalid.",
                    )
                }
            } else {
                resolveEvent(hexId, eventQuery.relayHints)
            }
            return
        }

        val clean = q.trim().removePrefix("nostr:").removePrefix("NOSTR:").trim()
        val normalized = clean.lowercase()

        when {
            (normalized.startsWith("npub1") || normalized.startsWith("nprofile1")) && normalized.length > 20 -> {
                val hex = if (normalized.startsWith("npub1")) {
                    Nip19.npubToHex(normalized)
                } else {
                    Nip19.nprofileToHex(normalized)
                }
                if (hex != null) {
                    _uiState.update { SearchUiState.NpubInput(hex, profileRepository.getProfile(hex)) }
                    // Fetch the profile metadata from relays so a pasted npub of
                    // someone we've never seen still resolves to a real user.
                    fetchProfileForPubkey(hex)
                } else {
                    _uiState.update { SearchUiState.Idle }
                }
            }

            q.startsWith("#") && q.length > 1 -> {
                val tag = q.removePrefix("#").lowercase().trim()
                if (tag.isNotEmpty()) _uiState.update { SearchUiState.HashtagInput(tag) }
            }

            q.length >= 2 -> searchProfiles(q)

            else -> _uiState.update { SearchUiState.Idle }
        }
    }

    /**
     * Resolves an event id from the local caches first, then from the relays.
     *
     * The lookup asks EVERY connected relay — plus any relay hints embedded
     * in the pasted nevent — and accepts the note from whichever answers.
     * Scoping this to `relay.nostr.band` alone (what a past release did) made
     * nevent search stop working: that relay does not store arbitrary notes,
     * so most lookups timed out or came back empty even though the user's own
     * relays had the event.
     */
    private fun resolveEvent(eventId: String, relayHints: List<String> = emptyList()) {
        _uiState.update { SearchUiState.EventInput(eventId = eventId, loading = true) }
        eventLookupJob = viewModelScope.launch {
            val local = runCatching { eventRepository.getById(eventId) }.getOrNull()
                ?: runCatching { bookmarksRepository.findEvent(eventId) }.getOrNull()
            if (local != null && local.verify()) {
                _uiState.update { SearchUiState.EventInput(eventId, event = local, loading = false) }
                return@launch
            }

            ensureSearchRelay()
            // Bring hint relays into the pool so the REQ reaches them too;
            // released again in onCleared alongside the search relay.
            relayHints
                .map { RelayPool.normalize(it) }
                .filter { RelayPool.isValidRelayUrl(it) && it !in acquiredHintRelays }
                .forEach { hint ->
                    pool.acquireRelay(hint)
                    acquiredHintRelays += hint
                }
            // Snapshot of every relay the REQ goes out on; the lookup is done
            // when they have ALL answered EOSE (or the event shows up).
            val expectedRelays = pool.relayUrls()
            val subId = pool.subscribeTo(
                listOf(Filter(ids = listOf(eventId), limit = 1)),
                label = "search-event",
                relays = null,
            )
            try {
                var found: Event? = null
                val eoseRelays = HashSet<String>()
                val terminal = withTimeoutOrNull(Tunables.SEARCH_EOSE_TIMEOUT_MS) {
                    pool.messages.first { (relayUrl, message) ->
                        when {
                            message is RelayMessage.EventMessage &&
                                message.subscriptionId == subId &&
                                message.event.id.equals(eventId, ignoreCase = true) &&
                                message.event.verify() -> {
                                found = message.event
                                true
                            }
                            message is RelayMessage.EndOfStoredEvents &&
                                message.subscriptionId == subId -> {
                                eoseRelays += RelayPool.normalize(relayUrl)
                                // Keep waiting: another relay may still hold
                                // the note even after the first EOSE lands.
                                eoseRelays.containsAll(expectedRelays)
                            }
                            else -> false
                        }
                    }
                }
                val event = found
                when {
                    event != null ->
                        _uiState.update { SearchUiState.EventInput(eventId, event = event, loading = false) }
                    terminal == null ->
                        _uiState.update { SearchUiState.EventInput(eventId, loading = false, error = "Timed out while searching for this event.") }
                    else ->
                        _uiState.update { SearchUiState.EventInput(eventId, loading = false, error = "No matching event was returned by the relays.") }
                }
            } finally {
                pool.unsubscribe(subId)
            }
        }
    }

    fun openInMainFeed(event: Event) = eventOpenCoordinator.openInMainFeed(event)

    /** Fetch one metadata event for a pasted npub, scoped to the search relay. */
    private fun fetchProfileForPubkey(hex: String) {
        ensureSearchRelay()
        val subId = pool.subscribeTo(
            listOf(Filter(kinds = listOf(EventKind.METADATA), authors = listOf(hex), limit = 1)),
            label = "search-profile-by-pubkey",
            relays = setOf(Tunables.SEARCH_RELAY),
        )
        profileLookupJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(Tunables.SEARCH_EOSE_TIMEOUT_MS) {
                    pool.messages.takeWhile { (relayUrl, msg) ->
                        if (relayUrl != Tunables.SEARCH_RELAY) return@takeWhile true
                        when (msg) {
                            is RelayMessage.EventMessage -> {
                                if (msg.subscriptionId == subId && msg.event.kind == EventKind.METADATA &&
                                    msg.event.verify() && msg.event.pubkey == hex
                                ) {
                                    profileRepository.processEvent(msg.event)
                                    val fresh = profileRepository.getProfile(hex)
                                    _uiState.update { state ->
                                        if (state is SearchUiState.NpubInput && state.pubkey == hex) {
                                            state.copy(profile = fresh)
                                        } else state
                                    }
                                }
                                true
                            }
                            is RelayMessage.EndOfStoredEvents -> msg.subscriptionId != subId
                            else -> true
                        }
                    }.collect()
                }
            } finally {
                pool.unsubscribe(subId)
            }
        }
    }

    private suspend fun searchProfiles(query: String) {
        val normalizedQuery = ProfileSearch.normalize(query)
        val previouslyVisible = (_uiState.value as? SearchUiState.Results)
            ?.profiles
            .orEmpty()
            .filter { match -> match.profile?.let { ProfileSearch.matches(query, it) } == true }
        val cachedMatches = profileRepository.searchCachedProfiles(query, limit = 40)
            .map { (pubkey, profile) -> ProfileMatch(pubkey, profile) }

        _uiState.update {
            SearchUiState.Results(
                profiles = mergeMatches(query, previouslyVisible + cachedMatches),
                query = normalizedQuery,
                isSearching = true,
            )
        }

        ensureSearchRelay()
        val filters = ProfileSearch.relayQueryVariants(query).map { relayQuery ->
            Filter(kinds = listOf(EventKind.METADATA), search = relayQuery, limit = RELAY_PROFILE_LIMIT)
        }
        val subId = pool.subscribeTo(
            filters,
            label = "search-profiles",
            relays = setOf(Tunables.SEARCH_RELAY),
        )
        val cacheMonitor = viewModelScope.launch(Dispatchers.Default) {
            // ProfileRepository loads its persisted cache asynchronously. Keep
            // this active query in sync so a late cache load cannot leave an
            // empty or incomplete relay result on screen.
            profileRepository.profiles.collect { profiles ->
                if (_query.value.trim() != query) return@collect
                val freshMatches = profiles
                    .filter { (_, profile) -> ProfileSearch.matches(query, profile) }
                    .map { (pubkey, profile) -> ProfileMatch(pubkey, profile) }
                _uiState.update { state ->
                    if (state is SearchUiState.Results && state.query == normalizedQuery) {
                        state.copy(profiles = mergeMatches(query, state.profiles + freshMatches))
                    } else state
                }
            }
        }

        try {
            // Complete on EOSE or timeout. A result list stays visible while the
            // relay is queried, and every event is merged into—not substituted
            // for—the cached list so late relay responses cannot make matches blink.
            withTimeoutOrNull(Tunables.SEARCH_EOSE_TIMEOUT_MS) {
                pool.messages.takeWhile { (relayUrl, msg) ->
                    if (relayUrl != Tunables.SEARCH_RELAY) return@takeWhile true
                    when (msg) {
                        is RelayMessage.EventMessage -> {
                            if (msg.subscriptionId == subId &&
                                msg.event.kind == EventKind.METADATA &&
                                msg.event.verify() && _query.value.trim() == query
                            ) {
                                val incoming = ProfileContent.parse(msg.event.content)
                                if (incoming != null && ProfileSearch.matches(query, incoming)) {
                                    profileRepository.processEvent(msg.event)
                                    val fresh = profileRepository.getProfile(msg.event.pubkey) ?: incoming
                                    if (ProfileSearch.matches(query, fresh)) {
                                        _uiState.update { state ->
                                            if (state is SearchUiState.Results && state.query == normalizedQuery) {
                                                state.copy(
                                                    profiles = mergeMatches(
                                                        query,
                                                        state.profiles + ProfileMatch(msg.event.pubkey, fresh),
                                                    ),
                                                    isSearching = true,
                                                )
                                            } else state
                                        }
                                    }
                                }
                            }
                            true
                        }
                        is RelayMessage.EndOfStoredEvents -> {
                            if (msg.subscriptionId == subId) {
                                markSearchFinished(normalizedQuery)
                                false
                            } else true
                        }
                        else -> true
                    }
                }.collect()
            }
        } finally {
            cacheMonitor.cancel()
            pool.unsubscribe(subId)
            if (_query.value.trim() == query) markSearchFinished(normalizedQuery)
        }
    }

    private fun mergeMatches(query: String, matches: List<ProfileMatch>): List<ProfileMatch> =
        matches.asSequence()
            .filter { it.profile != null && ProfileSearch.matches(query, it.profile) }
            .associateBy { it.pubkey }
            .values
            .sortedWith(
                compareBy<ProfileMatch> { ProfileSearch.normalize(it.profile?.bestName ?: "") }
                    .thenBy { it.pubkey },
            )
            .take(MAX_PROFILE_RESULTS)

    private fun markSearchFinished(normalizedQuery: String) {
        _uiState.update { state ->
            if (state is SearchUiState.Results && state.query == normalizedQuery) {
                state.copy(isSearching = false)
            } else state
        }
    }

    private fun ensureSearchRelay() {
        if (!searchRelayAdded) {
            pool.acquireRelay(Tunables.SEARCH_RELAY)
            searchRelayAdded = true
        }
    }

    override fun onCleared() {
        eventLookupJob?.cancel()
        profileLookupJob?.cancel()
        if (searchRelayAdded) {
            pool.releaseRelay(Tunables.SEARCH_RELAY)
            searchRelayAdded = false
        }
        acquiredHintRelays.forEach { pool.releaseRelay(it) }
        acquiredHintRelays.clear()
    }

    private companion object {
        const val RELAY_PROFILE_LIMIT = 20
        const val MAX_PROFILE_RESULTS = 50
    }
}
