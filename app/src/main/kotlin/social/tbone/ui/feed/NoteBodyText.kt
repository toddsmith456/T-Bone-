package social.tbone.ui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnitType
import social.tbone.nostr.Event
import social.tbone.nostr.Nip19
import social.tbone.nostr.ProfileContent
import social.tbone.settings.ContentFilter
import social.tbone.settings.LocalContentFilter
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType

private val NPUB_REGEX = Regex("""nostr:(npub1|nprofile1)[a-z0-9]+""")
private val NOTE_REGEX = Regex("""nostr:(note1|nevent1|naddr1)[a-z0-9]+""")
private val NADDR_REGEX = Regex("""nostr:naddr1[a-z0-9]+""")
// A #tag: must not be preceded by a word character so URLs (…/#frag) and
// "c#" don't match, but "#tag" at the start of text or after whitespace does.
private val HASHTAG_REGEX = Regex("""(?<![\p{L}\p{N}_])#[\p{L}\p{N}_]+""")

/**
 * Extracts pubkey hexes referenced inline via `nostr:npub1…`, `nostr:nprofile1…`,
 * or `nostr:naddr1…` so per-card narrow profile observation includes inline
 * mentions even when the note omits a matching `p` tag.
 */
internal fun extractInlineMentionPubkeys(text: String): List<String> {
    if (!text.contains("nostr:")) return emptyList()
    val hasProfile = text.contains("nostr:npub1") || text.contains("nostr:nprofile1")
    val hasAddr = text.contains("nostr:naddr1")
    if (!hasProfile && !hasAddr) return emptyList()
    return buildList {
        if (hasProfile) {
            NPUB_REGEX.findAll(text).forEach { match ->
                val entity = match.value.removePrefix("nostr:")
                val hex = if (entity.startsWith("npub1")) {
                    Nip19.npubToHex(entity)
                } else {
                    Nip19.nprofileToHex(entity)
                }
                if (hex != null) add(hex)
            }
        }
        if (hasAddr) {
            NADDR_REGEX.findAll(text).forEach { match ->
                Nip19.naddrToAddress(match.value)?.pubkey?.let(::add)
            }
        }
    }
}

private sealed interface BodySeg {
    data class Plain(val text: String) : BodySeg
    data class Url(val url: String, val raw: String) : BodySeg
    data class Profile(val hex: String, val label: String, val raw: String) : BodySeg
    data class NoteRef(val eventId: String, val label: String) : BodySeg
    data class AddressRef(val address: Nip19.Address, val raw: String) : BodySeg
    data class InlineMedia(val item: MediaItem) : BodySeg
    data class Hashtag(val tag: String) : BodySeg
}

private data class SegRange(val start: Int, val end: Int, val kind: Int, val value: String)

/**
 * Character ranges of greentext lines in [text]: a line whose first
 * non-blank character is `>` is greentext and is coloured whole, in the
 * classic imageboard style. Ranges exclude the trailing newline.
 */
internal fun greentextLineRanges(text: String): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var lineStart = 0
    val length = text.length
    while (lineStart < length) {
        var lineEnd = text.indexOf('\n', lineStart)
        if (lineEnd < 0) lineEnd = length
        var first = lineStart
        while (first < lineEnd && (text[first] == ' ' || text[first] == '\t')) first++
        if (first < lineEnd && text[first] == '>') {
            ranges.add(lineStart until lineEnd)
        }
        if (lineEnd == length) break
        lineStart = lineEnd + 1
    }
    return ranges
}

/** A clickable region inside the annotated note text. */
private data class SegAction(val start: Int, val end: Int, val copyText: String? = null, val accessibilityLabel: String? = null, val action: (() -> Unit)?)

/** The styled note text plus the click regions that go with it. */
private data class SegmentedBody(
    val text: androidx.compose.ui.text.AnnotatedString,
    val actions: List<SegAction>,
    val segments: List<BodySeg>,
)

/**
 * A body is rendered as a sequence of blocks rather than one flat text run:
 * runs of ordinary text keep flowing together (no gaps around links), while a
 * note reference gets a block of its own so it can be drawn as an actual note
 * card instead of a bare `nostr:nevent1…` link.
 */
private const val MAX_INLINE_QUOTE_DEPTH = 2

private sealed interface BodyBlock {
    data class Text(val segs: List<BodySeg>) : BodyBlock
    data class NoteLink(val eventId: String, val raw: String) : BodyBlock
    data class AddressLink(val address: Nip19.Address, val raw: String) : BodyBlock
    data class InlineMedia(val item: MediaItem) : BodyBlock
}

