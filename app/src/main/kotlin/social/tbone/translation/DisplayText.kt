package social.tbone.translation

import social.tbone.util.httpUrlTokens

/** A prose run which may be translated, or an exact token which must not change. */
internal data class DisplaySegment(
    val text: String,
    val translatable: Boolean,
)

private data class ProtectedRange(val start: Int, val endExclusive: Int)

private val NOSTR_TOKEN = Regex(
    """nostr:(?:note1|nevent1|naddr1|npub1|nprofile1)[a-z0-9]+""",
    RegexOption.IGNORE_CASE,
)
private val HASHTAG_TOKEN = Regex("""(?<![\p{L}\p{N}_])#[\p{L}\p{N}_]+""")

/**
 * Splits display prose without feeding URLs, Nostr identifiers, or hashtags to
 * the translation model. Media URLs have already been removed by the existing
 * note parser and are rendered from the original MediaItem objects separately.
 */
internal class DisplayTextPlan private constructor(
    private val segments: List<DisplaySegment>,
) {
    val translatableTexts: List<String> = segments.filter { it.translatable }.map { it.text }

    val isWithinLimits: Boolean
        get() = segments.sumOf { it.text.length } <= MAX_INPUT_CHARACTERS && translatableTexts.size <= MAX_SEGMENTS

    fun rebuild(translatedTexts: List<String>): String {
        require(translatedTexts.size == translatableTexts.size) { "Translation result count does not match input" }
        var translationIndex = 0
        return buildString {
            segments.forEach { segment ->
                if (!segment.translatable) {
                    append(segment.text)
                } else {
                    val translated = translatedTexts[translationIndex++]
                    // A failed/empty model response must never erase note prose.
                    append(if (translated.isBlank() && segment.text.isNotBlank()) segment.text else translated)
                }
            }
        }
    }

    companion object {
        const val MAX_INPUT_CHARACTERS = 12_000
        const val MAX_SEGMENTS = 64

        fun create(text: String): DisplayTextPlan {
            if (text.isEmpty()) return DisplayTextPlan(emptyList())
            val ranges = protectedRanges(text)
            if (ranges.isEmpty()) {
                return DisplayTextPlan(
                    if (text.isBlank()) listOf(DisplaySegment(text, false))
                    else listOf(DisplaySegment(text, true)),
                )
            }

            val segments = mutableListOf<DisplaySegment>()
            var cursor = 0
            fun addPlain(from: Int, until: Int) {
                if (until <= from) return
                val value = text.substring(from, until)
                segments.add(DisplaySegment(value, value.isNotBlank()))
            }

            ranges.forEach { range ->
                // A URL can contain a #fragment; the URL range wins over the
                // smaller hashtag range. Never translate either one.
                if (range.start < cursor) return@forEach
                addPlain(cursor, range.start)
                segments.add(DisplaySegment(text.substring(range.start, range.endExclusive), false))
                cursor = range.endExclusive
            }
            addPlain(cursor, text.length)
            return DisplayTextPlan(segments)
        }

        private fun protectedRanges(text: String): List<ProtectedRange> {
            val ranges = mutableListOf<ProtectedRange>()
            httpUrlTokens(text).forEach { token ->
                ranges.add(ProtectedRange(token.start, token.endExclusive))
            }
            NOSTR_TOKEN.findAll(text).forEach { match ->
                ranges.add(ProtectedRange(match.range.first, match.range.last + 1))
            }
            HASHTAG_TOKEN.findAll(text).forEach { match ->
                ranges.add(ProtectedRange(match.range.first, match.range.last + 1))
            }
            return ranges
                .filter { it.start >= 0 && it.endExclusive > it.start && it.endExclusive <= text.length }
                .sortedWith(compareBy<ProtectedRange> { it.start }.thenByDescending { it.endExclusive })
        }
    }
}

/**
 * Translates only prose runs. The callback receives a batch and returns one
 * result per run, making the preservation guarantee independently testable.
 */
internal fun translatePreservingTokens(
    text: String,
    translate: (List<String>) -> List<String>,
): String {
    val plan = DisplayTextPlan.create(text)
    if (plan.translatableTexts.isEmpty()) return text
    require(plan.isWithinLimits) { "Note is too large or has too many protected tokens to translate safely" }
    return plan.rebuild(translate(plan.translatableTexts))
}
