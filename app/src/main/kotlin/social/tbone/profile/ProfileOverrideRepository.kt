package social.tbone.profile

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import social.tbone.account.AccountRepository
import social.tbone.nostr.ProfileContent
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Active-account view and mutation API for private profile display overrides. */
@Singleton
class ProfileOverrideRepository @Inject constructor(
    private val store: ProfileOverrideStore,
    private val accountRepository: AccountRepository,
    scope: CoroutineScope,
) {
    private val _activeOverrides = MutableStateFlow<Map<String, ProfileOverride>>(emptyMap())
    val activeOverrides: StateFlow<Map<String, ProfileOverride>> = _activeOverrides.asStateFlow()

    @Volatile
    private var activeOwner: String? = null

    /** Invalidates slow loads after an account switch or a duress wipe. */
    private val overrideGeneration = AtomicLong(0L)
    private val overrideLock = Any()

    init {
        scope.launch {
            accountRepository.activeAccount
                .map { it?.pubkey }
                .distinctUntilChanged()
                .collect { owner ->
                    val generation = synchronized(overrideLock) {
                        val next = overrideGeneration.incrementAndGet()
                        activeOwner = owner
                        _activeOverrides.value = emptyMap()
                        next
                    }
                    if (owner != null) {
                        val loaded = load(owner)
                        publishIfCurrent(generation, owner, loaded)
                    }
                }
        }
        // Use the raw account list, including hidden identities.  UNREADABLE
        // data fails closed: an account decoding problem must not delete aliases.
        scope.launch {
            combine(accountRepository.startupStatus, accountRepository.allAccounts) { status, accounts ->
                status to accounts
            }.collect { (status, accounts) ->
                if (status == social.tbone.account.AccountStartupStatus.UNREADABLE) return@collect
                val currentOwners = accounts.map { it.pubkey }.toSet()
                val removedOwners = overrideOwnersToPrune(status, store.owners(), currentOwners)
                removedOwners.forEach { owner ->
                    runCatching { store.removeOwner(owner) }
                }
            }
        }
    }

    private suspend fun load(owner: String): Map<String, ProfileOverride> =
        store.forOwner(owner).associateBy { it.targetPubkey }

    suspend fun setNickname(ownerPubkey: String, targetPubkey: String, nickname: String?) {
        val clean = nickname?.trim()?.takeIf { it.isNotEmpty() }
        val current = store.get(ownerPubkey, targetPubkey)
        val updated = (current ?: ProfileOverride(ownerPubkey, targetPubkey)).copy(
            nickname = clean,
            updatedAt = System.currentTimeMillis(),
        )
        if (updated.isEmpty) store.delete(ownerPubkey, targetPubkey)
        else store.upsert(updated)
        refreshIfActive(ownerPubkey)
    }

    suspend fun setPicture(ownerPubkey: String, targetPubkey: String, uri: Uri) {
        val current = store.get(ownerPubkey, targetPubkey)
        val oldPath = current?.picturePath
        val newPath = store.savePicture(ownerPubkey, targetPubkey, uri)
        try {
            val updated = (current ?: ProfileOverride(ownerPubkey, targetPubkey)).copy(
                picturePath = newPath,
                updatedAt = System.currentTimeMillis(),
            )
            store.upsert(updated)
        } catch (failure: Throwable) {
            runCatching { store.deletePicture(newPath) }
            throw failure
        }
        if (oldPath != null && oldPath != newPath) {
            runCatching { store.deletePicture(oldPath) }
        }
        refreshIfActive(ownerPubkey)
    }

    suspend fun reset(ownerPubkey: String, targetPubkey: String) {
        store.delete(ownerPubkey, targetPubkey)
        refreshIfActive(ownerPubkey)
    }

    private suspend fun refreshIfActive(ownerPubkey: String) {
        if (activeOwner != ownerPubkey) return
        val generation = overrideGeneration.get()
        val loaded = load(ownerPubkey)
        publishIfCurrent(generation, ownerPubkey, loaded)
    }

    private fun publishIfCurrent(generation: Long, owner: String, loaded: Map<String, ProfileOverride>) {
        synchronized(overrideLock) {
            if (generation == overrideGeneration.get() && activeOwner == owner) {
                _activeOverrides.value = loaded
            }
        }
    }

    /** Apply only nickname/picture; every other raw metadata field is retained. */
    fun applyTo(profile: ProfileContent?, override: ProfileOverride?): ProfileContent? {
        if (profile == null && override == null) return null
        val base = profile ?: ProfileContent()
        if (override == null) return base
        val nickname = override.nickname?.trim()?.takeIf { it.isNotEmpty() }
        val privatePicture = override.picturePath
            ?.takeIf { store.isPrivatePicture(it) }
            ?.let { java.io.File(it).toURI().toString() }
        return base.copy(
            displayName = nickname ?: base.displayName,
            picture = privatePicture ?: base.picture,
        )
    }

    /** Clear only the active in-memory projection during a duress wipe. */
    fun clearMemory() {
        synchronized(overrideLock) {
            overrideGeneration.incrementAndGet()
            activeOwner = null
            _activeOverrides.value = emptyMap()
        }
    }
}
