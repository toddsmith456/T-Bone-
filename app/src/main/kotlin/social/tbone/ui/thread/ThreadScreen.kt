package social.tbone.ui.thread

import social.tbone.ui.theme.feedPageBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import social.tbone.nostr.Event
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import dev.youniversal.theme.YouniversalTheme
import social.tbone.settings.uiLabel
import social.tbone.ui.feed.ObservedNoteCard
import social.tbone.ui.theme.BonyColors
import dev.meadowmark.theme.Meadowmark
import social.tbone.ui.meadowmark.MeadowmarkSocialViewport
import social.tbone.ui.meadowmark.meadowmarkSocialBackground
import social.tbone.ui.meadowmark.meadowmarkSharedNote
import social.tbone.ui.theme.BonyType
import social.tbone.ui.theme.appBorder
import kotlinx.coroutines.flow.first

/**
 * Thread screen.
 *
 * Renders the flattened conversation tree produced by [ThreadTree]: the root,
 * every note between it and the tapped note (fetched automatically — the old
 * "replies in between" placeholder is gone), then the complete reply tree as
 * nested mini threads with indent rails. Every branch is rendered fully
 * expanded, so the whole conversation can be read at a glance: there is no
 * fold or "see more replies" affordance on this screen.
 */
@Composable
fun ThreadScreen(
    onBack: () -> Unit,
    onProfileClick: (pubkey: String) -> Unit = {},
    onThreadClick: (eventId: String) -> Unit = {},
    onHashtagClick: (tag: String) -> Unit = {},
    onReplyClick: (Event) -> Unit = {},
    onQuoteClick: (Event) -> Unit = {},
    viewModel: ThreadViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activePubkey by viewModel.activePubkey.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val items = uiState.items
    val latestItems by rememberUpdatedState(items)
    val latestNotFound by rememberUpdatedState(uiState.notFound)
    val latestContentFiltered by rememberUpdatedState(uiState.contentFiltered)
    val latestRootId by rememberUpdatedState(uiState.root?.id)
    val latestLoadingContext by rememberUpdatedState(uiState.loadingContext)

    // Initial focus is one-shot, after the ancestor chain has been flattened.
    // Re-targeting on every item-count change was snapping the reader back to
    // the originally opened (often reposted) reply after they scrolled up.
    LaunchedEffect(uiState.focusedEventId) {
        val targetIndex = snapshotFlow {
            val target = latestItems.indexOfFirst {
                it is ThreadItem.Note && it.event.id == uiState.focusedEventId
            }
            val rootReady = latestRootId?.let { rootId ->
                latestItems.any { it is ThreadItem.Note && it.event.id == rootId }
            } ?: false
            target to (latestNotFound || latestContentFiltered || (target >= 0 && !latestLoadingContext && rootReady))
        }.first { (_, ready) -> ready }.first
        if (targetIndex >= 0) listState.animateScrollToItem(targetIndex)
    }

    val quoteState = remember(viewModel) {
        social.tbone.ui.feed.QuoteState(
            onRetry = viewModel::retryQuote,
            unresolvedFlow = viewModel.unresolvedQuoteIds,
        )
    }

    MeadowmarkSocialViewport(
        modifier = Modifier.fillMaxSize(),
        motionSource = {
            val firstVisible = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            listState.firstVisibleItemIndex to (firstVisible?.offset?.let { -it } ?: listState.firstVisibleItemScrollOffset)
        },
        itemPositionSource = { key ->
            listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
        },
    ) {
    CompositionLocalProvider(
        social.tbone.ui.feed.LocalQuoteState provides quoteState,
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(meadowmarkSocialBackground(feedPageBackground())),
    ) {
        // ── Top bar ───────────────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(meadowmarkSocialBackground(feedPageBackground()))
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "←",
                    style = BonyType.body.copy(color = BonyColors.TextMute),
                    modifier = Modifier.clickable { onBack() },
                )
                Spacer(Modifier.width(8.dp))
                Text("thread", style = BonyType.body.copy(color = BonyColors.Text))
                if (uiState.replyCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${uiState.replyCount} ${if (uiState.replyCount == 1) "reply" else "replies"}",
                        style = BonyType.meta.copy(color = BonyColors.TextMute),
                    )
                }
                if (uiState.loadingContext) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "loading…",
                        style = BonyType.meta.copy(color = BonyColors.TextMute),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))
        }

        // ── Content ───────────────────────────────────────────────────────────
        when {
            uiState.isLoading && items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BonyColors.Accent, strokeWidth = 1.dp)
                }
            }
            uiState.notFound && items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "this note was not found on any relay",
                        style = BonyType.meta.copy(color = BonyColors.TextMute),
                    )
                }
            }
            uiState.contentFiltered && items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "this note is hidden by your content filters",
                        style = BonyType.meta.copy(color = BonyColors.TextMute),
                    )
                }
            }
            else -> {
                var spamExpanded by androidx.compose.runtime.saveable.rememberSaveable(uiState.root?.id) { androidx.compose.runtime.mutableStateOf(false) }
                val spamItems = items.filterIsInstance<ThreadItem.CollapsedFlagged>()
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    items(
                        items = items.filterNot { it is ThreadItem.CollapsedFlagged },
                        key = { item -> item.key },
                        contentType = { item -> item::class.simpleName ?: "item" },
                    ) { item ->
                        // The tree only emits Note rows; spam-flagged replies
                        // are appended as revealable CollapsedFlagged rows.
                        if (item is ThreadItem.Note) {
                            ThreadRow(
                                item = item,
                                rootId = uiState.root?.id,
                                viewModel = viewModel,
                                activePubkey = activePubkey,
                                onThreadClick = onThreadClick,
                                onProfileClick = onProfileClick,
                                onHashtagClick = onHashtagClick,
                                onReplyClick = onReplyClick,
                                onQuoteClick = onQuoteClick,
                            )
                        }
                    }

                    if (spamItems.isNotEmpty()) {
                        item(key = "likely_spam_toggle") {
                            Text(
                                text = if (spamExpanded) "▾ hide likely spam replies (${spamItems.size})" else "▸ see likely spam replies (${spamItems.size})",
                                style = BonyType.meta.copy(color = BonyColors.Accent),
                                modifier = Modifier.fillMaxWidth().clickable { spamExpanded = !spamExpanded }.padding(16.dp),
                            )
                        }
                        if (spamExpanded) {
                            items(items = spamItems, key = { it.key }) { spam ->
                                androidx.compose.runtime.CompositionLocalProvider(social.tbone.settings.LocalSpamDrawer provides true) {
                                    Column {
                                        Text(spam.reason.uiLabel(), style = BonyType.meta.copy(color = BonyColors.TextMute), modifier = Modifier.padding(horizontal = 14.dp))
                                        ThreadRow(
                                            item = ThreadItem.Note(event = spam.event, depth = 0),
                                            rootId = uiState.root?.id,
                                            viewModel = viewModel,
                                            activePubkey = activePubkey,
                                            onThreadClick = onThreadClick,
                                            onProfileClick = onProfileClick,
                                            onHashtagClick = onHashtagClick,
                                            onReplyClick = onReplyClick,
                                            onQuoteClick = onQuoteClick,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "thread_dead_end") {
                        val lastNoteDepth = items.lastOrNull { it is ThreadItem.Note }
                            ?.let { (it as ThreadItem.Note).depth } ?: 0
                        ThreadDeadEnd(uiState.replyCount, lastNoteDepth)
                    }
                }
            }
        }
    }
    }
    }
}

