package social.tbone.ui.compose

/**
 * Turns the remembered "@Name" mention labels back into `nostr:npub1…` URIs so
 * the published note renders a clickable @Name and other clients can resolve
 * the mention.
 *
 * ### Why this is not just `content.replace("@Name", "nostr:npub1…")`
 * A handle is followed by whatever the user typed next, and in normal writing
 * that is punctuation: `@T-Bone's client`, `@T-Bone, @alice.`, `(@T-Bone)`,
 * `@T-Bone!`. A plain substring replace already matched inside those, which is
 * why the earlier code appeared to work for some punctuation — but it also
 * matched *inside longer handles* (`@T-Bone` inside `@T-Bonez`) and it could
 * never match a handle written with anything unusual. The rules below make the
 * boundary explicit instead of accidental:
 *
 *  - the match must START at `@` and be preceded by start-of-text, whitespace,
 *    or one of the opening marks `( [ { < " ' \`` — so `email@T-Bone` and a
 *    `https://x/@T-Bone` path never resolve,
 *  - the match must END at end-of-text, whitespace, or ANY punctuation /
 *    symbol / emoji — the handle itself may still contain `.`, `-`, `_`
 *    because those are legal in handles, so a trailing run of them is trimmed
 *    back and left in the text: `@alice.` resolves `alice` and keeps the `.`,
 *  - longest label first, so a label that prefixes another cannot win,
 *  - every occurrence is resolved, not just the first.
 *
 * The replacement is length-changing, so callers must not rely on offsets
 * after calling it.
 */
internal fun resolveMentions(content: String, mentions: Map<String, String>): String {
    if (mentions.isEmpty() || content.isEmpty()) return content

    var out = content
    mentions.entries
        .filter { it.key.isNotBlank() }
        .sortedByDescending { it.key.length }
        .forEach { (name, hex) ->
            val npub = runCatching { social.tbone.nostr.Nip19.hexToNpub(hex) }.getOrNull()
                ?: return@forEach
            out = resolveOneMention(out, name, "nostr:$npub")
        }
    return out
}

/**
 * Replaces every standalone `@[label]` in [text] with [replacement].
 *
 * Kept separate from [resolveMentions] so the boundary rules can be unit tested
 * without building an npub.
 */
internal fun resolveOneMention(text: String, label: String, replacement: String): String {
    if (label.isEmpty()) return text
    val needle = "@$label"
    val sb = StringBuilder(text.length + 16)
    var cursor = 0
    while (true) {
        val start = text.indexOf(needle, cursor)
        if (start < 0) break
        val end = start + needle.length
        val beforeOk = start == 0 || isMentionOpeningBoundary(text[start - 1])
        val afterOk = isMentionEndBoundary(text, end)
        if (beforeOk && afterOk) {
            sb.append(text, cursor, start).append(replacement)
            cursor = end
        } else {
            // Not a real boundary — keep the character and keep scanning so a
            // later legitimate occurrence in the same text still resolves.
            sb.append(text, cursor, start + 1)
            cursor = start + 1
        }
    }
    if (cursor == 0) return text
    sb.append(text, cursor, text.length)
    return sb.toString()
}

/** Start-of-text, whitespace, or an opening bracket/quote may precede a handle. */
private fun isMentionOpeningBoundary(c: Char): Boolean =
    c.isWhitespace() || c in "([{<\"'`\u201C\u2018\u00AB\u2039\u3008\u300A\u300C\uFF08"

/**
 * End-of-text, whitespace, or any punctuation/symbol/emoji may follow a handle.
 * Deliberately "anything that is not a letter or digit": enumerating
 * punctuation instead would miss whatever the user actually types.
 *
 * `.` `-` `_` are the awkward case because they are legal *inside* a handle, so
 * `@T-Bone.` is genuinely ambiguous. It is settled by looking at what follows
 * them: a run of them that ends the word (`@T-Bone. `, `@T-Bone-`) is sentence
 * punctuation, while one that continues into a letter or digit (`@T-Bone.xyz`)
 * means the user is still typing a longer handle — so that is not our mention.
 */
private fun isMentionEndBoundary(text: String, end: Int): Boolean {
    if (end >= text.length) return true
    val c = text[end]
    if (c == '.' || c == '-' || c == '_') {
        var j = end
        while (j < text.length && (text[j] == '.' || text[j] == '-' || text[j] == '_')) j++
        return j >= text.length || !text[j].isLetterOrDigit()
    }
    return !c.isLetterOrDigit()
}

