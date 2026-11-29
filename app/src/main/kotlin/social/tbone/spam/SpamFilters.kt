package social.tbone.spam

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * The two automatic spam signals ported from Satori v0.14.0 (geek's
 * "same message / lookalike letters" checks), plus the shared lookalike
 * folding table they and the hidden-word rules rely on.
 *
 * Both signals are OFF unless the user opts in from Settings → Content
 * filters, and they only ever judge authors outside [the user's own
 * account and follows][social.tbone.settings.ContentFilter] — people you
 * follow get the benefit of the doubt.
 *
 * Design notes (kept faithful to satori-desktop `crates/core/src/filter.rs`):
 *  - mixed-script detection is **per word**, so real multilingual posts
 *    ("Привет мир, hello world") never count — script must switch *inside*
 *    one word;
 *  - the template key folds lookalikes to Latin, reduces URLs to their
 *    host, drops everything but a-z letters, and ignores messages under
 *    40 letters so short greetings can't collide;
 *  - a template only flags once **3 distinct accounts** outside your
 *    network have posted it.
 */
object LookalikeFilter {

    /**
     * Maps a lookalike letter to the Latin letter it imitates — a curated
     * subset of Unicode's confusables table (UTS #39): the Cyrillic, Greek,
     * Cherokee and Armenian letters spam actually uses, plus fullwidth
     * ASCII. Unmapped characters pass through.
     */
    fun foldChar(c: Char): Char = when (c) {
        // Fullwidth ASCII letters and digits.
        in '\uFF21'..'\uFF3A' -> ('A'.code + (c.code - 0xFF21)).toChar()
        in '\uFF41'..'\uFF5A' -> ('a'.code + (c.code - 0xFF41)).toChar()
        in '\uFF10'..'\uFF19' -> ('0'.code + (c.code - 0xFF10)).toChar()
        // Cyrillic.
        'А' -> 'A'
        'В' -> 'B'
        'Е', 'Ё' -> 'E'
        'К' -> 'K'
        'М' -> 'M'
        'Н' -> 'H'
        'О' -> 'O'
        'Р' -> 'P'
        'С' -> 'C'
        'Т' -> 'T'
        'Х' -> 'X'
        'У', 'Ү' -> 'Y'
        'Ѕ' -> 'S'
        'І', 'Ӏ' -> 'I'
        'Ј' -> 'J'
        'Ԛ' -> 'Q'
        'Ԝ' -> 'W'
        'Һ' -> 'h'
        'а' -> 'a'
        'е', 'ё' -> 'e'
        'о' -> 'o'
        'р' -> 'p'
        'с' -> 'c'
        'у', 'ү' -> 'y'
        'х' -> 'x'
        'ѕ' -> 's'
        'і' -> 'i'
        'ј' -> 'j'
        'һ' -> 'h'
        'ԁ' -> 'd'
        'ԛ' -> 'q'
        'ԝ' -> 'w'
        'ӏ' -> 'l'
        'к' -> 'k'
        // Greek.
        'Α' -> 'A'
        'Β' -> 'B'
        'Ε' -> 'E'
        'Ζ' -> 'Z'
        'Η' -> 'H'
        'Ι' -> 'I'
        'Κ' -> 'K'
        'Μ' -> 'M'
        'Ν' -> 'N'
        'Ο' -> 'O'
        'Ρ' -> 'P'
        'Τ' -> 'T'
        'Υ' -> 'Y'
        'Χ' -> 'X'
        'α' -> 'a'
        'ε' -> 'e'
        'ι' -> 'i'
        'κ' -> 'k'
        'ο' -> 'o'
        'ρ' -> 'p'
        'υ' -> 'u'
        'χ' -> 'x'
        'γ' -> 'y'
        // Cherokee (the capital block U+13A0..U+13F5).
        'Ꭰ' -> 'D'
        'Ꭱ' -> 'R'
        'Ꭲ' -> 'T'
        'Ꭵ' -> 'i'
        'Ꭹ' -> 'Y'
        'Ꭺ' -> 'A'
        'Ꭻ' -> 'J'
        'Ꭼ' -> 'E'
        'Ꮃ' -> 'W'
        'Ꮇ' -> 'M'
        'Ꮋ' -> 'H'
        'Ꮍ' -> 'Y'
        'Ꮐ' -> 'G'
        'Ꮒ' -> 'h'
        'Ꮓ' -> 'Z'
        'Ꮟ' -> 'b'
        'Ꮥ', 'Ꮪ' -> 'S'
        'Ꮩ' -> 'V'
        'Ꮮ' -> 'L'
        'Ꮯ' -> 'C'
        'Ꮲ' -> 'P'
        'Ꮶ' -> 'K'
        'Ᏼ' -> 'B'
        // Armenian.
        'Օ' -> 'O'
        'օ' -> 'o'
        'ս' -> 'u'
        'ո' -> 'n'
        'հ' -> 'h'
        'ց' -> 'g'
        'զ' -> 'q'
        else -> c
    }

    /** Lookalikes folded to Latin, then lowercased: the matching form for word rules and templates. */
    fun fold(text: String): String =
        text.map(::foldChar).joinToString(separator = "").lowercase(Locale.ROOT)

    /** Scripts whose letters impersonate Latin ones. */
    private fun confusableScript(script: Character.UnicodeScript): Boolean = when (script) {
        Character.UnicodeScript.CYRILLIC,
        Character.UnicodeScript.GREEK,
        Character.UnicodeScript.CHEROKEE,
        Character.UnicodeScript.ARMENIAN,
        Character.UnicodeScript.COPTIC,
        -> true
        else -> false
    }

