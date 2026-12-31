package social.tbone.ui.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import social.tbone.account.AccountRepository
import social.tbone.account.signer.NostrSignerFactory
import social.tbone.db.ProfileDao
import social.tbone.lists.RelayListFetcher
import social.tbone.media.MediaProcessor
import social.tbone.media.blossom.BlossomUploader
import social.tbone.nostr.*
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import social.tbone.profile.ProfileDraft
import social.tbone.profile.ProfileRepository
import social.tbone.profile.mergeProfileMetadata

data class ProfileEditUiState(
    val owner: String? = null,
    val loading: Boolean = true,
    val uploading: Boolean = false,
    val saving: Boolean = false,
    val draft: ProfileDraft = ProfileDraft(),
    val original: ProfileDraft = ProfileDraft(),
    val error: String? = null,
    val done: Boolean = false,
) {
    val dirty: Boolean get() = draft != original
    val busy: Boolean get() = loading || uploading || saving
}

/** Stage all fields/uploads, then merge only edited fields into fresh raw metadata and sign once. */
@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accountRepository: AccountRepository,
    private val signerFactory: NostrSignerFactory,
    private val blossomUploader: BlossomUploader,
    private val profileRepository: ProfileRepository,
    private val pool: RelayPool,
    private val fetcher: RelayListFetcher,
    private val profileDao: ProfileDao,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProfileEditUiState())
    val uiState = _uiState.asStateFlow()
    private var sessionEvent: Event? = null
    private var cachedContent: JsonObject = JsonObject(emptyMap())
    private var cachedTimestamp = 0L

    init {
        viewModelScope.launch {
            accountRepository.activeAccount.map { it?.pubkey }.distinctUntilChanged().collectLatest { load(it) }
        }
    }
    fun reload() { viewModelScope.launch { load(accountRepository.activeAccount.first()?.pubkey) } }
    private suspend fun load(owner: String?) {
        sessionEvent = null; cachedContent = JsonObject(emptyMap()); cachedTimestamp = 0
        _uiState.value = ProfileEditUiState(owner = owner)
        if (owner == null) { _uiState.value = ProfileEditUiState(loading = false, error = "no active account"); return }
        try {
            val account = accountRepository.activeAccount.first()?.takeIf { it.pubkey == owner } ?: return
            val cached = withContext(Dispatchers.IO) { profileDao.getByPubkey(owner) }
            val relays = account.effectiveRelays()
            val fetched = if (relays.isEmpty()) null else fetcher.fetchLatest(owner, EventKind.METADATA, relays)
            sessionEvent = fetched?.event
            cachedTimestamp = maxOf(cached?.createdAt ?: 0, sessionEvent?.createdAt ?: 0)
            val raw = if ((sessionEvent?.createdAt ?: -1) >= (cached?.createdAt ?: 0)) sessionEvent?.content else cached?.contentJson
            cachedContent = raw?.let { NostrJson.parseToJsonElement(it) as? JsonObject } ?: JsonObject(emptyMap())
            val profile = raw?.let(ProfileContent::parse) ?: profileRepository.getRawProfile(owner) ?: ProfileContent()
            val draft = ProfileDraft.from(profile)
            if (accountRepository.activeAccount.first()?.pubkey != owner) return
            _uiState.value = ProfileEditUiState(owner = owner, loading = false, draft = draft, original = draft,
                error = if (fetched?.event == null && fetched?.allRelaysAnswered != true) "could not refresh profile; showing cached data. Save will retry relays." else null)
        } catch (e: CancellationException) { throw e }
          catch (e: Exception) { _uiState.update { it.copy(loading = false, error = e.message ?: "could not load profile") } }
    }
    fun edit(transform: (ProfileDraft) -> ProfileDraft) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(draft = transform(it.draft), done = false, error = null) }
    }
    fun setImage(uri: Uri, banner: Boolean) {
        val state = _uiState.value
        if (state.busy || state.owner == null) return
        _uiState.update { it.copy(uploading = true, error = null, done = false) }
        viewModelScope.launch {
            var file: java.io.File? = null
            try {
                val signer = signerFactory.forActiveAccount()?.takeIf { it.pubkey == state.owner } ?: error("account changed or signer unavailable")
                val prepared = withContext(Dispatchers.IO) {
                    MediaProcessor.prepareImageMedia(context, uri, maxBytes = MediaProcessor.AVATAR_MAX_BYTES, compress = true)
                } ?: error("could not read image")
                file = prepared.file
                val url = blossomUploader.upload(prepared.file, prepared.mime, preferredServer = null, signer = signer,
                    alt = if (banner) "Profile banner" else "Profile picture", extension = prepared.extension)
                check(accountRepository.activeAccount.first()?.pubkey == state.owner) { "account changed — image not applied" }
                _uiState.update { if (it.owner == state.owner) it.copy(uploading = false, draft = if (banner) it.draft.copy(banner = url) else it.draft.copy(picture = url)) else it }
            } catch (e: CancellationException) { throw e }
              catch (e: Throwable) {
                  val message = if (e is OutOfMemoryError) "out of memory while preparing the image; try a smaller photo"
                      else e.message ?: "upload failed"
                  _uiState.update { if (it.owner == state.owner) it.copy(uploading = false, error = message) else it }
              }
            finally { file?.delete() }
        }
    }
    fun save() {
        val state = _uiState.value
        val owner = state.owner ?: return
        if (state.busy || !state.dirty) return
        state.draft.validationError(state.original)?.let { message -> _uiState.update { it.copy(error = message) }; return }
        _uiState.update { it.copy(saving = true, done = false, error = null) }
        viewModelScope.launch {
            try {
                val account = accountRepository.activeAccount.first()?.takeIf { it.pubkey == owner } ?: error("account changed")
                val relays = account.effectiveRelays()
                check(relays.isNotEmpty()) { "no relays configured" }
                val fetched = fetcher.fetchLatest(owner, EventKind.METADATA, relays)
                val base = listOfNotNull(fetched.event, sessionEvent).maxByOrNull { it.createdAt }
                check(base != null || (cachedTimestamp == 0L && fetched.allRelaysAnswered)) { "could not safely read your current profile — nothing published" }
                check((base?.createdAt ?: 0) >= cachedTimestamp) { "relay profile is older than the cache — retry after relays sync" }
                val raw = base?.let { NostrJson.parseToJsonElement(it.content) as JsonObject } ?: cachedContent
                val merged = mergeProfileMetadata(raw, state.original, state.draft)
                val oldProfile = base?.content?.let(ProfileContent::parse)
                val removedUrls = buildSet {
                    if (state.draft.picture != state.original.picture) oldProfile?.picture?.let(::add)
                    if (state.draft.banner != state.original.banner) oldProfile?.banner?.let(::add)
                }
                val tags = base?.tags.orEmpty().filterNot { tag ->
                    tag.firstOrNull()?.toString() == "\"imeta\"" && tag.any { value -> value.toString().trim('"').removePrefix("url ") in removedUrls }
                }
                val now = System.currentTimeMillis() / 1000
                check((base?.createdAt ?: 0) <= now + 59) { "profile timestamp is in the future; check your clock" }
                val signer = signerFactory.forActiveAccount()?.takeIf { it.pubkey == owner } ?: error("no matching signer")
                val signed = signer.signEvent(UnsignedEvent(pubkey = owner, kind = EventKind.METADATA,
                    createdAt = maxOf(now, (base?.createdAt ?: 0) + 1), content = merged.toString(), tags = tags)).getOrThrow()
                check(accountRepository.activeAccount.first()?.pubkey == owner) { "account changed — nothing published" }
                val targets = relays.map(RelayPool::normalize).filter(RelayPool::isValidRelayUrl).toSet()
                targets.forEach(pool::acquireRelay)
                val accepted = try {
                    withTimeoutOrNull(12_000L) {
                        pool.messages.onSubscription { pool.publishTo(signed, targets) }.first { pm ->
                            RelayPool.normalize(pm.relayUrl) in targets && (pm.message as? RelayMessage.Ok)?.let { it.eventId == signed.id && it.accepted } == true
                        }
                    } != null
                } finally { targets.forEach(pool::releaseRelay) }
                check(accepted) { "no relay confirmed the update. Your draft is kept; retry Save." }
                profileRepository.processEvent(signed)
                val updated = ProfileContent.parse(signed.content) ?: error("invalid signed profile")
                accountRepository.updateAccount(owner) { it.copy(displayName = updated.bestName, pictureUrl = updated.picture) }
                if (_uiState.value.owner == owner) { sessionEvent = signed; cachedContent = merged; cachedTimestamp = signed.createdAt }
                _uiState.update { if (it.owner == owner) it.copy(saving = false, original = state.draft, done = true) else it }
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) { _uiState.update { if (it.owner == owner) it.copy(saving = false, error = e.message ?: "save failed") else it } }
        }
    }
}
