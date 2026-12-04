package social.tbone.lists

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import social.tbone.account.AccountRepository
import social.tbone.account.signer.NostrSignerFactory
import social.tbone.nostr.Event
import social.tbone.nostr.Filter
import social.tbone.nostr.NostrJson
import social.tbone.nostr.UnsignedEvent
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import social.tbone.settings.AppSettings
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** What happened when the user pressed MUTE / UNMUTE. */
enum class MuteOutcome {
    /** Offline mode: saved to the local list only (nothing sent anywhere). */
    SAVED_LOCAL,

    /** Online mode: a new NIP-51 mute list was signed and published. */
    PUBLISHED,

    /** Nothing needed doing (already in the requested state). */
    UNCHANGED,

    /** Online mode: no signer available for the active account. */
    NO_SIGNER,

    /** Online mode: no relay answered, so the existing list couldn't be read safely. Nothing was changed. */
    RELAYS_UNREACHABLE,

    /** Online mode: signing failed or was cancelled. */
    SIGN_FAILED,

    /** No active account. */
    NO_ACCOUNT,

    /** Local list is full / invalid target. */
    REJECTED,
}

/**
 * The single source of truth for "who is muted/blocked" for the ACTIVE account.
 *
 *  - Offline mute list ON  → [effectiveMuted] is the local list and NOTHING else.
 *    The relay mute list is neither read nor written.
 *  - Offline mute list OFF → [effectiveMuted] is the account's NIP-51 relay mute list
 *    (kind 10000, public `p` tags) plus any pre-existing device-local blocks from
 *    before this feature existed (so nobody silently becomes un-blocked on update).
 *
 * MUTE/UNMUTE ([setMuted]) edits whichever list is active, and only that one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MuteListRepository @Inject constructor(
    private val accountRepository: AccountRepository,
    private val offline: OfflineListRepository,
    private val fetcher: RelayListFetcher,
    private val pool: RelayPool,
    private val appSettings: AppSettings,
    private val signerFactory: NostrSignerFactory,
    private val muteCodec: MuteListCodec,
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
) {
    /** The relay mute list as last seen for [pubkey]. [event] is null when only the disk cache is known. */
    private data class RelayMute(
        val pubkey: String,
        val muted: Set<String>,
        val createdAt: Long,
        val event: Event?,
    )

    @Serializable
    private data class RelayMuteCache(val createdAt: Long = 0L, val pubkeys: List<String> = emptyList())

    private val _relay = MutableStateFlow<RelayMute?>(null)

    private val activePubkey: Flow<String?> = accountRepository.activeAccount
        .map { it?.pubkey }
        .distinctUntilChanged()

    /** (active pubkey, local mute list state of that account). */
    private val offlineState: Flow<Pair<String?, LocalListState>> = activePubkey.flatMapLatest { pk ->
        if (pk == null) flowOf<Pair<String?, LocalListState>>(null to LocalListState())
        else offline.state(ListType.MUTES, pk).map { pk to it }
    }

    /** Who is hidden right now (see class doc). */
    val effectiveMuted: StateFlow<Set<String>> = combine(
        offlineState, _relay, appSettings.blockedPubkeys,
    ) { (pk, local), relay, legacy ->
        when {
            pk == null -> emptySet()
            local.enabled -> local.pubkeySet()
            else -> (relay?.takeIf { it.pubkey == pk }?.muted ?: emptySet()) + legacy
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** True while the active account's mute list is in offline mode. */
    val offlineEnabled: StateFlow<Boolean> = offlineState
        .map { (pk, local) -> pk != null && local.enabled }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    init {
        // Live-follow the relay mute list ONLY while offline mode is off.
        // The moment offline mode turns on, this subscription is torn down.
        scope.launch {
            offlineState
                .map { (pk, local) -> if (pk != null && !local.enabled) pk else null }
                .distinctUntilChanged()
                .collectLatest { pk ->
                    _relay.value = null
                    if (pk == null) return@collectLatest
                    loadCache(pk)?.let { c ->
                        _relay.value = RelayMute(pk, c.pubkeys.toSet(), c.createdAt, null)
                    }
                    followRelayList(pk)
                }
        }
    }

    private suspend fun followRelayList(pk: String) {
        var subId: String? = null
        val account = accountRepository.activeAccount.first() ?: return
        val targets = account.effectiveRelays().map(RelayPool::normalize).filter(RelayPool::isValidRelayUrl).toSet()
        targets.forEach(pool::acquireRelay)
        try {
            pool.messages
                .onSubscription {
                    subId = pool.subscribeTo(
                        listOf(Filter(authors = listOf(pk), kinds = listOf(KIND), limit = 1)),
                        label = "mute-list",
                        relays = targets,
                    )
                }
                .collect { pm ->
                    val m = pm.message
                    if (m is RelayMessage.EventMessage && m.subscriptionId == subId) {
                        val e = m.event
                        if (e.pubkey == pk && e.kind == KIND && e.verify()) acceptRelayEvent(pk, e)
                    }
                }
        } finally {
            subId?.let { pool.unsubscribe(it) }
            targets.forEach(pool::releaseRelay)
        }
    }

    private suspend fun acceptRelayEvent(pk: String, e: Event) {
        val existing = _relay.value?.takeIf { it.pubkey == pk }
        if (existing?.event != null && newestListEvent(existing.event, e).id == existing.event.id) return
        // Background startup must never launch Amber to decrypt private tags.
        // Explicit Sync / mute editing still requests signer consent through the codec.
        val decoded = muteCodec.decode(e, allowInteractive = false).getOrNull()
        // Never drop previously known private mutes when a signer is locked/cancelled.
        val muted = decoded?.entries?.mapTo(LinkedHashSet()) { it.pubkey }
            ?: (publicMuted(e, pk) + (_relay.value?.takeIf { it.pubkey == pk }?.muted.orEmpty()))
        var accepted = false
        _relay.update { cur ->
            val have = cur?.takeIf { it.pubkey == pk }
            val take = have == null || e.createdAt > have.createdAt ||
                (e.createdAt == have.createdAt && (have.event == null || e.id < have.event.id))
            accepted = take
            if (take) RelayMute(pk, muted, e.createdAt, e) else cur
        }
        if (accepted) saveCache(pk, e.createdAt, muted)
    }

    // ── MUTE / UNMUTE ─────────────────────────────────────────────────────────

    /**
     * Mutes ([muted] = true) or unmutes [target] in whichever list is active.
     *
     * Offline: edits the local list only. Online: signs and publishes an updated
     * NIP-51 mute list that is based on the LATEST list read from the relays
     * (existing tags and the encrypted private part are preserved untouched).
     */
    private val mutationMutex = kotlinx.coroutines.sync.Mutex()

    suspend fun setMuted(target: String, muted: Boolean): MuteOutcome =
        mutationMutex.withLock { setMutedLocked(target, muted) }

    private suspend fun setMutedLocked(target: String, muted: Boolean): MuteOutcome {
        val account = accountRepository.activeAccount.first() ?: return MuteOutcome.NO_ACCOUNT
        val owner = account.pubkey

        // ── Offline mode: local list only. No relay is read or written. ──────
        if (offline.snapshot(ListType.MUTES, owner).enabled) {
            return if (muted) {
                when (offline.add(ListType.MUTES, owner, ListEntry(target))) {
                    AddResult.ADDED -> MuteOutcome.SAVED_LOCAL
                    AddResult.ALREADY_PRESENT -> MuteOutcome.UNCHANGED
                    else -> MuteOutcome.REJECTED
                }
            } else {
                if (offline.remove(ListType.MUTES, owner, target) != null) MuteOutcome.SAVED_LOCAL
                else MuteOutcome.UNCHANGED
            }
        }

        // ── Online mode ──────────────────────────────────────────────────────
        if (target == owner) return MuteOutcome.REJECTED

        // Device-local mutes from before this feature: an UNMUTE always clears them.
        val hadLegacy = target in appSettings.blockedPubkeys.value
        if (!muted && hadLegacy) appSettings.setBlockedPubkeys(appSettings.blockedPubkeys.value - target)

        val signer = signerFactory.forActiveAccount() ?: return MuteOutcome.NO_SIGNER
        if (signer.pubkey != owner) return MuteOutcome.NO_SIGNER

        // Always re-read the newest list from the relays right before changing it, so a stale
        // cache can never overwrite the user's real list.
        if (account.effectiveRelays().isEmpty()) return MuteOutcome.RELAYS_UNREACHABLE
        val fetched = fetcher.fetchLatest(owner, KIND, account.effectiveRelays())
        if (!fetched.allRelaysAnswered && fetched.event == null && _relay.value?.takeIf { it.pubkey == owner }?.event == null) {
            return if (!muted && hadLegacy) MuteOutcome.SAVED_LOCAL else MuteOutcome.RELAYS_UNREACHABLE
        }
        val base: Event? = listOfNotNull(fetched.event, _relay.value?.takeIf { it.pubkey == owner }?.event)
            .reduceOrNull { current, candidate -> newestListEvent(current, candidate) }

        // A newer disk-only cache does not contain the full event (including
        // encrypted/private and unknown tags); never replace it with older data.
        val known = _relay.value?.takeIf { it.pubkey == owner }
        if (known != null && known.event == null && known.createdAt > (base?.createdAt ?: 0L)) {
            return if (!muted && hadLegacy) MuteOutcome.SAVED_LOCAL else MuteOutcome.RELAYS_UNREACHABLE
        }
        if (!sameListWriteContext(account, accountRepository.activeAccount.first()) ||
            offline.snapshot(ListType.MUTES, owner).enabled) return MuteOutcome.REJECTED

        val baseTags: List<JsonArray> = base?.tags ?: emptyList()
        val decoded = base?.let { muteCodec.decode(it).getOrElse { return MuteOutcome.SIGN_FAILED } }
        val alreadyMuted = decoded?.entries?.any { it.pubkey == target } ?: false
        val privateTags = decoded?.privateTags.orEmpty()
        val newPrivateTags = if (muted) privateTags else privateTags.filterNot { it.isPTagFor(target) }
        val newContent = if (base != null && newPrivateTags != privateTags) {
            muteCodec.encodePrivate(base, newPrivateTags).getOrElse { return MuteOutcome.SIGN_FAILED }
        } else base?.content.orEmpty()

        val newTags: List<JsonArray> = if (muted) {
            if (alreadyMuted) return MuteOutcome.UNCHANGED
            baseTags + listOf(buildJsonArray { add(JsonPrimitive("p")); add(JsonPrimitive(target)) })
        } else {
            if (!alreadyMuted) return if (hadLegacy) MuteOutcome.SAVED_LOCAL else MuteOutcome.UNCHANGED
            baseTags.filterNot { it.isPTagFor(target) }
        }

        val now = System.currentTimeMillis() / 1000
        if ((base?.createdAt ?: 0L) > now + 59) return MuteOutcome.REJECTED
        val unsigned = UnsignedEvent(
            pubkey = signer.pubkey,
            // Replaceable event: must be strictly newer than the one it replaces.
            createdAt = maxOf(now, (base?.createdAt ?: 0L) + 1),
            kind = KIND,
            tags = newTags,
            content = newContent,
        )
        val signed = signer.signEvent(unsigned).getOrElse {
            Timber.w(it, "Mute list signing failed")
            return MuteOutcome.SIGN_FAILED
        }
        if (!sameListWriteContext(account, accountRepository.activeAccount.first()) ||
            offline.snapshot(ListType.MUTES, owner).enabled) return MuteOutcome.REJECTED
        val targets = account.effectiveRelays().map(RelayPool::normalize).toSet()
        if (!publishConfirmed(signed, targets)) return MuteOutcome.RELAYS_UNREACHABLE

        // Reflect immediately in the UI instead of waiting for the relay echo.
        val resulting = if (muted) decoded?.entries.orEmpty().map { it.pubkey }.toSet() + target
            else decoded?.entries.orEmpty().map { it.pubkey }.toSet() - target
        _relay.update { RelayMute(owner, resulting, signed.createdAt, signed) }
        saveCache(owner, signed.createdAt, resulting)
        return MuteOutcome.PUBLISHED
    }

    /** A queued websocket send is not a successful mute. Require a relay OK. */
    private suspend fun publishConfirmed(event: Event, targets: Set<String>): Boolean {
        targets.forEach(pool::acquireRelay)
        return try {
            kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                var queued = false
                pool.messages.onSubscription {
                    queued = pool.publishTo(event, targets) > 0
                }.first { pm ->
                    !queued || (RelayPool.normalize(pm.relayUrl) in targets &&
                        (pm.message as? RelayMessage.Ok)?.let { it.eventId == event.id && it.accepted } == true)
                }.let { queued }
            } ?: false
        } finally { targets.forEach(pool::releaseRelay) }
    }

    // ── Helpers used by the offline-list screen ───────────────────────────────

    /** Pre-feature device-local blocks (see class doc). */
    fun legacyBlocked(): Set<String> = appSettings.blockedPubkeys.value

    /** The last relay mute list we saw for [pubkey] (disk cache); used as a fallback copy. */
    suspend fun cachedRelayMuted(pubkey: String): List<String> =
        _relay.value?.takeIf { it.pubkey == pubkey }?.muted?.toList()
            ?: loadCache(pubkey)?.pubkeys.orEmpty()

    // ── Cache ─────────────────────────────────────────────────────────────────

    private suspend fun loadCache(pk: String): RelayMuteCache? {
        val raw = dataStore.data.first()[ListStorageKeys.relayMuteCache(pk)] ?: return null
        return runCatching { NostrJson.decodeFromString(RelayMuteCache.serializer(), raw) }.getOrNull()
    }

    private suspend fun saveCache(pk: String, createdAt: Long, muted: Set<String>) {
        val json = NostrJson.encodeToString(RelayMuteCache.serializer(), RelayMuteCache(createdAt, muted.toList()))
        dataStore.edit { it[ListStorageKeys.relayMuteCache(pk)] = json }
    }

    private fun publicMuted(e: Event, owner: String): Set<String> =
        OfflineListRepository.entriesFromEvent(e, owner).mapTo(LinkedHashSet()) { it.pubkey }

    private fun JsonArray.isPTagFor(pubkey: String): Boolean {
        val name = (getOrNull(0) as? JsonPrimitive)?.content
        val value = (getOrNull(1) as? JsonPrimitive)?.content
        return name == "p" && value?.lowercase() == pubkey
    }

    companion object {
        const val KIND = 10000
    }
}
