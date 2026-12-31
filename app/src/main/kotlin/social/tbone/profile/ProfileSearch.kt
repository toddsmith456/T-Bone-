package social.tbone.profile

import social.tbone.nostr.ProfileContent
import java.text.Normalizer
import java.util.Locale

/** A verified kind-0 candidate used by both full search and @mention search. */
data class ProfileSearchCandidate(
    val pubkey: String,
    /** Effective display metadata, including any active private override. */
    val profile: ProfileContent,
    val createdAt: Long = 0L,
    val verified: Boolean = true,
    /** Unmodified kind-0 metadata, retained so a local alias never hides a raw match. */
    val rawProfile: ProfileContent? = null,
)

/**
 * Unicode-tolerant local and relay query helpers for kind-0 profile search.
 *
 * The original profile is never rewritten here.  [normalize] is only an index /
 * comparison representation; display code continues to use the original text.
 */
object ProfileSearch {
    private const val MAX_RELAY_QUERY_CODE_POINTS = 64
    private const val MAX_RELAY_VARIANTS = 3
    private val HEX_64 = Regex("[0-9a-fA-F]{64}")

    /**
     * NFKD compatibility folding, case folding, and combining-mark removal.
     * Work by code point so supplementary-plane mathematical letters and
     * emoji are not split into surrogate halves.
     */
    fun normalize(value: String): String {
        if (value.isEmpty()) return value
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFKD)
        val folded = StringBuilder(decomposed.length)
        var offset = 0
        while (offset < decomposed.length) {
            val codePoint = decomposed.codePointAt(offset)
            val type = Character.getType(codePoint)
            if (type != Character.NON_SPACING_MARK.toInt() &&
                type != Character.COMBINING_SPACING_MARK.toInt() &&
                type != Character.ENCLOSING_MARK.toInt()
            ) {
                folded.appendCodePoint(codePoint)
            }
            offset += Character.charCount(codePoint)
        }
        return folded.toString().lowercase(Locale.ROOT).trim()
    }

    /** Search names, display names, all NIP-05 addresses, and profile text. */
    fun matches(query: String, profile: ProfileContent): Boolean {
        val needle = normalize(query)
        if (needle.isBlank()) return false
        return searchableFields(profile).any { field ->
            val candidate = normalize(field)
            candidate.contains(needle) || aliases(field).any { alias -> alias.contains(needle) }
        }
    }

    /**
     * Strict mention matching deliberately excludes biographies and free-form
     * website text. Semantic/related relay results must never become mentions.
     */
    fun matchesNameOrAddress(query: String, profile: ProfileContent): Boolean {
        val needle = normalize(query)
        if (needle.isBlank()) return false
        return identityFields(profile).any { field ->
            val candidate = normalize(field)
            candidate.contains(needle) || aliases(field).any { alias -> alias.contains(needle) }
        }
    }

    /** Match either the effective display profile or its untouched raw kind-0. */
    fun matchesCandidate(
        query: String,
        candidate: ProfileSearchCandidate,
        strict: Boolean = false,
    ): Boolean {
        val profiles = listOfNotNull(candidate.profile, candidate.rawProfile)
        return profiles.any { profile ->
            if (strict) matchesNameOrAddress(query, profile) else matches(query, profile)
        }
    }

    /**
     * Brainstorm may return semantic/related people which do not literally match
     * the query.  Never promote those into strict mention results, and never
     * treat an ordinary NIP-50 relay's non-match as related discovery.
     */
    fun isRelatedResult(
        query: String,
        candidate: ProfileSearchCandidate,
        strict: Boolean = false,
        includeRelated: Boolean = true,
        brainstormResult: Boolean = false,
    ): Boolean = includeRelated && !strict && brainstormResult &&
        !matchesCandidate(query, candidate, strict)

    /** Fields which can produce a literal full-search match. */
    fun searchableFields(profile: ProfileContent): List<String> = buildList {
        profile.displayName?.let(::add)
        profile.name?.let(::add)
        profile.nip05?.let(::add)
        addAll(profile.nip05s)
        profile.about?.let(::add)
        profile.website?.let(::add)
    }.filter { it.isNotBlank() }

    /** Fields which are safe to use for strict @mention suggestions. */
    fun identityFields(profile: ProfileContent): List<String> = buildList {
        profile.displayName?.let(::add)
        profile.name?.let(::add)
        profile.nip05?.let(::add)
        addAll(profile.nip05s)
    }.filter { it.isNotBlank() }

    /**
     * Separate word and emoji/symbol aliases.  Keeping these distinct from the
     * folded display string lets a query for `alice` find `🔥Alice`, while a
     * query containing `🔥` remains searchable instead of being discarded.
     */
    fun aliases(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        val folded = normalize(value)
        val result = linkedSetOf<String>()
        if (folded.isNotBlank()) result += folded
        val words = mutableListOf<String>()
        val symbols = mutableListOf<String>()
        var word = StringBuilder()
        var symbol = StringBuilder()
        fun flushWord() {
            if (word.isNotEmpty()) {
                words += normalize(word.toString())
                word = StringBuilder()
            }
        }
        fun flushSymbol() {
            if (symbol.isNotEmpty()) {
                symbols += symbol.toString()
                symbol = StringBuilder()
            }
        }
        var offset = 0
        while (offset < folded.length) {
            val cp = folded.codePointAt(offset)
            val type = Character.getType(cp)
            val isMark = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            val isWord = Character.isLetterOrDigit(cp) || isMark || cp == '_'.code || cp == '-'.code || cp == '\''.code
            val isSymbol = isEmojiOrSymbol(cp)
            when {
                isWord -> {
                    flushSymbol()
                    word.appendCodePoint(cp)
                }
                isSymbol -> {
                    flushWord()
                    symbol.appendCodePoint(cp)
                }
                else -> {
                    flushWord()
                    flushSymbol()
                }
            }
            offset += Character.charCount(cp)
        }
        flushWord()
        flushSymbol()
        result += words.filter { it.isNotBlank() }
        // Individual symbols make a query for one emoji useful; the joined
        // alias preserves multi-emoji names such as 🔥✨Alice.
        result += symbols
        result += symbols.filter { it.length > 1 }
        return result.filter { it.isNotBlank() }.distinct()
    }

    private fun isEmojiOrSymbol(cp: Int): Boolean {
        if (cp >= 0x1F000 || cp in 0x2600..0x27BF || cp in 0x2190..0x21FF) return true
        return when (Character.getType(cp)) {
            Character.OTHER_SYMBOL.toInt(),
            Character.MATH_SYMBOL.toInt(),
            Character.CURRENCY_SYMBOL.toInt(),
            Character.MODIFIER_SYMBOL.toInt(),
            -> true
            else -> false
        }
    }

    /** Remove relay instructions before any user text reaches a search relay. */
    fun stripRelayControlWords(query: String): String {
        val control = Regex(
            """(?i)(?:^|\s)(?:observer|include|sort|filter|limit|since|until|kinds|authors|search|spam|exclude)\s*:\s*\S+""",
        )
        val withoutControls = control.replace(query, " ")
        // A leading minus is also a relay exclusion operator, not part of a
        // person's name.  Do not treat ordinary hyphenated names as exclusions.
        val cleaned = withoutControls
            .split(Regex("\\s+"))
            .filter { token -> token.isNotBlank() && !token.startsWith("-") }
            .joinToString(" ")
            .replace(Regex("[\\p{Cc}\\p{Cf}]"), " ")
            .trim()
        return cleaned.take(codePointSafeLength(cleaned, MAX_RELAY_QUERY_CODE_POINTS))
    }

    /**
     * Per-relay NIP-50 variants: a plain folded term plus at most two bounded
     * alternatives.  In particular, do not generate dozens of font variants.
     */
    fun relayQueryVariants(query: String): List<String> {
        val cleaned = stripRelayControlWords(query)
        if (cleaned.isBlank()) return emptyList()
        val normalized = normalize(cleaned)
        if (normalized.isBlank()) return emptyList()
        val variants = linkedSetOf<String>()
        variants += normalized
        val raw = cleaned.take(codePointSafeLength(cleaned, MAX_RELAY_QUERY_CODE_POINTS))
        if (raw.isNotBlank() && raw != normalized) variants += raw
        val withoutSymbols = normalize(stripEmojiAndSymbols(cleaned))
        if (withoutSymbols.isNotBlank() && withoutSymbols != normalized && withoutSymbols != raw) {
            variants += withoutSymbols
        }
        return variants.toList().take(MAX_RELAY_VARIANTS)
    }

    /**
     * Build a Brainstorm-only search lens.  Observer and spam controls are not
     * NIP-50 terms and must never be sent to an ordinary profile relay.
     */
    fun brainstormFilterTerm(
        variant: String,
        observer: String?,
        includeSpam: Boolean = false,
    ): String? {
        val cleanVariant = stripRelayControlWords(variant).trim()
        if (cleanVariant.isBlank()) return null
        val cleanObserver = observer?.takeIf { HEX_64.matches(it) }
        val lens = when {
            includeSpam -> "include:spam" // explicit fallback only
            cleanObserver != null -> "observer:$cleanObserver"
            else -> return null
        }
        return "$lens $cleanVariant"
    }

    /** Strip emoji/symbol code points for relays which tokenize them away. */
    fun stripEmojiAndSymbols(value: String): String {
        val out = StringBuilder(value.length)
        var offset = 0
        while (offset < value.length) {
            val cp = value.codePointAt(offset)
            val type = Character.getType(cp)
            val isMark = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            if (Character.isLetterOrDigit(cp) || isMark || cp == '_'.code || cp == '-'.code ||
                cp == '.'.code || cp == '@'.code || Character.isWhitespace(cp)
            ) {
                out.appendCodePoint(cp)
            }
            offset += Character.charCount(cp)
        }
        return out.toString()
    }

    private fun codePointSafeLength(value: String, maximum: Int): Int {
        if (value.codePointCount(0, value.length) <= maximum) return value.length
        return value.offsetByCodePoints(0, maximum)
    }

    /** Rank all candidates first, then apply the caller's result limit. */
    fun rank(
        query: String,
        candidates: List<ProfileSearchCandidate>,
        followed: Set<String> = emptySet(),
        muted: Set<String> = emptySet(),
        limit: Int = 50,
    ): List<ProfileSearchCandidate> {
        if (limit <= 0) return emptyList()
        val needle = normalize(query)
        if (needle.isBlank()) return emptyList()

        // A pubkey is the identity boundary.  If two verified kind-0 events
        // arrive together, the newest one wins before ranking or limiting.
        val newest = LinkedHashMap<String, ProfileSearchCandidate>()
        candidates.filter { it.verified && it.pubkey.isNotBlank() }.forEach { candidate ->
            val previous = newest[candidate.pubkey]
            if (previous == null || candidate.createdAt > previous.createdAt) {
                newest[candidate.pubkey] = candidate
            }
        }

        return newest.values.map { candidate ->
            val tier = listOfNotNull(candidate.profile, candidate.rawProfile)
                .mapNotNull { matchTier(needle, it) }
                .minOrNull()
            RankedCandidate(candidate, tier)
        }.filter { it.tier != null }
            .sortedWith(
                compareBy<RankedCandidate> { it.tier }
                    .thenByDescending { it.candidate.pubkey in followed }
                    .thenBy { it.candidate.pubkey in muted }
                    .thenByDescending { it.candidate.createdAt }
                    .thenBy { normalize(it.candidate.profile.bestName.orEmpty()) }
                    .thenBy { it.candidate.pubkey },
            )
            .take(limit)
            .map { it.candidate }
    }

    private data class RankedCandidate(
        val candidate: ProfileSearchCandidate,
        val tier: Int?,
    )

    /** Lower tiers are better: exact, prefix, word, substring, address, other. */
    fun matchTier(normalizedQuery: String, profile: ProfileContent): Int? {
        val needle = normalize(normalizedQuery)
        if (needle.isBlank()) return null
        val names = (listOfNotNull(profile.displayName, profile.name) + profile.nip05Addresses)
            .map(::normalize)
            .filter { it.isNotBlank() }
        val addresses = profile.nip05Addresses.map(::normalize).filter { it.isNotBlank() }
        val other = (listOfNotNull(profile.about, profile.website) + profile.nip05Addresses)
            .map(::normalize)
            .filter { it.isNotBlank() }
        val words = names.flatMap { aliases(it) }.filter { it.isNotBlank() }

        return when {
            names.any { it == needle } || addresses.any { it == needle } -> 0
            names.any { it.startsWith(needle) } -> 1
            words.any { it.startsWith(needle) } -> 2
            names.any { it.contains(needle) } -> 3
            addresses.any { it.contains(needle) } ||
                profile.website?.let { normalize(it).contains(needle) } == true -> 4
            other.any { aliases(it).any { alias -> alias.contains(needle) } } ||
                profile.about?.let { normalize(it).contains(needle) } == true -> 5
            else -> null
        }
    }
}