/**
 * The trailing characters of a handle that may also be sentence punctuation.
 * Used by the composer to trim `@alice.` → handle `alice`; a name that really
 * ends in `.` or `-` is unusual enough to lose to readability here.
 */
internal fun trimHandleTail(label: String): String = label.trimEnd('.', '-', '_')

/** An exact edited text span bound to a pubkey, never to a display name. */
data class MentionSpan(
    val start: Int,
    val end: Int,
    val pubkey: String,
    val label: String,
)

data class MentionInsertion(
    val text: String,
    val caret: Int,
    val span: MentionSpan,
)

/** Replace an exact @query range while preserving an existing following space. */
internal fun insertMentionLabel(
    text: String,
    start: Int,
    end: Int,
    label: String,
    pubkey: String,
): MentionInsertion {
    require(start >= 0 && end >= start && end <= text.length && label.isNotBlank())
    val insertion = "@$label"
    val suffix = text.substring(end)
    val hasExistingWhitespace = suffix.firstOrNull()?.isWhitespace() == true
    val separator = if (hasExistingWhitespace) "" else " "
    val newText = text.substring(0, start) + insertion + separator + suffix
    // Keep the original editor behavior: after a newly added separator, or
    // immediately after the label when the user already has whitespace there.
    val caret = (start + insertion.length + separator.length).coerceIn(0, newText.length)
    return MentionInsertion(
        text = newText,
        caret = caret,
        span = MentionSpan(start, start + insertion.length, pubkey, label),
    )
}

data class ResolvedMentionText(
    val content: String,
    /** Canonical npubs for spans which were actually replaced. */
    val npubs: List<String>,
)

/**
 * Resolve exact composer spans from right to left so earlier offsets stay
 * valid.  Duplicate display names are independent because identity is pubkey.
 */
internal fun resolveMentionSpans(content: String, spans: List<MentionSpan>): ResolvedMentionText {
    if (content.isEmpty() || spans.isEmpty()) return ResolvedMentionText(content, emptyList())
    val valid = spans.asSequence()
        .filter { it.start >= 0 && it.end > it.start && it.end <= content.length }
        .filter { content.substring(it.start, it.end) == "@${it.label}" }
        .filter { span ->
            val beforeOk = span.start == 0 || isMentionOpeningBoundary(content[span.start - 1])
            beforeOk && isMentionEndBoundary(content, span.end)
        }
        .sortedBy { it.start }
        .fold(mutableListOf<MentionSpan>()) { accepted, span ->
            if (accepted.none { span.start < it.end && it.start < span.end }) accepted += span
            accepted
        }
        .mapNotNull { span ->
            val npub = runCatching { social.tbone.nostr.Nip19.hexToNpub(span.pubkey) }.getOrNull()
                ?: return@mapNotNull null
            span to npub
        }
        .toList()
    if (valid.isEmpty()) return ResolvedMentionText(content, emptyList())

    var resolved = content
    valid.asReversed().forEach { (span, npub) ->
        resolved = resolved.replaceRange(span.start, span.end, "nostr:$npub")
    }
    return ResolvedMentionText(resolved, valid.map { it.second }.distinct())
}

/**
 * Shift spans for an edit outside them and discard a span if the user edited
 * inside its label.  This prevents a stale pubkey from being attached to new
 * prose after autocomplete or normal typing.
 */
internal fun adjustMentionSpans(
    oldText: String,
    newText: String,
    spans: List<MentionSpan>,
): List<MentionSpan> {
    if (oldText == newText) return spans
    val prefix = oldText.commonPrefixWith(newText).length
    var suffix = 0
    val maxSuffix = minOf(oldText.length, newText.length) - prefix
    while (suffix < maxSuffix &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) suffix++
    val oldEnd = oldText.length - suffix
    val newEnd = newText.length - suffix
    val delta = newEnd - oldEnd
    return spans.mapNotNull { span ->
        when {
            // Edit is wholly before the mention: shift both offsets.
            oldEnd <= span.start && prefix <= span.start ->
                span.copy(start = span.start + delta, end = span.end + delta)
            // Edit is wholly after the mention: offsets are unchanged.
            prefix >= span.end -> span
            // Any overlap with the label invalidates the identity binding.
            else -> null
        }
    }.filter { span ->
        span.start >= 0 && span.end <= newText.length &&
            newText.substring(span.start, span.end) == "@${span.label}" &&
            (span.start == 0 || isMentionOpeningBoundary(newText[span.start - 1])) &&
            isMentionEndBoundary(newText, span.end)
    }
}
