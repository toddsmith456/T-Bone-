package social.tbone.translation

import android.content.Context
import social.tbone.nostr.Event
import java.security.MessageDigest

data class TranslationKey(
    val eventId: String,
    val contentSha256: String,
) {
    companion object {
        fun forEvent(event: Event): TranslationKey = from(event.id, event.content)

        fun from(eventId: String, content: String): TranslationKey =
            TranslationKey(eventId, sha256Text(content))
    }
}

enum class TranslationStatus {
    IDLE,
    DETECTING,
    READY,
    TRANSLATING,
    TRANSLATED,
    ERROR,
    UNSUPPORTED,
}

/** In-memory display state. The original Event is never copied or mutated. */
data class NoteTranslationState(
    val key: TranslationKey,
    val status: TranslationStatus = TranslationStatus.IDLE,
    val sourceLanguage: String? = null,
    val canTranslate: Boolean = false,
    val translatedText: String? = null,
    val visible: Boolean = false,
    val sourceTextHash: String = "",
    val progressPercent: Int? = null,
    val message: String? = null,
) {
    val isBusy: Boolean get() = status == TranslationStatus.DETECTING || status == TranslationStatus.TRANSLATING
    val isTranslated: Boolean get() = status == TranslationStatus.TRANSLATED && visible && !translatedText.isNullOrEmpty()

    fun displayText(original: String): String =
        if (isTranslated) translatedText.orEmpty() else original
}

data class DetectedLanguage(
    val code: String,
    val reliable: Boolean,
    val alternatives: List<Pair<String, Int>> = emptyList(),
)

/** Implemented only by the API-28 native bridge. */
internal interface TranslationNativeEngine {
    fun detect(context: Context, text: String): DetectedLanguage
    fun translate(context: Context, pack: InstalledTranslationPack, text: String): String
    fun close()
}

internal fun sha256Text(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}