/**
 * One note plus its indent rail. The rail is drawn behind the card: a vertical
 * guide at each depth level, with a rounded corner turning into this row. Rails
 * that have no same-depth row directly above start dashed, so they read as a
 * continuation rather than a line appearing out of nowhere.
 */
@Composable
private fun ThreadRow(
    item: ThreadItem.Note,
    rootId: String?,
    viewModel: ThreadViewModel,
    activePubkey: String?,
    onThreadClick: (String) -> Unit,
    onProfileClick: (String) -> Unit,
    onHashtagClick: (String) -> Unit,
    onReplyClick: (Event) -> Unit,
    onQuoteClick: (Event) -> Unit,
) {
    val event = item.event
    val depth = item.depth.coerceAtMost(ThreadIndent.MAX_RAIL_DEPTH)
    // The note you opened and the thread root are shown in full; replies stay
    // compact so the thread remains scannable.
    val isThreadRoot = event.id == rootId

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .threadRail(
                depth = depth,
                highlightLastRail = item.highlighted,
                subtleRailColor = when {
                    Meadowmark.active -> Meadowmark.colors.ivy.copy(alpha = 0.48f)
                    YouniversalTheme.enabled -> MaterialTheme.colorScheme.outlineVariant
                    else -> BonyColors.RuleStrong
                },
            ),
    ) {
        ObservedNoteCard(
            event = event,
            profilesFlow = viewModel.profiles,
            quotedEventsFlow = viewModel.quotedEvents,
            reactionsFlow = viewModel.reactions,
            repliesFlow = viewModel.replies,
            repliedByMeFlow = viewModel.repliedByMe,
            pollVoteCountsFlow = viewModel.pollVoteCounts,
            pollTotalVotesFlow = viewModel.pollTotalVotes,
            pollMyVotesFlow = viewModel.pollMyVotes,
            activePubkey = activePubkey,
            highlighted = item.highlighted,
            fullContent = isThreadRoot || item.highlighted,
            showReplyContext = false,
            onThreadClick = onThreadClick,
            onProfileClick = onProfileClick,
            onHashtagClick = onHashtagClick,
            onReply = onReplyClick,
            onBoost = viewModel::boost,
            onQuote = onQuoteClick,
            onLike = viewModel::react,
            onPollVote = viewModel::voteOnPoll,
            landmark = isThreadRoot && Meadowmark.active,
            modifier = if (isThreadRoot) Modifier.meadowmarkSharedNote(event.id) else Modifier,
        )

        // The whole thread is always shown expanded — no fold toggles.
    }
}

