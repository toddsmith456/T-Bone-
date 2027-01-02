package social.tbone.translation

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** One verified, decompressed file belonging to a Bergamot language pack. */
@Serializable
data class TranslationPackFile(
    val role: String,
    val url: String,
    val outputName: String,
    val compressedSize: Long,
    val compressedSha256: String,
    val uncompressedSize: Long,
    val uncompressedSha256: String,
)

/** A single directional, non-English to English Fast model pack. */
@Serializable
data class TranslationPackSpec(
    val source: String,
    val target: String,
    val architecture: String,
    val files: List<TranslationPackFile>,
) {
    val model: TranslationPackFile get() = files.single { it.role == "model" }
    val shortlist: TranslationPackFile get() = files.single { it.role == "shortlist" }
    val sharedVocab: TranslationPackFile? get() = files.firstOrNull { it.role == "shared_vocab" }
    val sourceVocab: TranslationPackFile? get() = files.firstOrNull { it.role == "source_vocab" }
    val targetVocab: TranslationPackFile? get() = files.firstOrNull { it.role == "target_vocab" }

    val vocabularyFiles: List<TranslationPackFile>
        get() {
            val shared = sharedVocab
            val source = sourceVocab
            val target = targetVocab
            return when {
                shared != null -> listOf(shared)
                source != null && target != null -> listOf(source, target)
                else -> emptyList()
            }
        }

    val directoryName: String get() = "${source}-en"
}

@Serializable
internal data class TranslationCatalogDocument(
    val schema: Int,
    val packs: List<TranslationPackSpec>,
)

/**
 * Pinned intake of Mozilla's public Bergamot registry. No model bytes are
 * bundled. Both compressed and decompressed SHA-256 values are recorded so a
 * damaged download can never become a loaded native model.
 */
@Singleton
class TranslationModelCatalog @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val document: TranslationCatalogDocument by lazy {
        val raw = try {
            context.assets.open(CATALOG_ASSET).bufferedReader().use { it.readText() }
        } catch (error: IOException) {
            throw IOException("Could not read the bundled translation catalog", error)
        }
        Json { ignoreUnknownKeys = true }.decodeFromString<TranslationCatalogDocument>(raw)
            .also { validate(it) }
    }

    val packs: List<TranslationPackSpec> get() = document.packs

    private val bySource: Map<String, TranslationPackSpec> by lazy {
        packs.associateBy { normalizeLanguage(it.source) }
    }

    fun forSource(language: String): TranslationPackSpec? =
        bySource[normalizeLanguage(language)]

    companion object {
        const val CATALOG_ASSET = "translation-models.json"

        /** CLD2 and Mozilla do not always spell the same language code alike. */
        fun normalizeLanguage(language: String): String {
            val normalized = language.trim().lowercase().replace('-', '_')
            return when (normalized) {
                "zh_hant", "zh_tw", "zh_hk", "zh_mo" -> "zh_hant"
                "nob" -> "nb"
                else -> normalized
            }
        }

        private fun validate(document: TranslationCatalogDocument) {
            require(document.schema == 1) { "Unsupported translation catalog schema" }
            require(document.packs.isNotEmpty()) { "Translation catalog is empty" }
            val sources = mutableSetOf<String>()
            document.packs.forEach { pack ->
                require(pack.target == "en") { "Only non-English to English packs are allowed" }
                require(pack.source != "en") { "English source packs are not allowed" }
                require(sources.add(normalizeLanguage(pack.source))) { "Duplicate source language" }
                require(pack.files.any { it.role == "model" }) { "Missing model" }
                require(pack.files.any { it.role == "shortlist" }) { "Missing shortlist" }
                require(pack.vocabularyFiles.isNotEmpty()) { "Missing vocabulary" }
                pack.files.forEach { file ->
                    require(file.url.startsWith("https://")) { "Model URL must use HTTPS" }
                    require(file.outputName.isNotBlank() && '/' !in file.outputName && '\\' !in file.outputName) {
                        "Unsafe model output name"
                    }
                    require(file.compressedSize > 0L && file.uncompressedSize > 0L) { "Invalid model size" }
                    require(file.compressedSha256.matches(SHA256_REGEX)) { "Invalid compressed digest" }
                    require(file.uncompressedSha256.matches(SHA256_REGEX)) { "Invalid model digest" }
                }
            }
        }

        private val SHA256_REGEX = Regex("[0-9a-fA-F]{64}")
    }
}
