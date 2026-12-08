package social.tbone.ui.feed

import dev.meadowmark.material.brassZapShimmer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.nostr.Nip19
import social.tbone.nostr.Nip88
import social.tbone.nostr.ProfileContent
import social.tbone.nostr.identity.Phrase
import social.tbone.nostr.isReply
import social.tbone.nostr.quotedEventId
import social.tbone.nostr.replyEventId
import social.tbone.nostr.replyToPubkeys
import social.tbone.ui.components.UserAvatar
import social.tbone.settings.ContentFilter
import social.tbone.settings.LocalContentFilter
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.meadowmark.meadowmarkInLandscape
import social.tbone.ui.meadowmark.meadowmarkNoteContainer
import dev.meadowmark.components.MeadowmarkAlertDialog
import dev.meadowmark.components.MeadowmarkOutlinedField
import dev.meadowmark.components.MeadowmarkDropdownMenu
import social.tbone.ui.theme.BonyType
import social.tbone.ui.theme.appCornerShape
import social.tbone.ui.theme.appClip
import social.tbone.ui.theme.engagementPressScale
import social.tbone.ui.theme.likePopScale
import social.tbone.ui.theme.feedCardBackground
import social.tbone.ui.theme.showPostDividers
import dev.youniversal.theme.YouniversalTheme
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import social.tbone.wallet.ExternalWalletHandoff
import social.tbone.wallet.WalletViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun NoteCard(
    event: Event,
    profile: ProfileContent?,
    profiles: Map<String, ProfileContent> = emptyMap(),
    highlighted: Boolean = false,
    quotedEvent: Event? = null,
    onThreadClick: ((eventId: String) -> Unit)? = null,
    onProfileClick: ((pubkey: String) -> Unit)? = null,
    onHashtagClick: ((tag: String) -> Unit)? = null,
    onReply: ((Event) -> Unit)? = null,
    onBoost: ((Event) -> Unit)? = null,
    onQuote: ((Event) -> Unit)? = null,
    onLike: ((Event) -> Unit)? = null,
    reactors: Set<String>? = null,
    activePubkey: String? = null,
    /** Quoted/reposted notes already resolved by the caller, keyed by id. */
    quotedEvents: Map<String, Event> = emptyMap(),
    /**
     * Id of the note this card references (quote target / repost payload).
     * Lets the card tell "still loading" apart from "gone from every relay"
     * using [LocalQuoteState].
     */
    quotedEventId: String? = null,
    /** Reply counts per note id (from RepliesRepository). */
    replies: Map<String, Int> = emptyMap(),
    /** Notes the active account replied to (from RepliesRepository). */
    repliedByMe: Set<String> = emptySet(),
    /** NIP-88 poll vote counts: poll id -> (option id -> count). */
    pollVoteCounts: Map<String, Map<String, Int>> = emptyMap(),
    /** NIP-88 respondent totals, independent of multi-choice option counts. */
    pollTotalVotes: Map<String, Int> = emptyMap(),
    /** NIP-88 poll votes by the active user: poll id -> option ids. */
    pollMyVotes: Map<String, List<String>> = emptyMap(),
    /** Bumped on vote changes — used to recompute poll counts. */
    pollVoteVersion: Int = 0,
    /** Called when the user casts a poll vote. */
    onPollVote: ((Event, List<String>) -> Unit)? = null,
    /** When true the body text is not truncated — used for notes opened in a thread. */
    fullContent: Boolean = false,
    /**
     * When false the "↳ replying to …" line is suppressed. The thread screen
     * draws its own nesting rails, so the extra line there is just noise.
     */
    showReplyContext: Boolean = true,
    /** When true, displays a pin badge at the top of the card (profile pinned posts). */
    isPinned: Boolean = false,
    /** Meadowmark thread root receives a broader landmark surface. */
    landmark: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val contentFilter = LocalContentFilter.current
    val referencedNotes = remember(quotedEvents, quotedEvent) {
        if (quotedEvent == null || quotedEvents[quotedEvent.id] === quotedEvent) {
            quotedEvents
        } else {
            buildMap(quotedEvents.size + 1) {
                putAll(quotedEvents)
                put(quotedEvent.id, quotedEvent)
            }
        }
    }
    val inSpamDrawer = social.tbone.settings.LocalSpamDrawer.current
    val hidden = remember(
        event.id,
        contentFilter.revision,
        inSpamDrawer,
        contentFilter.blockedPubkeys,
        contentFilter.nsfwMode,
        contentFilter.hideWords,
        referencedNotes,
        contentFilter.followedPubkeys,
        contentFilter.lookalikeFilterOn,
        contentFilter.templateFilterOn,
        contentFilter.ownPubkey,
    ) {
        ContentFilter.hideReason(
            event,
            contentFilter.blockedPubkeys,
            contentFilter.nsfwMode,
            contentFilter.hideWords,
            referencedNotes,
            // A block on someone else must not blank a followed author's note
            // here either — this pass runs after the view model already decided
            // the note is visible, so omitting it left an empty gap. Follows and
            // self are also exempt from the spam signals.
            contentFilter.followedPubkeys,
            contentFilter.lookalikeFilterOn,
            contentFilter.templateFilterOn,
            contentFilter.ownPubkey,
        ).let { reason -> reason != null && !(inSpamDrawer && (reason is social.tbone.settings.HideReason.Lookalike || reason is social.tbone.settings.HideReason.Template || (reason is social.tbone.settings.HideReason.Advanced && reason.likelySpam))) }
    }
    if (hidden) return

    // Inside the Meadowmark feed landscape every card sits on its own cloud /
    // stone surface (null everywhere else, including Meadowmark's other screens).
    val meadowmarkContainer = meadowmarkNoteContainer(event.id, landmark = landmark)

    // Content-warning veil: in COVER mode a labelled note stays in the
    // timeline behind a tap-to-reveal cover (text and media alike).
    var cwRevealed by remember(event.id) { mutableStateOf(false) }
    if (ContentFilter.shouldVeil(event, contentFilter.nsfwMode) && !cwRevealed) {
        ContentWarningVeil(
            reason = ContentFilter.contentWarningReason(event),
            authorLabel = profile?.bestName ?: event.pubkey.phraseHandle(),
            onReveal = { cwRevealed = true },
            modifier = if (meadowmarkContainer != null) modifier.then(meadowmarkContainer) else modifier,
        )
        return
    }

    val youniversal = YouniversalTheme.enabled
    val cardBg = when {
        highlighted -> BonyColors.AccentBg
        youniversal -> feedCardBackground()
        else -> BonyColors.Bg
    }
    val cardShape = appCornerShape(MaterialTheme.shapes.medium, RectangleShape)
    // The classic feed remains edge-to-edge and square. Youniversal turns each
    // note into a softly inset, adjustable-radius surface for clearer grouping,
    // with a small vertical gap so cards float instead of tiling.
    val cardContainerModifier = if (meadowmarkContainer != null) {
        meadowmarkContainer
    } else if (youniversal) {
        Modifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(cardShape)
            .background(cardBg, cardShape)
    } else {
        Modifier.background(cardBg)
    }

    // ── Kind-6 / Kind-16 repost ──────────────────────────────────────────────
    if (event.kind == EventKind.REPOST || event.kind == EventKind.GENERIC_REPOST) {
        val target = quotedEvent
        Column(
            modifier = modifier
                .then(cardContainerModifier)
                .then(
                    if (onThreadClick != null && target != null)
                        Modifier.clickable { onThreadClick(target.id) }
                    else Modifier,
                ),
        ) {
            if (isPinned) {
                PinnedPostBadge(
                    modifier = Modifier.padding(start = 14.dp, top = 10.dp, end = 14.dp),
                )
            }
            // Boost header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(start = 14.dp, top = if (isPinned) 4.dp else 10.dp, end = 14.dp, bottom = 4.dp)
                    .then(
                        if (onProfileClick != null)
                            Modifier.clickable { onProfileClick(event.pubkey) }
                        else Modifier,
                    ),
            ) {
                Text(
                    text = "↻",
                    style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "reposted by ${profile?.bestName ?: event.pubkey.phraseHandle()}" +
                        " · ${event.createdAt.formatRelative()}",
                    style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    maxLines = 1,
                )
            }

            if (target != null) {
                QuotedNoteCard(
                    event = target,
                    profile = profiles[target.pubkey],
                    profiles = profiles,
                    quotedEvents = quotedEvents,
                    onThreadClick = onThreadClick,
                    onProfileClick = onProfileClick,
                    onHashtagClick = onHashtagClick,
                    fullContent = fullContent,
                    pollVoteCounts = pollVoteCounts,
                    pollTotalVotes = pollTotalVotes,
                    pollMyVotes = pollMyVotes,
                    onPollVote = onPollVote,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                NoteEngagementRow(
                    event = target,
                    profile = profiles[target.pubkey],
                    onReply = onReply,
                    onBoost = onBoost,
                    onQuote = onQuote,
                    onLike = onLike,
                    reactors = reactors,
                    activePubkey = activePubkey,
                    replies = replies,
                    repliedByMe = repliedByMe,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                )
            } else {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    ReferencePlaceholder(
                        loadingText = "loading reposted note…",
                        referenceId = quotedEventId,
                        onOpen = onThreadClick,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    NoteActionsMenu(event = event, authorName = profile?.bestName, authorPictureUrl = profile?.picture)
                }
            }
        }
        // Hairline bottom border
        PostCardDivider()
        return
    }

    // ── Kind-1068 poll ───────────────────────────────────────────────────────
    if (event.kind == EventKind.POLL) {
        val parsedPoll = remember(event.id) { parseEventContent(event) }
        val pollInlineMedia = remember(parsedPoll.inlineText, parsedPoll.mediaItems) {
            parsedPoll.mediaItems.filter { it is MediaItem.Image && parsedPoll.inlineText.contains(it.mediaUrl()) }
        }
        val pollTrailingMedia = remember(pollInlineMedia, parsedPoll.mediaItems) {
            parsedPoll.mediaItems.filterNot { it in pollInlineMedia }
        }
        Column(
            modifier = modifier
                .then(cardContainerModifier)
                .then(
                    if (onThreadClick != null)
                        Modifier.clickable { onThreadClick(event.id) }
                    else Modifier,
                )
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
        ) {
            if (isPinned) {
                PinnedPostBadge(modifier = Modifier.padding(bottom = 6.dp))
            }
            // Author row
            Row(verticalAlignment = Alignment.Top) {
                UserAvatar(
                    pubkeyHex = event.pubkey,
                    profile = profile,
                    size = 36.dp,
                    modifier = if (onProfileClick != null)
                        Modifier.clickable { onProfileClick(event.pubkey) }
                    else Modifier,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val name = profile?.bestName
                        if (name != null) {
                            Text(name, style = BonyType.name.copy(color = BonyColors.Text), maxLines = 1)
                            Text(" · ", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
                        }
                        Text(
                            text = remember(event.pubkey) { Phrase.wordsFor(event.pubkey, 3).joinToString("·") },
                            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = remember(event.createdAt) { event.createdAt.formatRelative() },
                            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            // Question text
            if (parsedPoll.text.isNotEmpty()) {
                NoteBodyText(
                    content = parsedPoll.inlineText,
                    style = BonyType.body.copy(color = BonyColors.Text),
                    maxLines = 12,
                    expandable = !fullContent,
                    onThreadClick = onThreadClick,
                    onProfileClick = onProfileClick,
                    onHashtagClick = onHashtagClick,
                    onOpenNote = { onThreadClick?.invoke(event.id) },
                    profiles = profiles,
                    quotedEvents = quotedEvents,
                    inlineMediaItems = pollInlineMedia,
                    mediaAuthorPubkey = event.pubkey,
                    mediaSourceEventId = event.id,
                    mediaPodcast = event.parsedTags.any { it.name == "t" && it.value()?.equals("tbonepodcast", true) == true },
                )
                Spacer(Modifier.height(8.dp))
            }
            if (pollTrailingMedia.isNotEmpty()) {
                NoteMediaContent(
                    mediaItems = pollTrailingMedia,
                    modifier = Modifier.fillMaxWidth(),
                    authorPubkey = event.pubkey,
                    sourceEventId = event.id,
                    podcast = event.parsedTags.any { it.name == "t" && it.value()?.equals("tbonepodcast", true) == true },
                    pictureLimit = (2 - pollInlineMedia.count { it is MediaItem.Image }).coerceAtLeast(0),
                )
                Spacer(Modifier.height(8.dp))
            }
            val pollExtraQuoteIds = remember(event.id) {
                val inlinePollIds = extractInlineQuoteIds(event.content).toSet()
                event.parsedTags.filter { it.name == "q" }.mapNotNull { it.value() }
                    .distinct().filterNot { it in inlinePollIds }.take(32)
            }
            pollExtraQuoteIds.forEach { id ->
                    val quote = quotedEvents[id] ?: quotedEvent?.takeIf { it.id == id }
                    if (quote != null) {
                        QuotedNoteCard(event = quote, profile = profiles[quote.pubkey], profiles = profiles,
                            quotedEvents = quotedEvents, onThreadClick = onThreadClick,
                            onProfileClick = onProfileClick, onHashtagClick = onHashtagClick)
                    } else ReferencePlaceholder("loading quoted note…", id, onThreadClick)
                    Spacer(Modifier.height(8.dp))
                }

            // The poll itself.
            PollCard(
                poll = event,
                voteCounts = pollVoteCounts[event.id] ?: emptyMap(),
                totalVotes = pollTotalVotes[event.id]
                    ?: (pollVoteCounts[event.id]?.values?.sum() ?: 0),
                userVotes = pollMyVotes[event.id] ?: emptyList(),
                onVote = { ids -> onPollVote?.invoke(event, ids) },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))
            NoteEngagementRow(
                event = event,
                profile = profile,
                onReply = onReply,
                onBoost = onBoost,
                onQuote = onQuote,
                onLike = onLike,
                reactors = reactors,
                activePubkey = activePubkey,
                replies = replies,
                repliedByMe = repliedByMe,
            )
        }
        PostCardDivider()
        return
    }

    // ── Kind-1 text note ─────────────────────────────────────────────────────
    val quotedRefId = remember(event.id) {
        event.parsedTags.quotedEventId ?: extractInlineQuoteId(event.content)
    }
    val hasQuote = quotedRefId != null
    // Event-aware parse: carries NIP-92 imeta display hints (size, blurred
    // preview, video poster) into the media items, not just their URLs.
    val parsed = remember(event.id) { parseEventContent(event) }
    // When a quote is present, drop its raw nostr:nevent1…/note1… URI from the
    // body — the quoted note is rendered as a card below, so the URI must
    // never appear as a fake "nevent" link inside the text.
    val bodyText = remember(event.id, quotedRefId, parsed.inlineText) {
        if (quotedRefId != null) stripQuoteRefs(parsed.inlineText, quotedRefId) else parsed.inlineText
    }
    val bodyInlineMedia = remember(bodyText, parsed.mediaItems) {
        parsed.mediaItems.filter { it is MediaItem.Image && bodyText.contains(it.mediaUrl()) }
    }
    val trailingMedia = remember(bodyInlineMedia, parsed.mediaItems) {
        parsed.mediaItems.filterNot { it in bodyInlineMedia }
    }

    Column(
        modifier = modifier
            .then(cardContainerModifier)
            .then(
                if (highlighted) Modifier.border(width = 2.dp, color = BonyColors.Accent,
                    shape = cardShape)
                else Modifier
            )
            .then(
                if (onThreadClick != null)
                    Modifier.clickable { onThreadClick(event.id) }
                else Modifier,
            )
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        if (isPinned) {
            PinnedPostBadge(modifier = Modifier.padding(bottom = 6.dp))
        }

        // Reply context line
        if (showReplyContext && event.parsedTags.isReply) {
            val replyPubkeys = event.parsedTags.replyToPubkeys
            val replyLabel = replyPubkeys.take(1).joinToString { pk ->
                profiles[pk]?.bestName?.take(20) ?: pk.phraseHandle()
            } + if (replyPubkeys.size > 1) " +${replyPubkeys.size - 1}" else ""
            val parentId = event.parsedTags.replyEventId
            Text(
                text = "↳ replying to $replyLabel",
                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                maxLines = 1,
                modifier = if (onThreadClick != null && parentId != null)
                    Modifier.clickable { onThreadClick(parentId) }
                else Modifier,
            )
            Spacer(Modifier.height(6.dp))
        }

        // Author row
        Row(verticalAlignment = Alignment.Top) {
            UserAvatar(
                pubkeyHex = event.pubkey,
                profile = profile,
                size = 36.dp,
                modifier = if (onProfileClick != null)
                    Modifier.clickable { onProfileClick(event.pubkey) }
                else Modifier,
            )

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                // Header: name · phrase · time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val name = profile?.bestName
                        if (name != null) {
                            Text(
                                text = name,
                                style = BonyType.name.copy(color = BonyColors.Text),
                                maxLines = 1,
                            )
                            Text(
                                text = " · ",
                                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                            )
                        }
                        val phrase = remember(event.pubkey) {
                            Phrase.wordsFor(event.pubkey, 3).joinToString("·")
                        }
                        Text(
                            text = phrase,
                            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = remember(event.createdAt) { event.createdAt.formatRelative() },
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Body text — rich (links, npubs, bleep) with a show-more.
                if (bodyText.isNotEmpty()) {
                    val inlineQuotedEvents = remember(quotedEvents, quotedRefId) {
                        if (quotedRefId == null || quotedRefId !in quotedEvents) {
                            quotedEvents
                        } else {
                            quotedEvents.filterKeys { it != quotedRefId }
                        }
                    }
                    NoteBodyText(
                        content = bodyText,
                        style = BonyType.body.copy(color = BonyColors.Text),
                        maxLines = 12,
                        expandable = !fullContent,
                        onThreadClick = onThreadClick,
                        onProfileClick = onProfileClick,
                        onHashtagClick = onHashtagClick,
                        onOpenNote = { onThreadClick?.invoke(event.id) },
                        profiles = profiles,
                        // The explicit quote card below owns this reference;
                        // never let NoteBodyText render the same event a second time.
                        quotedEvents = inlineQuotedEvents,
                        inlineMediaItems = bodyInlineMedia,
                        mediaAuthorPubkey = event.pubkey,
                        mediaSourceEventId = event.id,
                        mediaPodcast = event.parsedTags.any { it.name == "t" && it.value()?.equals("tbonepodcast", true) == true },
                    )
                }

                // Media referenced only by imeta tags (not present inline in prose).
                if (trailingMedia.isNotEmpty()) {
                    Spacer(Modifier.height(if (bodyText.isNotEmpty()) 8.dp else 0.dp))
                    NoteMediaContent(
                        mediaItems = trailingMedia,
                        modifier = Modifier.fillMaxWidth(),
                        authorPubkey = event.pubkey,
                        sourceEventId = event.id,
                        podcast = event.parsedTags.any { it.name == "t" && it.value()?.equals("tbonepodcast", true) == true },
                        pictureLimit = (2 - bodyInlineMedia.count { it is MediaItem.Image }).coerceAtLeast(0),
                    )
                }

                // Quoted note
                if (hasQuote) {
                    Spacer(Modifier.height(8.dp))
                    if (quotedEvent != null) {
                        QuotedNoteCard(
                            event = quotedEvent,
                            referenceUri = quotedRefId?.let { inlineQuoteUri(event.content, it) },
                            profile = profiles[quotedEvent.pubkey],
                            profiles = profiles,
                            onThreadClick = onThreadClick,
                            onProfileClick = onProfileClick,
                            onHashtagClick = onHashtagClick,
                            fullContent = fullContent,
                            quotedEvents = quotedEvents,
                        )
                    } else {
                        // Still loading, or the note is gone from every relay.
                        ReferencePlaceholder(
                            loadingText = "loading quoted note…",
                            referenceId = quotedEventId,
                            onOpen = onThreadClick,
                        )
                    }
                }

                // A note may have several q tags, including references which
                // have no matching NIP-27 URI in its body.
                val inlineIds = extractInlineQuoteIds(event.content).toSet()
                event.parsedTags.filter { it.name == "q" }.mapNotNull { it.value() }
                    .distinct().filter { it != quotedRefId && it !in inlineIds }.take(32).forEach { id ->
                        Spacer(Modifier.height(8.dp))
                        val quote = quotedEvents[id]
                        if (quote != null) QuotedNoteCard(
                            event = quote, profile = profiles[quote.pubkey], profiles = profiles,
                            quotedEvents = quotedEvents, onThreadClick = onThreadClick,
                            onProfileClick = onProfileClick, onHashtagClick = onHashtagClick,
                        ) else ReferencePlaceholder("loading quoted note…", id, onThreadClick)
                    }

                Spacer(Modifier.height(8.dp))

                NoteEngagementRow(
                    event = event,
                    profile = profile,
                    onReply = onReply,
                    onBoost = onBoost,
                    onQuote = onQuote,
                    onLike = onLike,
                    reactors = reactors,
                    activePubkey = activePubkey,
                    replies = replies,
                    repliedByMe = repliedByMe,
                )
            }
        }
    }

    PostCardDivider()
}

/** Between-posts hairline: hidden under Youniversal cards, kept at High contrast. */
@Composable
private fun PostCardDivider() {
    // Meadowmark notes are separated by open sky and meadow, not hairlines.
    if (meadowmarkInLandscape()) return
    if (showPostDividers(YouniversalTheme.enabled, YouniversalTheme.contrast)) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))
    }
}

