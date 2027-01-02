package social.tbone.translation

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.duckduckgo.translatekit.ModelSpec
import com.duckduckgo.translatekit.TranslateKit
import com.duckduckgo.translatekit.TranslationModel

/** Native calls are blocking and are serialized by NoteTranslationManager. */
@RequiresApi(Build.VERSION_CODES.P)
internal class TranslateKitEngineApi28 : TranslationNativeEngine {
    private val models = LinkedHashMap<String, TranslationModel>(4, 0.75f, true)

    override fun detect(context: Context, text: String): DetectedLanguage {
        initialize(context)
        val result = TranslateKit.detectLanguage(text)
        return DetectedLanguage(
            code = result.language.orEmpty(),
            reliable = result.isReliable,
            alternatives = result.topLanguages.map { it.language to it.percent },
        )
    }

    override fun translate(context: Context, pack: InstalledTranslationPack, text: String): String {
        initialize(context)
        val model = modelFor(pack)
        return translatePreservingTokens(text) { inputs ->
            model.translate(inputs, isHtml = false).map { it.text }
        }
    }

    override fun close() {
        models.values.forEach { runCatching { it.close() } }
        models.clear()
    }

    private fun initialize(context: Context) {
        TranslateKit.init(context)
        check(TranslateKit.isInitialized()) { "translate-kit native library is unavailable on this device" }
    }

    private fun modelFor(pack: InstalledTranslationPack): TranslationModel {
        val key = pack.spec.directoryName
        models[key]?.let { return it }

        // One worker and at most two mmap'd models bound Fast-mode RAM use.
        while (models.size >= 2) {
            val eldest = models.entries.first()
            models.remove(eldest.key)
            runCatching { eldest.value.close() }
        }
        val model = TranslateKit.loadModel(
            ModelSpec(
                sourceLang = pack.spec.source,
                targetLang = "en",
                modelPath = pack.model.absolutePath,
                vocabPaths = pack.vocabulary.map { it.absolutePath },
                shortlistPath = pack.shortlist.absolutePath,
                configYaml = pack.config.absolutePath,
                numWorkers = 1,
            ),
        )
        models[key] = model
        return model
    }
}
