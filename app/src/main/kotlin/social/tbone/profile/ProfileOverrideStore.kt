package social.tbone.profile

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import social.tbone.db.ProfileOverrideDao
import social.tbone.db.ProfileOverrideEntity
import social.tbone.db.toProfileOverride
import social.tbone.media.MediaProcessor
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Room records plus app-private files for local profile display overrides. */
@Singleton
class ProfileOverrideStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ProfileOverrideDao,
) {
    private val directory: File = File(context.filesDir, "profile_overrides").apply { mkdirs() }

    suspend fun forOwner(ownerPubkey: String): List<ProfileOverride> =
        dao.forOwner(ownerPubkey).map { it.toProfileOverride() }

    suspend fun owners(): Set<String> = dao.owners().toSet()

    suspend fun get(ownerPubkey: String, targetPubkey: String): ProfileOverride? =
        dao.get(ownerPubkey, targetPubkey)?.toProfileOverride()

    suspend fun upsert(override: ProfileOverride) {
        dao.upsert(
            ProfileOverrideEntity(
                ownerPubkey = override.ownerPubkey,
                targetPubkey = override.targetPubkey,
                nickname = override.nickname?.trim()?.takeIf { it.isNotEmpty() },
                picturePath = override.picturePath,
                updatedAt = override.updatedAt,
            ),
        )
    }

    suspend fun delete(ownerPubkey: String, targetPubkey: String) {
        val existing = get(ownerPubkey, targetPubkey) ?: return
        dao.delete(ownerPubkey, targetPubkey)
        existing.picturePath?.let(::deletePicture)
    }

    /** Remove every override and private image belonging to one removed account. */
    suspend fun removeOwner(ownerPubkey: String) {
        val rows = forOwner(ownerPubkey)
        dao.deleteOwner(ownerPubkey)
        rows.mapNotNull { it.picturePath }.forEach(::deletePicture)
    }

    suspend fun clearAll() {
        dao.clearAll()
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IllegalStateException("Could not remove private profile images")
        }
        directory.mkdirs()
    }

    /**
     * Prepare a small, metadata-clean image and copy it out of cache into the
     * app-private override directory.  The content URI is never persisted.
     */
    suspend fun savePicture(ownerPubkey: String, targetPubkey: String, uri: Uri): String {
        require(ownerPubkey.isNotBlank() && targetPubkey.isNotBlank()) { "Owner and target are required" }
        val prepared = MediaProcessor.prepareImageMedia(
            context = context,
            uri = uri,
            maxBytes = MediaProcessor.AVATAR_MAX_BYTES,
            compress = true,
            outputFormat = "jpeg",
            maximumDimension = LOCAL_AVATAR_DIMENSION,
        ) ?: throw IllegalArgumentException("Could not prepare a private NickPic")
        val extension = localPictureExtension(prepared.extension, prepared.mime)
        val destination = File(
            directory,
            "nickpic_${token(ownerPubkey)}_${token(targetPubkey)}_${UUID.randomUUID()}.$extension",
        )
        try {
            prepared.file.copyTo(destination, overwrite = true)
            if (!destination.isFile || destination.length() <= 0L) {
                throw IllegalStateException("Private NickPic was not stored")
            }
            return destination.absolutePath
        } catch (failure: Throwable) {
            // Do not leave a partial, unreferenced private image behind.
            runCatching { destination.delete() }
            throw failure
        } finally {
            prepared.file.delete()
        }
    }

    /** Only files directly inside our private directory may be displayed. */
    fun isPrivatePicture(path: String): Boolean {
        val candidate = runCatching { File(path).canonicalFile }.getOrNull() ?: return false
        val root = runCatching { directory.canonicalFile }.getOrNull() ?: return false
        val rootPath = root.absolutePath + File.separator
        return candidate.absolutePath.startsWith(rootPath) && candidate.isFile
    }

    fun deletePicture(path: String) {
        if (!isPrivatePicture(path)) return
        val file = File(path).canonicalFile
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("Could not remove private profile image")
        }
    }

    private fun token(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private companion object {
        const val LOCAL_AVATAR_DIMENSION = 512
    }
}