    /**
     * Count of words that mix scripts *inside a single word* — Latin with a
     * lookalike script, or Cyrillic with Greek. A script switch between words
     * ("hello мир") and foreign-script text paired with Latin ("Nostr
     * クライアント") never count.
     */
    fun mixedScriptWords(content: String): Int =
        WordSplitRegex.split(content)
            .filter { it.isNotEmpty() }
            .count { word ->
                var latin = false
                var cyr = false
                var greek = false
                var otherConf = false
                for (c in word) {
                    if (!c.isLetter()) continue
                    when (Character.UnicodeScript.of(c.code)) {
                        Character.UnicodeScript.LATIN -> latin = true
                        Character.UnicodeScript.CYRILLIC -> cyr = true
                        Character.UnicodeScript.GREEK -> greek = true
                        else -> if (confusableScript(Character.UnicodeScript.of(c.code))) otherConf = true
                    }
                }
                (latin && (cyr || greek || otherConf)) || (cyr && greek)
            }

    /** Runs of non-alphanumeric characters — the word boundaries. */
    private val WordSplitRegex = Regex("[^\\p{L}\\p{N}]+")

    /** Mixed-script words needed before a note reads as lookalike spam. */
    const val MIXED_WORDS_TO_FLAG: Int = 2

    /** The lookalike signal for one note's content. */
    fun isLookalike(content: String): Boolean = mixedScriptWords(content) >= MIXED_WORDS_TO_FLAG
}

/**
 * The multi-account copy-paste ledger: the same normalized message from
 * [AUTHORS_TO_FLAG] distinct non-exempt accounts flags that message for
 * everyone (Satori's `filter.rs` template key + ledger).
 *
 * In-memory and bounded like every other shared resource here: at most
 * [MAX_TEMPLATES] keys (oldest inserted evicted), [AUTHORS_KEPT] distinct
 * authors remembered per key. [version] bumps when a key flips to flagged
 * (or a flagged key is evicted) so decision caches downstream can
 * re-judge without polling the ledger.
 */
object TemplateLedger {

    /** Letters a normalized message needs before it can be a template. */
    const val MIN_LETTERS: Int = 40

    /** Distinct outside accounts posting one template before it is flagged. */
    const val AUTHORS_TO_FLAG: Int = 3

    /** Template keys tracked (oldest-inserted evicted). */
    const val MAX_TEMPLATES: Int = 4000

    /** Authors remembered per template. */
    const val AUTHORS_KEPT: Int = 8

    private val lock = Any()
    private val authorsByTemplate = LinkedHashMap<String, LinkedHashSet<String>>()
    private val insertionOrder = ArrayDeque<String>()
    private val _version = MutableStateFlow(0)

    /** Bumped on every flag-state change; feeds cache invalidation. */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** Shared content-filter revision, including advanced metadata/parent changes. */
    @Synchronized fun invalidateFilters() { _version.update { it + 1 } }

    /**
     * The template key: folded text, URLs reduced to their host, everything
     * but a-z letters dropped. `null` for messages under [MIN_LETTERS]
     * letters (short greetings collide innocently).
     */
    fun templateKey(content: String): String? {
        val folded = LookalikeFilter.fold(content)
        val parts = mutableListOf<String>()
        var letters = 0
        for (token in folded.split(WhitespaceRegex)) {
            if (token.isEmpty()) continue
            val bare = token.removePrefix("https://").let {
                if (it !== token) it else token.removePrefix("http://")
            }
            if (bare !== token) {
                // A URL token: keep only its host so ref codes can't dodge the key.
                val host = bare.split('/', '?', '#').first()
                if (host.isNotEmpty()) parts.add("<$host>")
                continue
            }
            val word = token.filter { it in 'a'..'z' }
            if (word.isNotEmpty()) {
                letters += word.length
                parts.add(word)
            }
        }
        if (letters < MIN_LETTERS) return null
        return parts.joinToString(" ")
    }

    /** Feed one (normalized message, distinct author) pair into the ledger. */
    fun observe(key: String, author: String) {
        synchronized(lock) {
            var flaggedTransition = false
            var evictedFlagged = false
            if (!authorsByTemplate.containsKey(key)) {
                while (authorsByTemplate.size >= MAX_TEMPLATES) {
                    val oldest = insertionOrder.removeFirstOrNull() ?: break
                    val gone = authorsByTemplate.remove(oldest)
                    if (gone != null && gone.size >= AUTHORS_TO_FLAG) evictedFlagged = true
                }
                insertionOrder.addLast(key)
                authorsByTemplate[key] = linkedSetOf()
            }
            val set = authorsByTemplate.getValue(key)
            val wasFlagged = set.size >= AUTHORS_TO_FLAG
            if (author !in set && set.size < AUTHORS_KEPT) set.add(author)
            val nowFlagged = set.size >= AUTHORS_TO_FLAG
            flaggedTransition = nowFlagged && !wasFlagged
            if (flaggedTransition || evictedFlagged) _version.update { it + 1 }
        }
    }

    /** Is this message currently flagged (posted by enough distinct accounts)? */
    fun isFlagged(key: String?): Boolean {
        if (key == null) return false
        synchronized(lock) {
            return (authorsByTemplate[key]?.size ?: 0) >= AUTHORS_TO_FLAG
        }
    }

    /** Convenience: flag state for an event's raw content. */
    fun isFlaggedContent(content: String): Boolean = isFlagged(templateKey(content))

    /** Test/sign-out hook: forget every observed template. */
    fun clear() {
        synchronized(lock) {
            authorsByTemplate.clear()
            insertionOrder.clear()
            _version.update { it + 1 }
        }
    }

    private val WhitespaceRegex = Regex("\\s+")
}