/** "no more replies" terminator — no rail, text only. */
@Composable
private fun ThreadDeadEnd(replyCount: Int, depth: Int) {
    // The terminator has to line up with the *text* of the notes above it, not
    // with the rail. Note cards inset their content by their own horizontal
    // padding, so aligning to the rail-only inset left this label ~12dp further
    // left than every note and clipped the first character off the screen edge.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ThreadIndent.LEFT_INSET +
                    ThreadIndent.RAIL_STEP * depth.coerceAtMost(ThreadIndent.MAX_RAIL_DEPTH) +
                    ThreadIndent.CONTENT_INSET,
                end = ThreadIndent.MIN_END_PADDING,
                top = 6.dp,
                bottom = 18.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (replyCount == 0) "no replies yet" else "end of thread",
            style = BonyType.meta.copy(color = BonyColors.TextMute),
        )
    }
}

/** Compact zebra rails modeled on Amethyst's thread view (2dp strokes, 3dp per level). */
internal object ThreadIndent {
    const val MAX_RAIL_DEPTH = 16
    val LEFT_INSET = 2.dp
    val RAIL_STEP = 3.dp
    val RAIL_WIDTH = 2.dp

    /**
     * Horizontal padding a thread note card applies to its own content. Kept in
     * sync with [social.tbone.ui.feed.NoteCard]'s 14dp text inset so rail-less
     * rows (like the dead-end label) start on the same column as the notes.
     */
    val CONTENT_INSET = 12.dp

    /** Keeps trailing text off the screen edge when the thread is deeply nested. */
    val MIN_END_PADDING = 14.dp
}

/**
 * Draws a tight vertical rail for each reply level. Unlike the former wide elbow
 * tree, adjacent rows line up as continuous stripes, leaving the note cards wide
 * enough to read on a phone. The selected note's innermost stripe uses the accent.
 */
private fun Modifier.threadRail(
    depth: Int,
    highlightLastRail: Boolean,
    /** Non-highlight rail colour; passed in from composition (Youniversal uses the subtle outline). */
    subtleRailColor: Color = BonyColors.RuleStrong,
): Modifier {
    if (depth <= 0) return this
    return this.drawBehind {
        val inset = ThreadIndent.LEFT_INSET.toPx()
        val step = ThreadIndent.RAIL_STEP.toPx()
        val stroke = ThreadIndent.RAIL_WIDTH.toPx()
        for (level in 0 until depth) {
            val x = inset + level * step
            drawLine(
                color = if (highlightLastRail && level == depth - 1) BonyColors.Accent else subtleRailColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = stroke,
            )
        }
    }.padding(start = ThreadIndent.LEFT_INSET + ThreadIndent.RAIL_STEP * depth)
}
