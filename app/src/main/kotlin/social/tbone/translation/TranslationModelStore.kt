package social.tbone.translation

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import social.tbone.di.ImageClientProvider
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TranslationPackInstallState {
    data object NotInstalled : TranslationPackInstallState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : TranslationPackInstallState
    data class Installed(val directory: File) : TranslationPackInstallState
    data class Error(val message: String) : TranslationPackInstallState
}

data class InstalledTranslationPack(
    val spec: TranslationPackSpec,
    val directory: File,
    val model: File,
    val vocabulary: List<File>,
    val shortlist: File,
    val config: File,
)

/**
 * Private, on-demand storage for Bergamot packs. Downloads use the app's
 * Tor-aware media client, have hard byte caps, and are verified at both the
 * compressed and decompressed layers before atomic installation.
 */
@Singleton
class TranslationModelStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalog: TranslationModelCatalog,
) {
    companion object {
        const val MODELS_DIR_NAME = "translation_models"
        private const val BUFFER_SIZE = 32 * 1024
        private const val MARKER_NAME = ".complete"
    }

    private val modelsDir = File(context.filesDir, MODELS_DIR_NAME)
    private val packMutex = Mutex()
    private val verifiedFiles = mutableSetOf<String>()

    private val _states = MutableStateFlow(scanDiskStates())
    val states: StateFlow<Map<String, TranslationPackInstallState>> = _states.asStateFlow()

    fun isInstalled(spec: TranslationPackSpec): Boolean = isComplete(spec)

    /**
     * Ensures every file in [spec] is present and verified. Existing files are
     * hashed once per process; newly downloaded files are verified as streamed.
     */
    suspend fun ensureInstalled(
        spec: TranslationPackSpec,
        onProgress: (TranslationPackInstallState) -> Unit = {},
    ): InstalledTranslationPack = withContext(Dispatchers.IO) {
        packMutex.withLock {
            val directory = File(modelsDir, spec.directoryName)
            try {
                if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) {
                    throw IOException("Could not create translation model directory")
                }
                val totalCompressed = spec.files.sumOf { it.compressedSize }
                var completedCompressed = 0L
                var lastPercent = -1
                fun report(downloaded: Long) {
                    val percent = ((downloaded * 100L) / totalCompressed.coerceAtLeast(1L))
                        .toInt().coerceIn(0, 100)
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(
                            TranslationPackInstallState.Downloading(percent, downloaded, totalCompressed),
                        )
                        updateState(
                            spec.source,
                            TranslationPackInstallState.Downloading(percent, downloaded, totalCompressed),
                        )
                    }
                }

                report(0L)
                spec.files.forEach { file ->
                    val output = File(directory, file.outputName)
                    val key = fileKey(spec, file)
                    if (output.isFile && output.length() == file.uncompressedSize &&
                        (key in verifiedFiles || sha256File(output) == file.uncompressedSha256)
                    ) {
                        verifiedFiles.add(key)
                        completedCompressed += file.compressedSize
                        report(completedCompressed)
                        return@forEach
                    }

                    val installed = downloadVerifiedFile(spec, file, directory)
                    replaceAtomically(installed, output)
                    verifiedFiles.add(key)
                    completedCompressed += file.compressedSize
                    report(completedCompressed)
                }

                // A marker is written only after every output has passed its
                // exact size and SHA-256 checks. It also invalidates old packs
                // when the pinned catalog changes.
                writeTextAtomic(File(directory, MARKER_NAME), markerText(spec))
                val installed = installedPack(spec, directory)
                updateState(spec.source, TranslationPackInstallState.Installed(directory))
                onProgress(TranslationPackInstallState.Installed(directory))
                installed
            } catch (cancelled: CancellationException) {
                updateState(spec.source, TranslationPackInstallState.NotInstalled)
                throw cancelled
            } catch (error: Throwable) {
                Timber.w(error, "Translation pack install failed for %s", spec.source)
                val message = error.message?.takeIf { it.isNotBlank() } ?: "Could not install language pack"
                updateState(spec.source, TranslationPackInstallState.Error(message))
                onProgress(TranslationPackInstallState.Error(message))
                throw error
            }
        }
    }

    /** Returns paths only for a complete pack; callers should use ensureInstalled. */
    fun installedPackOrNull(spec: TranslationPackSpec): InstalledTranslationPack? =
        if (isComplete(spec)) installedPack(spec, File(modelsDir, spec.directoryName)) else null

    suspend fun wipeForDuress() = withContext(Dispatchers.IO) {
        packMutex.withLock {
            verifiedFiles.clear()
            _states.value = catalog.packs.associate { it.source to TranslationPackInstallState.NotInstalled }
            if (modelsDir.exists() && !modelsDir.deleteRecursively()) {
                throw IOException("Could not delete translation models")
            }
        }
    }

    private suspend fun downloadVerifiedFile(
        spec: TranslationPackSpec,
        file: TranslationPackFile,
        directory: File,
    ): File {
        val compressedPart = File(directory, "${file.outputName}.download.part")
        val outputPart = File(directory, "${file.outputName}.decompress.part")
        runCatching { compressedPart.delete() }
        runCatching { outputPart.delete() }
        try {
            val request = Request.Builder()
                .url(file.url)
                .header("User-Agent", "T-Bone-Android")
                .get()
                .build()
            val call = ImageClientProvider.client.newCall(request)
            val job = currentCoroutineContext()[Job]
            val cancelHandle = job?.invokeOnCompletion { cause ->
                if (cause is CancellationException) call.cancel()
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("download failed (HTTP ${response.code})")
                    val body = response.body ?: throw IOException("empty response body")
                    val reportedLength = body.contentLength()
                    if (reportedLength > file.compressedSize) {
                        throw IOException("remote file exceeds the pinned size limit")
                    }
                    val compressedHash = copyCompressed(body.byteStream(), compressedPart, file.compressedSize)
                    if (compressedHash != file.compressedSha256 || compressedPart.length() != file.compressedSize) {
                        throw IOException("compressed checksum verification failed for ${file.outputName}")
                    }
                }
            } catch (cancelled: CancellationException) {
                call.cancel()
                throw cancelled
            } catch (error: Throwable) {
                call.cancel()
                throw error
            } finally {
                cancelHandle?.dispose()
            }

            val outputHash = decompressVerified(compressedPart, outputPart, file)
            if (outputHash != file.uncompressedSha256 || outputPart.length() != file.uncompressedSize) {
                throw IOException("decompressed checksum verification failed for ${file.outputName}")
            }
            // Keep only the verified, decompressed pack files. The compressed
            // download is no longer needed and would double pack storage use.
            runCatching { compressedPart.delete() }
            return outputPart
        } catch (error: Throwable) {
            runCatching { compressedPart.delete() }
            runCatching { outputPart.delete() }
            throw error
        }
    }

    private fun copyCompressed(input: java.io.InputStream, destination: File, expectedSize: Long): String {
        val digest = newSha256()
        var total = 0L
        FileOutputStream(destination).use { output ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > expectedSize) throw IOException("compressed file exceeds its pinned size")
                digest.update(buffer, 0, count)
                output.write(buffer, 0, count)
            }
            output.fd.sync()
        }
        if (total != expectedSize) throw IOException("compressed file has an unexpected size")
        return digest.hex()
    }

    private fun decompressVerified(compressed: File, destination: File, file: TranslationPackFile): String {
        val digest = newSha256()
        var total = 0L
        GZIPInputStream(FileInputStream(compressed)).use { input ->
            FileOutputStream(destination).use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > file.uncompressedSize) {
                        throw IOException("decompressed file exceeds its pinned size (possible zip bomb)")
                    }
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
                output.fd.sync()
            }
        }
        if (total != file.uncompressedSize) throw IOException("decompressed file has an unexpected size")
        return digest.hex()
    }

    private fun installedPack(spec: TranslationPackSpec, directory: File): InstalledTranslationPack {
        val model = File(directory, spec.model.outputName)
        val shortlist = File(directory, spec.shortlist.outputName)
        val vocabulary = spec.vocabularyFiles.map { File(directory, it.outputName) }
        val config = File(directory, "bergamot-fast.yml")
        writeTextAtomic(config, configYaml(spec, model, vocabulary, shortlist))
        return InstalledTranslationPack(spec, directory, model, vocabulary, shortlist, config)
    }

    private fun configYaml(
        spec: TranslationPackSpec,
        model: File,
        vocabulary: List<File>,
        shortlist: File,
    ): String = buildString {
        append("relative-paths: false\n")
        append("models:\n- \"").append(yamlPath(model)).append("\"\n")
        append("vocabs:\n")
        vocabulary.forEach { append("- \"").append(yamlPath(it)).append("\"\n") }
        if (vocabulary.size == 1) append("- \"").append(yamlPath(vocabulary[0])).append("\"\n")
        append("shortlist:\n- \"").append(yamlPath(shortlist)).append("\"\n- false\n")
        append("beam-size: 1\n")
        append("normalize: 1.0\n")
        append("word-penalty: 0\n")
        append("max-length-break: 128\n")
        append("mini-batch-words: 1024\n")
        append("workspace: 128\n")
        append("max-length-factor: 2.0\n")
        append("skip-cost: true\n")
        append("cpu-threads: 0\n")
        append("quiet: true\n")
        append("quiet-translation: true\n")
        append("gemm-precision: int8shiftAlphaAll\n")
        append("alignment: soft\n")
        append("ssplit-mode: paragraph\n")
    }

    private fun yamlPath(file: File): String = file.absolutePath
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

    private fun markerText(spec: TranslationPackSpec): String = buildString {
        append("schema=1\n")
        spec.files.sortedBy { it.outputName }.forEach { file ->
            append(file.outputName).append(':').append(file.uncompressedSize).append(':')
                .append(file.uncompressedSha256.lowercase()).append('\n')
        }
    }

    private fun isComplete(spec: TranslationPackSpec): Boolean {
        val directory = File(modelsDir, spec.directoryName)
        val marker = File(directory, MARKER_NAME)
        if (!marker.isFile || marker.readText() != markerText(spec)) return false
        return spec.files.all { file ->
            val output = File(directory, file.outputName)
            output.isFile && output.length() == file.uncompressedSize
        }
    }

    private fun scanDiskStates(): Map<String, TranslationPackInstallState> =
        catalog.packs.associate { spec ->
            val directory = File(modelsDir, spec.directoryName)
            spec.source to if (isComplete(spec)) {
                TranslationPackInstallState.Installed(directory)
            } else {
                TranslationPackInstallState.NotInstalled
            }
        }

    private fun updateState(source: String, state: TranslationPackInstallState) {
        _states.value = _states.value + (source to state)
    }

    private fun fileKey(spec: TranslationPackSpec, file: TranslationPackFile): String =
        "${spec.directoryName}/${file.outputName}"

    private fun sha256File(file: File): String {
        val digest = newSha256()
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.hex()
    }

    private fun newSha256(): MessageDigest = MessageDigest.getInstance("SHA-256")

    private fun MessageDigest.hex(): String = digest().joinToString("") { "%02x".format(it) }

    private fun replaceAtomically(source: File, target: File) {
        if (source.renameTo(target)) return
        val displaced = File(target.parentFile, "${target.name}.old.${System.nanoTime()}")
        val hadTarget = target.exists()
        if (hadTarget && !target.renameTo(displaced)) throw IOException("Could not replace existing model file")
        if (!source.renameTo(target)) {
            if (hadTarget && displaced.exists()) displaced.renameTo(target)
            source.copyTo(target, overwrite = false)
            source.delete()
        }
        if (displaced.exists()) displaced.delete()
    }

    private fun writeTextAtomic(target: File, text: String) {
        val temporary = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(temporary).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        replaceAtomically(temporary, target)
    }
}
