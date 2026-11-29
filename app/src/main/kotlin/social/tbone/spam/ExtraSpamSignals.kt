package social.tbone.spam

import social.tbone.nostr.Event
import java.net.URI
import java.util.Locale

/** No requests, DNS resolution or redirect following. Inspect the same parsed URL components. */
object DeceptiveLinks {
    private val urls = Regex("(?i)https?://[^\\s<>]+")
    fun matches(text: String): Boolean = urls.findAll(text).any { match ->
        val uri = runCatching { URI(match.value.trimEnd('.', ',', ')', ']', '!', ';')) }.getOrNull()
        val info = uri?.userInfo.orEmpty()
        // A domain-like name BEFORE @ is not the destination host.
        uri?.host != null && info.contains('.') && info.any { it.isLetter() }
    }
}

/** Conservative ASCII-word obfuscation only; never bans RTL, ZWJ/ZWNJ or non-Latin scripts. */
object InvisibleText {
    private val embedded = Regex("[A-Za-z][\\u200B\\u2060\\uFEFF]+(?=[A-Za-z])")
    private val padding = Regex("[\\u200B\\u2060\\uFEFF]{3,}")
    fun matches(text: String): Boolean {
        if (text.count { it in 'a'..'z' || it in 'A'..'Z' } < 6) return false
        if (padding.containsMatchIn(text) || embedded.findAll(text).take(2).count() >= 2) return true
        // Overrides in otherwise Latin text can visually disguise a destination/pitch.
        return text.any { it == '\u202D' || it == '\u202E' } &&
            text.none { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }
    }
}

/** Distinct events, same author, >=40 letters, third occurrence in a 30-minute event-time window. */
object RepeatedAuthorLedger {
    private const val WINDOW = 1800L
    private val whitespace = Regex("\\s+")
    private data class Stamp(val time: Long, val id: String)
    private val messages = LinkedHashMap<Pair<String, String>, MutableList<Stamp>>()
    fun key(text: String): String? {
        if (text.count { it.isLetter() } < 40) return null
        return LookalikeFilter.fold(text).lowercase(Locale.ROOT).trim().replace(whitespace, " ")
    }
    @Synchronized fun observe(event: Event): Boolean {
        val key = key(event.content)?.let { event.pubkey to it } ?: return false
        val rows = messages.getOrPut(key) { mutableListOf() }
        if (rows.any { it.id == event.id }) return false
        rows.add(Stamp(event.createdAt, event.id))
        rows.sortWith(compareBy<Stamp> { it.time }.thenBy { it.id })
        while (rows.size > 64) rows.removeAt(0)
        while (messages.size > 2000) messages.remove(messages.keys.first())
        return rows.size >= 3
    }
    @Synchronized fun isFlagged(event: Event): Boolean {
        val key = key(event.content)?.let { event.pubkey to it } ?: return false
        val rows = messages[key].orEmpty()
        val earlier = rows.count { it.id != event.id && it.time >= event.createdAt - WINDOW &&
            (it.time < event.createdAt || (it.time == event.createdAt && it.id < event.id)) }
        return earlier >= 2
    }
    @Synchronized fun clear() = messages.clear()
}