// ── Quoted / nested card ─────────────────────────────────────────────────────

/**
 * Placeholder for a referenced note that is not available yet.
 *
 * While the lookup is still open it reads as loading. Once the lookup has
 * finished without the note (see [LocalQuoteState]) it becomes a terminal,
 * tappable "unavailable" row — a note no relay has must not sit on "loading…"
 * forever.
 */
@Composable
private fun ReferencePlaceholder(
    loadingText: String,
    referenceId: String?,
    onOpen: ((String) -> Unit)?,
) {
    val quoteState = LocalQuoteState.current
    val refId = referenceId
    val unavailable = quoteState.isUnresolved(refId)
    if (unavailable && refId != null) {
        val onRetry = quoteState.onRetry
        val placeholderShape = appCornerShape(MaterialTheme.shapes.small, RectangleShape)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(placeholderShape)
                .background(BonyColors.SurfaceAlt, placeholderShape)
                .then(
                    if (onOpen != null) Modifier.clickable { onOpen(refId) } else Modifier,
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = "this note isn't available on any relay",
                style = BonyType.meta.copy(color = BonyColors.TextMute),
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                Text(
                    text = "retry",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                    modifier = Modifier
                        .clickable { onRetry(refId) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (onOpen != null) {
                if (onRetry != null) Spacer(Modifier.width(4.dp))
                Text(
                    text = "open ↗",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    } else {
        Text(
            text = loadingText,
            style = BonyType.meta.copy(color = BonyColors.TextMute),
        )
    }
}

@Composable
private fun PinnedPostBadge(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Outlined.PushPin,
            contentDescription = "pinned post",
            tint = BonyColors.Accent,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "pinned",
            style = BonyType.metaDim.copy(color = BonyColors.Accent),
            maxLines = 1,
        )
    }
}

/** Body lines shown inside a quoted note before "show more". */
private const val QUOTED_MAX_LINES = 6

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuotedNoteCard(
    event: Event,
    profile: ProfileContent?,
    profiles: Map<String, ProfileContent> = emptyMap(),
    onThreadClick: ((eventId: String) -> Unit)? = null,
    onProfileClick: ((pubkey: String) -> Unit)? = null,
    onHashtagClick: ((tag: String) -> Unit)? = null,
    /** When true the quoted body is not truncated (thread view). */
    fullContent: Boolean = false,
    /** Already-resolved quoted notes, so a quote-of-a-quote can render inline. */
    quotedEvents: Map<String, Event> = emptyMap(),
    /** Nesting counter — quotes stop nesting after one level so a quote cycle cannot recurse. */
    nestingDepth: Int = 0,
    modifier: Modifier = Modifier,
    quoteAncestors: Set<String> = emptySet(),
    referenceUri: String? = null,
    /** NIP-88 poll vote data and vote callback when rendering a poll event. */
    pollVoteCounts: Map<String, Map<String, Int>> = emptyMap(),
    pollTotalVotes: Map<String, Int> = emptyMap(),
    pollMyVotes: Map<String, List<String>> = emptyMap(),
    onPollVote: ((Event, List<String>) -> Unit)? = null,
) {
    val context = LocalContext.current
    val contentFilter = LocalContentFilter.current
    if (ContentFilter.shouldHide(
            event,
            contentFilter.blockedPubkeys,
            contentFilter.nsfwMode,
            contentFilter.hideWords,
            quotedEvents,
            contentFilter.followedPubkeys,
            contentFilter.lookalikeFilterOn,
            contentFilter.templateFilterOn,
            contentFilter.ownPubkey,
        )
    ) {
        Text(
            text = "quoted note hidden by your content filters",
            style = BonyType.meta.copy(color = BonyColors.TextMute),
            modifier = modifier.fillMaxWidth().padding(8.dp),
        )
        return
    }

    var quotedCwRevealed by remember(event.id) { mutableStateOf(false) }
    if (ContentFilter.shouldVeil(event, contentFilter.nsfwMode) && !quotedCwRevealed) {
        QuotedContentWarningVeil(
            reason = ContentFilter.contentWarningReason(event),
            onReveal = { quotedCwRevealed = true },
            modifier = modifier,
        )
        return
    }

    val parsed = remember(event.id) { parseEventContent(event) }
    val nestedId = event.parsedTags.quotedEventId
        ?: event.parsedTags.firstOrNull { it.name == "q" }?.value()
    // The nested quote is drawn by the dedicated card below, not as a second
    // embedded note block inside the quoted body.
    val bodyText = remember(event.id, nestedId, parsed.inlineText) {
        if (nestedId != null) stripQuoteRefs(parsed.inlineText, nestedId) else parsed.inlineText
    }
    val bodyInlineMedia = remember(bodyText, parsed.mediaItems) {
        parsed.mediaItems.filter { it is MediaItem.Image && bodyText.contains(it.mediaUrl()) }
    }
    val trailingMedia = remember(bodyInlineMedia, parsed.mediaItems) {
        parsed.mediaItems.filterNot { it in bodyInlineMedia }
    }

    val quoteShape = appCornerShape(MaterialTheme.shapes.small, RectangleShape)
    val meadowmarkQuote = meadowmarkInLandscape()
    val quoteBorder = if (meadowmarkQuote) dev.meadowmark.theme.Meadowmark.colors.cloudShade.copy(alpha = 0.74f) else BonyColors.Rule
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(quoteShape)
            .border(1.dp, quoteBorder, quoteShape)
            .then(
                if (meadowmarkQuote) Modifier.background(
                    Brush.verticalGradient(
                        listOf(
                            dev.meadowmark.theme.Meadowmark.colors.cloud.copy(alpha = 0.88f),
                            dev.meadowmark.theme.Meadowmark.colors.cloudShade.copy(alpha = 0.86f),
                        ),
                    ),
                    quoteShape,
                ) else Modifier.background(BonyColors.SurfaceAlt, quoteShape),
            )
            .then(
                if (referenceUri != null)
                    Modifier.combinedClickable(onClick = { onThreadClick?.invoke(event.id) },
                        onLongClick = { copyNoteLink(context, referenceUri) })
                else if (onThreadClick != null)
                    Modifier.clickable { onThreadClick(event.id) }
                else Modifier,
            )
            .padding(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = if (onProfileClick != null)
                Modifier.clickable { onProfileClick(event.pubkey) }
            else Modifier,
        ) {
            UserAvatar(
                pubkeyHex = event.pubkey,
                profile = profile,
                size = 22.dp,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = profile?.bestName ?: event.pubkey.phraseHandle(),
                style = BonyType.metaDim.copy(color = BonyColors.TextDim),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = remember(event.createdAt) { event.createdAt.formatRelative() },
                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
            )
        }

        if (event.parsedTags.isReply) {
            val replyPubkeys = event.parsedTags.replyToPubkeys
            val replyLabel = replyPubkeys.take(1).joinToString { pubkey ->
                profiles[pubkey]?.bestName?.take(20) ?: pubkey.phraseHandle()
            } + if (replyPubkeys.size > 1) " +${replyPubkeys.size - 1}" else ""
            val parentId = event.parsedTags.replyEventId
            Text(
                text = "↳ replying to $replyLabel",
                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                maxLines = 1,
                modifier = if (onThreadClick != null && parentId != null)
                    Modifier.clickable { onThreadClick(parentId) }
                else Modifier,
            )
        }

        if (bodyText.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            NoteBodyText(
                content = bodyText,
                style = BonyType.bodyDim.copy(color = BonyColors.TextDim),
                maxLines = QUOTED_MAX_LINES,
                expandable = !fullContent,
                onThreadClick = onThreadClick,
                onProfileClick = onProfileClick,
                onHashtagClick = onHashtagClick,
                onOpenNote = { onThreadClick?.invoke(event.id) },
                onLongPressText = referenceUri?.let { uri -> { copyNoteLink(context, uri) } },
                profiles = profiles,
                quotedEvents = quotedEvents,
                quoteNestingDepth = nestingDepth + 1,
                quoteAncestors = quoteAncestors + event.id,
                inlineMediaItems = bodyInlineMedia,
                mediaAuthorPubkey = event.pubkey,
                mediaSourceEventId = event.id,
                mediaPodcast = event.parsedTags.any { it.name == "t" && it.value()?.equals("tbonepodcast", true) == true },
            )
        }

        // Fallback for media supplied only by imeta tags and absent from body text.
        if (trailingMedia.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            NoteMediaContent(
                mediaItems = trailingMedia,
                authorPubkey = event.pubkey,
                sourceEventId = event.id,
                podcast = event.parsedTags.any { it.name == "t" && it.value()?.equals("tbonepodcast", true) == true },
                pictureLimit = (2 - bodyInlineMedia.count { it is MediaItem.Image }).coerceAtLeast(0),
            )
        }

        // NIP-88 poll options: render interactive PollCard when vote wiring is
        // provided (e.g. expanded notifications, reposts) or a compact option
        // list when embedded read-only, so poll options are never missing.
        if (event.kind == EventKind.POLL) {
            val pollOptions = remember(event.id) { Nip88.parsePollOptions(event) }
            if (pollOptions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                if (onPollVote != null) {
                    PollCard(
                        poll = event,
                        voteCounts = pollVoteCounts[event.id] ?: emptyMap(),
                        totalVotes = pollTotalVotes[event.id]
                            ?: (pollVoteCounts[event.id]?.values?.sum() ?: 0),
                        userVotes = pollMyVotes[event.id] ?: emptyList(),
                        onVote = { ids -> onPollVote(event, ids) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PollOptionsPreview(
                        poll = event,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Quote of a quote still renders (one level, so a cycle cannot recurse).
        val nested = nestedId?.let { quotedEvents[it] }
        val nestedUnavailable = if (nestedId != null && nested == null) {
            LocalQuoteState.current.isUnresolved(nestedId)
        } else {
            false
        }
        if (nestedUnavailable) {
            // The note this one quotes is gone; say so instead of showing nothing.
            Spacer(Modifier.height(6.dp))
            Text(
                text = "quoted note isn't available",
                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
            )
        }
        if (nested != null && nested.id != event.id && nested.id !in quoteAncestors && nestingDepth < 1) {
            Spacer(Modifier.height(8.dp))
            QuotedNoteCard(
                event = nested,
                profile = profiles[nested.pubkey],
                profiles = profiles,
                onThreadClick = onThreadClick,
                onProfileClick = onProfileClick,
                onHashtagClick = onHashtagClick,
                fullContent = false,
                quotedEvents = quotedEvents,
                nestingDepth = nestingDepth + 1,
                quoteAncestors = quoteAncestors + event.id,
                pollVoteCounts = pollVoteCounts,
                pollTotalVotes = pollTotalVotes,
                pollMyVotes = pollMyVotes,
                onPollVote = onPollVote,
            )
        }
    }
}

@Composable
private fun ContentWarningVeil(
    reason: String?,
    authorLabel: String,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (meadowmarkInLandscape()) Modifier else Modifier.background(BonyColors.Bg))
            .clickable { onReveal() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(
            text = "⚠ sensitive content",
            style = BonyType.body.copy(color = BonyColors.Text),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (reason.isNullOrBlank()) {
                "$authorLabel labelled this note · tap to show"
            } else {
                "$authorLabel labelled this note: $reason · tap to show"
            },
            style = BonyType.meta.copy(color = BonyColors.TextMute),
        )
    }
    PostCardDivider()
}

@Composable
private fun QuotedContentWarningVeil(
    reason: String?,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BonyColors.Rule)
            .background(BonyColors.SurfaceAlt)
            .clickable { onReveal() }
            .padding(10.dp),
    ) {
        Text(
            text = "⚠ sensitive content",
            style = BonyType.meta.copy(color = BonyColors.Text),
        )
        Text(
            text = if (reason.isNullOrBlank()) "tap to show" else "$reason · tap to show",
            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
        )
    }
}

// ── Engagement row ───────────────────────────────────────────────────────────

@Composable
private fun NoteEngagementRow(
    event: Event,
    profile: ProfileContent?,
    onReply: ((Event) -> Unit)?,
    onBoost: ((Event) -> Unit)?,
    onQuote: ((Event) -> Unit)?,
    onLike: ((Event) -> Unit)?,
    reactors: Set<String>?,
    activePubkey: String?,
    replies: Map<String, Int> = emptyMap(),
    repliedByMe: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val walletViewModel: WalletViewModel = hiltViewModel()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val moneroXapsEnabled by walletViewModel.moneroXapsEnabled.collectAsStateWithLifecycle()
    val lightningZapsEnabled by walletViewModel.lightningZapsEnabled.collectAsStateWithLifecycle()
    var xapPending by remember(event.id) { mutableStateOf(false) }
    var zapPending by remember(event.id) { mutableStateOf(false) }
    var showZapDialog by remember(event.id) { mutableStateOf(false) }
    var zapAmount by remember(event.id) { mutableStateOf("21") }
    var zapRecipient by remember(event.id) { mutableStateOf<WalletViewModel.LightningRecipient?>(null) }
    var zapLookupDone by remember(event.id) { mutableStateOf(false) }
    var zapLookupError by remember(event.id) { mutableStateOf<String?>(null) }
    var zapSender by remember(event.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(showZapDialog, event.id) {
        if (showZapDialog) {
            zapLookupDone = false
            zapRecipient = null
            zapLookupError = null
            zapSender = activePubkey
            try {
                zapRecipient = walletViewModel.resolveLightningRecipient(event.pubkey, profile)
                if (zapRecipient == null) zapLookupError = "No Lightning address found on the recipient's profile."
                if (zapSender == null) zapLookupError = "Sign in to send a zap."
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { zapLookupError = "Could not load the recipient's profile. Check relay connection." }
            finally { zapLookupDone = true }
        }
    }
    var handoffRequest by remember(event.id) { mutableStateOf<WalletHandoffRequest?>(null) }
    val hasReacted = activePubkey != null && reactors?.contains(activePubkey) == true
    val likeCount = reactors?.size ?: 0
    val replyCount = replies[event.id] ?: 0
    val didReply = activePubkey != null && event.id in repliedByMe
    var repostPressed by remember(event.id) { mutableStateOf(false) }
    var quotePressed by remember(event.id) { mutableStateOf(false) }
    var showRepostMenu by remember(event.id) { mutableStateOf(false) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onReply != null) {
            EngagementButton(
                icon = if (didReply) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                contentDescription = "Reply",
                count = replyCount,
                tint = if (didReply) BonyColors.Accent else BonyColors.TextMute,
                onClick = { onReply(event) },
            )
        }
        if (onBoost != null || onQuote != null) {
            Box {
                EngagementButton(
                    icon = Icons.Outlined.Repeat,
                    contentDescription = "Repost or quote",
                    count = 0,
                    tint = if (repostPressed || quotePressed) BonyColors.Accent else BonyColors.TextMute,
                    onClick = { showRepostMenu = true },
                )
                MeadowmarkDropdownMenu(expanded = showRepostMenu, onDismissRequest = { showRepostMenu = false }) {
                    if (onBoost != null) DropdownMenuItem(
                        text = { Text("Repost") },
                        leadingIcon = { Icon(Icons.Outlined.Repeat, contentDescription = null) },
                        onClick = { showRepostMenu = false; repostPressed = true; onBoost(event) },
                    )
                    if (onQuote != null) DropdownMenuItem(
                        text = { Text("Quote") },
                        leadingIcon = { Icon(Icons.Outlined.FormatQuote, contentDescription = null) },
                        onClick = { showRepostMenu = false; quotePressed = true; onQuote(event) },
                    )
                }
            }
        }
        if (onLike != null) {
            LikeButton(
                event = event,
                hasReacted = hasReacted,
                likeCount = likeCount,
                activePubkey = activePubkey,
                onLike = onLike,
            )
        }
        if (lightningZapsEnabled) EngagementButton(
            icon = Icons.Outlined.Bolt,
            contentDescription = if (zapPending) "Preparing Lightning invoice" else "Zap with Lightning",
            count = 0,
            tint = if (zapPending) BonyColors.Warn else BonyColors.TextMute,
            onClick = { if (!zapPending) showZapDialog = true },
        )
        if (moneroXapsEnabled) {
            EngagementButton(
                customIcon = { tint -> MoneroGlyph(tint) },
                contentDescription = if (xapPending) "Looking up Monero address" else "Xap with Monero",
                count = 0,
                tint = if (xapPending) BonyColors.Warn else BonyColors.TextMute,
                onClick = {
                    if (!xapPending) {
                        scope.launch {
                            xapPending = true
                            try {
                                val lookup = walletViewModel.lookupMoneroTarget(event.pubkey)
                                val address = lookup.moneroAddress
                                when {
                                    address == null && lookup.fullySynced && !lookup.usedLocalCache -> Toast.makeText(
                                        context,
                                        if (lookup.event == null) {
                                            "This author has not published a Monero payment address"
                                        } else {
                                            "This author's latest payment-target event has no usable Monero address"
                                        },
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    address == null -> Toast.makeText(
                                        context,
                                        "Could not load this author's Monero address from connected relays",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    else -> {
                                        if (!lookup.fullySynced || lookup.usedLocalCache) {
                                            Toast.makeText(
                                                context,
                                                "Using the last saved Monero target. Verify it in your wallet before sending.",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                        if (ExternalWalletHandoff.openMoneroWallet(context, address)) {
                                            Toast.makeText(
                                                context,
                                                "Monero hand-off started. Confirm recipient and amount in your wallet.",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        } else {
                                            handoffRequest = WalletHandoffRequest(
                                                WalletHandoffRail.MONERO,
                                                address,
                                            )
                                        }
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                Toast.makeText(
                                    context,
                                    error.message ?: "Could not look up this Monero target",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } finally {
                                xapPending = false
                            }
                        }
                    }
                },
            )
        }
        NoteActionsMenu(event = event, authorName = profile?.bestName, authorPictureUrl = profile?.picture)
    }
    if (showZapDialog) {
        val sats = zapAmount.toLongOrNull()
        MeadowmarkAlertDialog(
            onDismissRequest = { showZapDialog = false },
            title = { Text("Lightning zap", color = BonyColors.Text) },
            text = {
                Column {
                    Text("Choose an amount in sats. Confirm the recipient, then review and pay in your wallet.", color = BonyColors.TextDim)
                    Text(when {
                        !zapLookupDone -> "Checking recipient profile on relays…"
                        zapLookupError != null -> zapLookupError!!
                        zapRecipient?.relayConfirmed == true -> "Recipient: ${zapRecipient!!.address}"
                        else -> "Unconfirmed cached recipient: ${zapRecipient?.address}. Verify the address before proceeding."
                    }, color = if (zapRecipient?.relayConfirmed == true) BonyColors.Text else BonyColors.Warn)
                    val amountChange: (String) -> Unit = { value ->
                        if (value.length <= 7 && value.all(Char::isDigit)) zapAmount = value
                    }
                    val numericKeyboard = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    )
                    if (dev.meadowmark.theme.Meadowmark.active) {
                        MeadowmarkOutlinedField(
                            value = zapAmount,
                            onValueChange = amountChange,
                            label = "Amount (sats)",
                            singleLine = true,
                            keyboardOptions = numericKeyboard,
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                        )
                    } else {
                        androidx.compose.material3.OutlinedTextField(
                            value = zapAmount,
                            onValueChange = amountChange,
                            label = { Text("Amount (sats)") },
                            singleLine = true,
                            keyboardOptions = numericKeyboard,
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    modifier = if (dev.meadowmark.theme.Meadowmark.active) Modifier.brassZapShimmer(dev.meadowmark.theme.Meadowmark.colors) else Modifier,
                    enabled = sats != null && sats in 1L..1_000_000L && !zapPending && zapLookupDone && zapRecipient != null && zapSender != null && activePubkey == zapSender,
                    onClick = {
                    val amount = sats ?: return@TextButton
                    val address = zapRecipient?.address ?: return@TextButton
                    val sender = zapSender ?: return@TextButton
                    showZapDialog = false
                    scope.launch {
                        zapPending = true
                        try {
                            walletViewModel.createLightningInvoice(event, address, amount, sender).fold(
                                onSuccess = { invoice ->
                                    if (ExternalWalletHandoff.openLightningWallet(context, invoice)) {
                                        Toast.makeText(context, "Invoice handed to your wallet. Confirm payment there.", Toast.LENGTH_LONG).show()
                                    } else {
                                        handoffRequest = WalletHandoffRequest(WalletHandoffRail.LIGHTNING, invoice)
                                    }
                                },
                                onFailure = { error -> Toast.makeText(context, error.message ?: "Could not prepare invoice", Toast.LENGTH_LONG).show() },
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Toast.makeText(context, error.message ?: "Could not prepare invoice", Toast.LENGTH_LONG).show()
                        } finally { zapPending = false }
                    }
                }) { Text("open wallet") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { showZapDialog = false }) { Text("cancel") } },
        )
    }
    handoffRequest?.let { request ->
        WalletHandoffDialog(request = request, onDismiss = { handoffRequest = null })
    }
}

/**
 * The like button. With multi emoji reactions off (or no emojis saved) it is
 * the classic heart. With one saved emoji a tap reacts with it directly; with
 * two or more a compact box pops up to choose which one. Once reacted, the
 * emoji you used replaces the heart on that note.
 */
@Composable
private fun LikeButton(
    event: Event,
    hasReacted: Boolean,
    likeCount: Int,
    activePubkey: String?,
    onLike: (Event) -> Unit,
) {
    val config = social.tbone.ui.reactions.LocalReactionConfig.current
    val reactionContentKey = remember(event.id, activePubkey) {
        activePubkey?.let { social.tbone.reactions.reactionKey(event.id, it) }
    }
    val myContent by remember(config.contentsFlow, reactionContentKey) {
        if (reactionContentKey == null) {
            flowOf(null)
        } else {
            config.contentsFlow.map { it[reactionContentKey] }.distinctUntilChanged()
        }
    }.collectAsStateWithLifecycle(
        initialValue = reactionContentKey?.let { config.contentsFlow.value[it] },
    )
    val myEmoji = myContent?.takeIf { hasReacted && social.tbone.ui.reactions.isEmojiReaction(it) }
    var pickerOpen by remember { mutableStateOf(false) }
    val onClick: () -> Unit = {
        if (!hasReacted) {
            val emojis = config.emojis
            val reactWith = config.reactWith
            when {
                emojis.size > 1 && reactWith != null -> pickerOpen = true
                emojis.size == 1 && reactWith != null -> reactWith(event, emojis.first())
                else -> onLike(event)
            }
        }
    }

    // Acknowledge a fresh like with a tiny pop; arriving at an already-liked
    // note (scroll-in) must not pop — only the false -> true edge triggers it.
    var likePopActive by remember { mutableStateOf(false) }
    val wasLikedBefore = remember { mutableStateOf(hasReacted) }
    LaunchedEffect(hasReacted) {
        if (hasReacted && !wasLikedBefore.value) {
            likePopActive = true
            delay(120)
            likePopActive = false
        }
        wasLikedBefore.value = hasReacted
    }
    val likePop by animateFloatAsState(
        targetValue = likePopScale(likePopActive),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "likePop",
    )
    val likeInteraction = remember { MutableInteractionSource() }
    val likePressed by likeInteraction.collectIsPressedAsState()
    val likePress by animateFloatAsState(
        targetValue = engagementPressScale(likePressed),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "likePress",
    )

    Box(
        modifier = Modifier.graphicsLayer {
            scaleX = likePop * likePress
            scaleY = likePop * likePress
        },
    ) {
        if (myEmoji != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .appClip(MaterialTheme.shapes.small)
                    .clickable(
                        interactionSource = likeInteraction,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = myEmoji,
                        style = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = likeCount.toString(),
                    style = BonyType.count.copy(color = BonyColors.Accent),
                )
            }
        } else {
            EngagementButton(
                icon = if (hasReacted) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "Like",
                count = likeCount,
                tint = if (hasReacted) BonyColors.Accent else BonyColors.TextMute,
                onClick = onClick,
            )
        }
        if (pickerOpen) {
            social.tbone.ui.reactions.EmojiReactionPicker(
                emojis = config.emojis,
                onPick = { emoji ->
                    pickerOpen = false
                    config.reactWith?.invoke(event, emoji)
                },
                onDismiss = { pickerOpen = false },
            )
        }
    }
}

/**
 * A single, larger engagement button: recognizable icon + optional count.
 * Icons are ~20dp with a generous 40dp+ touch target — about twice the old
 * glyph row — so the action bar can't interfere with tapping them.
 */
@Composable
private fun EngagementButton(
    icon: ImageVector? = null,
    customIcon: (@Composable (Color) -> Unit)? = null,
    contentDescription: String,
    count: Int,
    tint: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = engagementPressScale(pressed),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "engagementPress",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .appClip(MaterialTheme.shapes.small)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        when {
            customIcon != null -> customIcon(tint)
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        if (count > 0 || contentDescription == "Reply" || contentDescription == "Like") {
            Spacer(Modifier.width(4.dp))
            Text(
                text = count.toString(),
                style = BonyType.count.copy(color = tint),
            )
        }
    }
}

@Composable
private fun MoneroGlyph(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val scale = size.minDimension / 24f
        drawCircle(
            color = tint,
            radius = 9f * scale,
            center = center,
            style = Stroke(width = 1.7f * scale),
        )
        val path = Path().apply {
            moveTo(4f * scale, 16.5f * scale)
            lineTo(4f * scale, 9f * scale)
            lineTo(12f * scale, 16f * scale)
            lineTo(20f * scale, 9f * scale)
            lineTo(20f * scale, 16.5f * scale)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 1.7f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

// ── Helpers ──────────────────────────────────────────────────────────────────

/** Short 3-word phrase handle fallback for when there's no display name. */
private fun String.phraseHandle(): String {
    val words = Phrase.wordsFor(this, 3)
    return if (words.all { it == "·····" }) {
        val npub = Nip19.hexToNpub(this)
        "${npub.take(9)}…"
    } else {
        words.joinToString("·")
    }
}

private fun Long.formatRelative(): String {
    val now = System.currentTimeMillis() / 1000
    val delta = now - this
    return when {
        delta < 60   -> "now"
        delta < 3600 -> "${delta / 60}m"
        delta < 86400 -> "${delta / 3600}h"
        delta < 604800 -> "${delta / 86400}d"
        else -> runCatching {
            Instant.ofEpochSecond(this).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MMM d"))
        }.getOrDefault("unknown date")
    }
}