/**
 * Splits the segments into blocks. A note reference is hoisted out of the
 * text flow; everything else stays in a text run.
 */
private fun toBlocks(segs: List<BodySeg>): List<BodyBlock> {
    val blocks = mutableListOf<BodyBlock>()
    val run = mutableListOf<BodySeg>()
    fun flush() {
        if (run.isNotEmpty()) {
            blocks.add(BodyBlock.Text(run.toList()))
            run.clear()
        }
    }
    segs.forEach { seg ->
        if (seg is BodySeg.NoteRef) {
            flush()
            blocks.add(BodyBlock.NoteLink(seg.eventId, seg.label))
        } else if (seg is BodySeg.AddressRef) {
            flush()
            blocks.add(BodyBlock.AddressLink(seg.address, seg.raw))
        } else if (seg is BodySeg.InlineMedia) {
            flush()
            blocks.add(BodyBlock.InlineMedia(seg.item))
        } else {
            run.add(seg)
        }
    }
    flush()
    return blocks
}

/**
 * Renders a note's text as ONE flowing text block (no segmented rows, so no
 * gaps ever appear around links/npubs):
 *  - web links are tinted + underlined (tap → browser),
 *  - npubs/nprofiles show as @name (tap → profile),
 *  - note URIs (tap → thread),
 *  - hashtags are accent-colored (tap → that tag's feed),
 *  - bleep words are masked with same-length asterisks,
 *  - a "show more →" button appears exactly when the note is truncated
 *    (driven by the same text-layout measurement that cuts the note off).
 * Tapping plain body text opens the note (forwarded via [onOpenNote]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteBodyText(
    content: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    expandable: Boolean = false,
    onThreadClick: ((String) -> Unit)? = null,
    onProfileClick: ((String) -> Unit)? = null,
    onHashtagClick: ((String) -> Unit)? = null,
    onOpenNote: (() -> Unit)? = null,
    onLongPressText: (() -> Unit)? = null,
    profiles: Map<String, ProfileContent> = emptyMap(),
    /**
     * Notes already resolved by the caller (quote targets, reposts, NIP-27
     * references). When a `nostr:note1…/nevent1…` in the body points at one of
     * these it is rendered as an embedded note card, not as a link.
     */
    quotedEvents: Map<String, Event> = emptyMap(),
    /** Number of inline quote levels already rendered and their ancestry. */
    quoteNestingDepth: Int = 0,
    quoteAncestors: Set<String> = emptySet(),
    inlineMediaItems: List<MediaItem> = emptyList(),
    mediaAuthorPubkey: String? = null,
    mediaSourceEventId: String? = null,
    mediaPodcast: Boolean = false,
) {
    val context = LocalContext.current
    val filter = LocalContentFilter.current
    var expanded by remember(content) { mutableStateOf(false) }
    var expandedPictures by remember(content, inlineMediaItems) { mutableStateOf(false) }
    val inlinePictureCount = inlineMediaItems.count { it is MediaItem.Image }
    // Each text run owns its current overflow state; later layout changes can
    // therefore clear it again without erasing overflow from other runs.
    var contentHeightPx by remember(content, style, maxLines) { mutableIntStateOf(0) }
    val effectiveMax = if (expandable && !expanded) maxLines else Int.MAX_VALUE

    val bleeped = remember(content, filter.bleepWords) { ContentFilter.bleep(content, filter.bleepWords) }
    val segmented = remember(bleeped, profiles, onThreadClick, onProfileClick, onHashtagClick, context, inlineMediaItems) {
        val segments = segment(bleeped, profiles, inlineMediaItems)
        buildSegmentedAnnotated(
            segs = segments,
            profiles = profiles,
            onThreadClick = onThreadClick,
            onProfileClick = onProfileClick,
            onHashtagClick = onHashtagClick,
            onOpenUrl = { openUrl(context, it) },
        ).copy(segments = segments)
    }

    val blocks = remember(segmented) { toBlocks(segmented.segments) }
    val runOverflow = remember(blocks, style, maxLines) { mutableStateMapOf<Int, Boolean>() }
    val density = LocalDensity.current
    val lineHeight = when {
        style.lineHeight.type == TextUnitType.Sp -> style.lineHeight
        style.fontSize.type == TextUnitType.Sp -> style.fontSize * 1.4f
        else -> 22.sp
    }
    val collapsed = expandable && !expanded && maxLines != Int.MAX_VALUE
    val maxHeight = if (collapsed) with(density) { (lineHeight * maxLines.coerceAtLeast(1).toFloat()).toDp() } else null
    val maxHeightPx = maxHeight?.let { with(density) { it.toPx() } }

    Column(modifier = modifier.fillMaxWidth()) {
        Box((if (maxHeight != null) Modifier.heightIn(max = maxHeight).clipToBounds() else Modifier)
            .fillMaxWidth().testTag("note-body-content")) {
          // Measure the complete body, including inline quote cards, before
          // clipping it to the collapsed budget. A per-run maxLines alone lets
          // several runs each consume the entire budget.
          Column(Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true)
              .onSizeChanged { contentHeightPx = it.height }) {
        var inlinePicturesSeen = 0
        var inlineMoreButtonInserted = false
        blocks.forEachIndexed { index, block ->
            when (block) {
                is BodyBlock.Text -> {
                    val run = remember(block, profiles, onThreadClick, onProfileClick, onHashtagClick, context) {
                        buildSegmentedAnnotated(
                            segs = block.segs,
                            profiles = profiles,
                            onThreadClick = onThreadClick,
                            onProfileClick = onProfileClick,
                            onHashtagClick = onHashtagClick,
                            onOpenUrl = { openUrl(context, it) },
                        )
                    }
                    if (run.text.text.isEmpty()) {
                        // Nothing linkable in this run — plain text only.
                        val plain = block.segs.filterIsInstance<BodySeg.Plain>()
                            .joinToString("") { it.text }
                        if (plain.isNotEmpty()) {
                            Text(
                                text = plain,
                                style = style,
                                maxLines = effectiveMax,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        var layout by remember(run.text) { mutableStateOf<TextLayoutResult?>(null) }
                        fun actionAt(position: androidx.compose.ui.geometry.Offset): SegAction? {
                            val textLayout = layout ?: return null
                            // getOffsetForPosition returns the nearest insertion point, not
                            // necessarily the glyph under the finger (often the NEXT
                            // character when tapping the right half of a glyph).
                            val insertion = textLayout.getOffsetForPosition(position)
                            return listOf(insertion, insertion - 1).asSequence()
                                .filter { it in 0 until run.text.length }
                                .firstNotNullOfOrNull { offset ->
                                    if (textLayout.getBoundingBox(offset).contains(position))
                                        run.actions.firstOrNull { offset in it.start until it.end }
                                    else null
                                }
                        }
                        Text(
                            text = run.text,
                            style = style,
                            maxLines = effectiveMax,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                layout = result
                                runOverflow[index] = result.hasVisualOverflow || result.lineCount > effectiveMax
                            },
                            modifier = Modifier.semantics {
                                customActions = run.actions.flatMap { action ->
                                    val label = action.accessibilityLabel ?: action.copyText
                                    if (label == null) emptyList() else buildList {
                                        action.action?.let { open ->
                                            add(CustomAccessibilityAction("Open $label") { open(); true })
                                        }
                                        action.copyText?.let { text ->
                                            add(CustomAccessibilityAction("Copy $text") { copyNoteLink(context, text); true })
                                        }
                                    }
                                }
                            }.pointerInput(run, onOpenNote, onLongPressText) {
                                detectTapGestures(
                                    onTap = { position ->
                                        val action = actionAt(position)
                                        if (action?.action != null) action.action() else onOpenNote?.invoke()
                                    },
                                    onLongPress = { position ->
                                        val link = actionAt(position)?.copyText
                                        if (link != null) copyNoteLink(context, link) else onLongPressText?.invoke()
                                    },
                                )
                            },
                        )
                    }
                }

                is BodyBlock.AddressLink -> AddressQuote(
                    raw = block.raw, address = block.address, profiles = profiles, quotedEvents = quotedEvents,
                    depth = quoteNestingDepth, ancestors = quoteAncestors, onThreadClick = onThreadClick,
                    onProfileClick = onProfileClick, onHashtagClick = onHashtagClick,
                )
                is BodyBlock.InlineMedia -> {
                    val isPicture = block.item is MediaItem.Image
                    if (isPicture) inlinePicturesSeen++
                    if (isPicture && !expandedPictures && inlinePicturesSeen > 2) {
                        if (!inlineMoreButtonInserted) {
                            inlineMoreButtonInserted = true
                            Text(
                                text = if (inlinePictureCount - 2 == 1) "show 1 more picture →" else "show ${inlinePictureCount - 2} more pictures →",
                                style = BonyType.tag.copy(color = BonyColors.Accent),
                                modifier = Modifier.clickable { expandedPictures = true }.padding(vertical = 4.dp),
                            )
                        }
                    } else {
                        key(block.item.mediaUrl()) {
                            NoteMediaContent(
                                mediaItems = listOf(block.item),
                                modifier = Modifier.fillMaxWidth(),
                                authorPubkey = mediaAuthorPubkey,
                                sourceEventId = mediaSourceEventId,
                                podcast = mediaPodcast,
                            )
                        }
                    }
                }

                is BodyBlock.NoteLink -> {
                    val referenced = quotedEvents[block.eventId]
                    if (referenced != null && quoteNestingDepth < MAX_INLINE_QUOTE_DEPTH && block.eventId !in quoteAncestors) {
                        // Resolved: show the referenced note, but never recurse without a bound.
                        Spacer(Modifier.height(6.dp))
                        QuotedNoteCard(
                            event = referenced,
                            referenceUri = block.raw,
                            profile = profiles[referenced.pubkey],
                            profiles = profiles,
                            onThreadClick = onThreadClick,
                            onProfileClick = onProfileClick,
                            onHashtagClick = onHashtagClick,
                            fullContent = false,
                            quotedEvents = quotedEvents,
                            nestingDepth = quoteNestingDepth,
                            quoteAncestors = quoteAncestors,
                        )
                        Spacer(Modifier.height(6.dp))
                    } else {
                        // Unresolved or beyond the nesting limit: keep a tappable link.
                        Text(
                            text = "↗ open note",
                            style = BonyType.tag.copy(color = BonyColors.Accent),
                            modifier = Modifier
                                .combinedClickable(
                                    onClick = { onThreadClick?.invoke(block.eventId) },
                                    onLongClick = { copyNoteLink(context, block.raw) },
                                )
                                .padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
          }
        }
        if (collapsed && ((maxHeightPx != null && contentHeightPx > maxHeightPx) || runOverflow.values.any { it })) {
            Text(
                text = "show more →",
                style = BonyType.tag.copy(color = BonyColors.Accent),
                modifier = Modifier
                    .clickable { expanded = true }
                    .padding(top = 4.dp),
            )
        }
    }
}

/**
 * Splits the note into styled clickable segments and builds a single
 * [androidx.compose.ui.text.AnnotatedString]. The parallel [SegAction] list
 * maps character offsets back to the action to run on tap.
 */
private fun buildSegmentedAnnotated(
    segs: List<BodySeg>,
    profiles: Map<String, ProfileContent>,
    onThreadClick: ((String) -> Unit)?,
    onProfileClick: ((String) -> Unit)?,
    onHashtagClick: ((String) -> Unit)?,
    onOpenUrl: (String) -> Unit,
): SegmentedBody {
    val actions = mutableListOf<SegAction>()
    val builder = buildAnnotatedString {
        segs.forEach { seg ->
            when (seg) {
                is BodySeg.Plain -> append(seg.text)

                is BodySeg.Url -> {
                    val start = length
                    // Show and open the tracking-stripped URL.
                    append(seg.url)
                    addStyle(SpanStyle(color = BonyColors.Link, textDecoration = TextDecoration.Underline), start, length)
                    actions.add(SegAction(start, length, copyText = seg.raw) { onOpenUrl(seg.url) })
                }

                is BodySeg.Profile -> {
                    val start = length
                    append(seg.label)
                    addStyle(SpanStyle(color = BonyColors.Accent), start, length)
                    actions.add(SegAction(start, length, copyText = seg.raw,
                        action = onProfileClick?.let { open -> { open(seg.hex) } }))
                }

                is BodySeg.NoteRef -> {
                    val start = length
                    append(seg.label)
                    addStyle(SpanStyle(color = BonyColors.Link, textDecoration = TextDecoration.Underline), start, length)
                    actions.add(SegAction(start, length, action = onThreadClick?.let { open -> { open(seg.eventId) } }))
                }

                is BodySeg.AddressRef -> append(seg.raw)

                is BodySeg.InlineMedia -> Unit // Hoisted into its own body block.

                is BodySeg.Hashtag -> {
                    val start = length
                    append("#${seg.tag}")
                    addStyle(SpanStyle(color = BonyColors.Accent), start, length)
                    actions.add(SegAction(start, length, accessibilityLabel = "hashtag ${seg.tag}",
                        action = onHashtagClick?.let { open -> { open(seg.tag) } }))
                }
            }
        }
    }
    // Greentext last: a line starting with `>` is green end to end, even
    // where it contains a link or mention. Styles added later win over the
    // per-segment colours above for the same characters.
    val greenRanges = greentextLineRanges(builder.text)
    if (greenRanges.isEmpty()) return SegmentedBody(builder, actions, segs)
    val styled = with(androidx.compose.ui.text.AnnotatedString.Builder(builder)) {
        greenRanges.forEach { range ->
            addStyle(SpanStyle(color = BonyColors.GreenText), range.first, range.last + 1)
        }
        toAnnotatedString()
    }
    return SegmentedBody(styled, actions, segs)
}

private fun segment(
    text: String,
    profiles: Map<String, ProfileContent>,
    inlineMediaItems: List<MediaItem> = emptyList(),
): List<BodySeg> {
    val segs = mutableListOf<SegRange>()
    val mediaByUrl = inlineMediaItems.associateBy { it.mediaUrl() }
    social.tbone.util.httpUrlTokens(text).forEach { token ->
        segs.add(SegRange(token.start, token.endExclusive, if (token.url in mediaByUrl) 5 else 1, token.url))
    }
    NPUB_REGEX.findAll(text).forEach { m -> segs.add(SegRange(m.range.first, m.range.last + 1, 2, m.value)) }
    NOTE_REGEX.findAll(text).forEach { m -> segs.add(SegRange(m.range.first, m.range.last + 1, 3, m.value)) }
    HASHTAG_REGEX.findAll(text).forEach { m ->
        // Normalize the tag to lowercase, minus any leading '#'.
        segs.add(SegRange(m.range.first, m.range.last + 1, 4, m.value.drop(1).lowercase()))
    }
    segs.sortBy { it.start }

    val out = mutableListOf<BodySeg>()
    var cursor = 0
    fun pushPlain(from: Int, to: Int) {
        if (to > from) out.add(BodySeg.Plain(text.substring(from, to)))
    }
    segs.forEach { seg ->
        if (seg.start < cursor) return@forEach
        pushPlain(cursor, seg.start)
        when (seg.kind) {
            1 -> out.add(BodySeg.Url(social.tbone.util.LinkCleaner.stripTrackingParams(seg.value), seg.value))
            2 -> {
                val entity = seg.value.removePrefix("nostr:")
                val hex = if (entity.startsWith("npub1")) Nip19.npubToHex(entity) else Nip19.nprofileToHex(entity)
                out.add(
                    if (hex != null) {
                        BodySeg.Profile(hex, "@${profiles[hex]?.bestName ?: abbreviateNpub(hex)}", seg.value)
                    } else {
                        BodySeg.Plain(seg.value)
                    },
                )
            }
            3 -> {
                val eventId = Nip19.nostrUriToEventId(seg.value)
                out.add(
                    if (eventId != null) {
                        BodySeg.NoteRef(eventId, seg.value)
                    } else {
                        Nip19.naddrToAddress(seg.value)?.let { BodySeg.AddressRef(it, seg.value) }
                            ?: BodySeg.Plain(seg.value)
                    },
                )
            }
            4 -> out.add(BodySeg.Hashtag(seg.value))
            5 -> mediaByUrl[seg.value]?.let { out.add(BodySeg.InlineMedia(it)) }
                ?: out.add(BodySeg.Url(social.tbone.util.LinkCleaner.stripTrackingParams(seg.value), seg.value))
        }
        cursor = seg.end
    }
    pushPlain(cursor, text.length)
    return out
}

private fun abbreviateNpub(hex: String): String =
    Nip19.hexToNpub(hex).let { "${it.take(9)}…${it.takeLast(4)}" }

/**
 * Opens a browser for a url.
 *
 * Never fails silently: a direct ACTION_VIEW first (the normal path), then a
 * chooser, and finally a toast — a device with no browser handler, or a
 * handler that vanished between resolution and launch, used to swallow the
 * exception here and leave the tap doing nothing at all.
 */
fun openUrl(context: android.content.Context, url: String) {
    val normalized = when {
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true) -> url
        "://" in url -> url
        else -> "https://$url"
    }
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(normalized))
    if (context !is android.app.Activity) {
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val direct = runCatching { context.startActivity(intent) }.isSuccess
    if (!direct) {
        val chooser = android.content.Intent.createChooser(intent, "open link")
        if (context !is android.app.Activity) {
            chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val viaChooser = runCatching { context.startActivity(chooser) }.isSuccess
        if (!viaChooser) {
            android.widget.Toast.makeText(
                context,
                "No app could open this link",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

/** Copy a link without opening it. */
internal fun copyNoteLink(context: android.content.Context, url: String) {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("link", url))
    android.widget.Toast.makeText(context, "Link copied", android.widget.Toast.LENGTH_SHORT).show()
}
