package social.tbone.ui.profile

import dev.meadowmark.components.MeadowmarkModalBottomSheet

import social.tbone.ui.meadowmark.MeadowmarkAwareSnackbarHost
import social.tbone.ui.meadowmark.MeadowmarkSocialViewport
import social.tbone.ui.meadowmark.meadowmarkSocialBackground
import dev.meadowmark.theme.Meadowmark
import dev.meadowmark.icons.JewelGarden
import dev.meadowmark.components.FlowerIcon

import social.tbone.ui.theme.feedPageBackground
import social.tbone.ui.theme.appBorder
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import dev.youniversal.theme.YouniversalTheme
import social.tbone.ui.theme.appBackground
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import social.tbone.nostr.DailyTokens
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.nostr.Nip19
import social.tbone.nostr.ProfileContent
import social.tbone.nostr.identity.Phrase
import social.tbone.tokens.IncomingSteakOffer
import social.tbone.tokens.OfferStatus
import social.tbone.tokens.ProfileSteakSummary
import social.tbone.ui.components.SteakIcon
import social.tbone.ui.components.UserAvatar
import social.tbone.ui.feed.ObservedNoteCard
import social.tbone.ui.media.LocalVideoQuality
import social.tbone.ui.media.VideoViewerDialog
import social.tbone.ui.onboarding.BonyButton
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType

@Composable
private fun EmptyTabLabel(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            social.tbone.ui.theme.HolidayEmptyDecoration()
            Text(text = text, style = BonyType.meta.copy(color = BonyColors.TextMute))
        }
    }
}

private val BANNER_HEIGHT = 80.dp
private val AVATAR_SIZE = 56.dp

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onVerifyClick: (pubkey: String) -> Unit = {},
    onThreadClick: (eventId: String) -> Unit = {},
    onProfileClick: (pubkey: String) -> Unit = {},
    onHashtagClick: (tag: String) -> Unit = {},
    onReplyClick: (Event) -> Unit = {},
    onQuoteClick: (Event) -> Unit = {},
    onEditProfile: () -> Unit = {},
    onSteakLeaderboardClick: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val rawProfile by viewModel.rawProfile.collectAsStateWithLifecycle()
    val localOverride by viewModel.localOverride.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val replyNotes by viewModel.replyNotes.collectAsStateWithLifecycle()
    val pinnedNotes by viewModel.pinnedNotes.collectAsStateWithLifecycle()
    val allNotes by viewModel.allNotes.collectAsStateWithLifecycle()
    val mediaItems by viewModel.mediaItems.collectAsStateWithLifecycle()
    val selectedTab by viewModel.tab.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isActiveUserProfile by viewModel.isActiveUserProfile.collectAsStateWithLifecycle()
    val isFollowing by viewModel.isFollowing.collectAsStateWithLifecycle()
    val isFollowLoading by viewModel.isFollowLoading.collectAsStateWithLifecycle()
    val isBlocked by viewModel.isBlocked.collectAsStateWithLifecycle()
    val isBlockLoading by viewModel.isBlockLoading.collectAsStateWithLifecycle()
    val followIsLocal by viewModel.followIsLocal.collectAsStateWithLifecycle()
    val blockIsLocal by viewModel.blockIsLocal.collectAsStateWithLifecycle()
    val activePubkey by viewModel.activePubkey.collectAsStateWithLifecycle()
    val mutualSteakReceipts by viewModel.mutualSteakReceipts.collectAsStateWithLifecycle()
    val steakSummary by viewModel.steakSummary.collectAsStateWithLifecycle()
    val steakCooldownUntil by viewModel.steakCooldownUntil.collectAsStateWithLifecycle()
    val isSendingSteak by viewModel.isSendingSteak.collectAsStateWithLifecycle()
    val incomingSteaks by viewModel.incomingSteaks.collectAsStateWithLifecycle()
    val unlistedSteakClaims by viewModel.unlistedSteakClaims.collectAsStateWithLifecycle()
    val allProfiles by viewModel.profiles.collectAsStateWithLifecycle()
    val identities by viewModel.nip05Identities.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(profile?.nip05Addresses) { viewModel.refreshIdentities() }
    val pubkey = viewModel.pubkey

    // Ticks every 30s while a cooldown or pending steak timer is active.
    val nowEpochSec by produceState(
        initialValue = System.currentTimeMillis() / 1000L,
        key1 = steakCooldownUntil,
        key2 = incomingSteaks.size,
    ) {
        while (true) {
            value = System.currentTimeMillis() / 1000L
            delay(30_000L)
        }
    }
    var showSteakSheet by remember { mutableStateOf(false) }
    var showSendSteakConfirm by remember { mutableStateOf(false) }
    var showLocalProfileMenu by remember(pubkey) { mutableStateOf(false) }
    var showNicknameEditor by remember(pubkey) { mutableStateOf(false) }
    var nicknameDraft by remember(pubkey) { mutableStateOf("") }
    val nickPicPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(viewModel::setLocalPicture)
    }

    // The steak shelf is the only surface on this screen that needs live steak
    // events, so the subscription is held only while the sheet is open.
    //
    // Keyed on the sheet's visibility and capturing the value *inside* the effect:
    // reading `showSteakSheet` from the onDispose lambda would observe the state
    // after it flipped and never release. openSteakSurface/closeSteakSurface are
    // reference-counted, so the extra 0-second effect on first composition is
    // harmless.
    androidx.compose.runtime.LaunchedEffect(showSteakSheet) {
        if (!showSteakSheet) return@LaunchedEffect
        viewModel.openSteakSurface()
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            viewModel.closeSteakSurface()
        }
    }

    val context = LocalContext.current
    // Which cards the current tab shows. NOTES is top-level notes, ALL adds
    // replies and reposts, REPLIES is replies only, and MEDIA is the gallery.
    // Pinned notes have no tab of their own any more: they are lifted to the top
    // of NOTES and ALL so they are seen without hunting for a separate tab.
    val tabNotes = when (selectedTab) {
        ProfileTab.NOTES -> notes
        ProfileTab.ALL -> allNotes
        ProfileTab.REPLIES -> replyNotes
        ProfileTab.MEDIA -> emptyList()
    }
    val visibleNotes = when (selectedTab) {
        ProfileTab.NOTES, ProfileTab.ALL -> viewModel.pinnedFirst(tabNotes, pinnedNotes)
        else -> tabNotes
    }
    val pinnedIds = remember(pinnedNotes) { pinnedNotes.map { it.id }.toSet() }
    val profileListState = rememberLazyListState()

    // Index of the tapped gallery image (null = viewer closed).
    var profileImage by remember(pubkey) { mutableStateOf<Pair<String, social.tbone.ai.ScanSurface>?>(null) }
    profileImage?.let { (url, surface) ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { profileImage = null }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            social.tbone.ui.media.ImageViewer(url = url, onClose = { profileImage = null }, authorPubkey = pubkey, scanSurface = surface)
        }
    }
    var galleryViewerIndex by remember { mutableStateOf<Int?>(null) }
    var videoViewerUrl by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val phrase6 = remember(pubkey) { Phrase.wordsFor(pubkey, 6) }
    val npub = remember(pubkey) { Nip19.hexToNpub(pubkey) }

    val quoteState = remember(viewModel) {
        social.tbone.ui.feed.QuoteState(
            onRetry = viewModel::retryQuote,
            unresolvedFlow = viewModel.unresolvedQuoteIds,
        )
    }

    MeadowmarkSocialViewport(
        modifier = Modifier.fillMaxSize(),
        motionSource = {
            val firstVisible = profileListState.layoutInfo.visibleItemsInfo.firstOrNull()
            profileListState.firstVisibleItemIndex to (firstVisible?.offset?.let { -it } ?: profileListState.firstVisibleItemScrollOffset)
        },
        itemPositionSource = { key ->
            profileListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
        },
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(meadowmarkSocialBackground(feedPageBackground())),
    ) {
        CompositionLocalProvider(
            social.tbone.ui.feed.LocalQuoteState provides quoteState,
        ) {
        LazyColumn(
            state = profileListState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                // ── Top bar ───────────────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(feedPageBackground())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "←",
                        style = BonyType.body.copy(color = BonyColors.TextMute),
                        modifier = Modifier.clickable { onBack() },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "profile",
                        style = BonyType.body.copy(color = BonyColors.Text),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "↗",
                        style = BonyType.body.copy(color = BonyColors.TextMute),
                        modifier = Modifier.clickable {
                            val shareText = buildString {
                                // Local aliases are display-only; shares keep the
                                // canonical kind-0 name and pubkey identity.
                                rawProfile?.bestName?.let { append("$it\n") }
                                append("nostr:$npub")
                            }
                            context.startActivity(Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                },
                                "Share profile",
                            ))
                        },
                    )
                    if (!isActiveUserProfile) {
                        Spacer(Modifier.width(2.dp))
                        IconButton(
                            onClick = { showLocalProfileMenu = true },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.matchParentSize()) {
                                    val triangle = Path().apply {
                                        moveTo(size.width * 0.50f, size.height * 0.10f)
                                        lineTo(size.width * 0.92f, size.height * 0.88f)
                                        lineTo(size.width * 0.08f, size.height * 0.88f)
                                        close()
                                    }
                                    drawPath(triangle, color = BonyColors.SurfaceAlt)
                                }
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Local profile options",
                                    tint = BonyColors.TextMute,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

                // ── Banner + Avatar ───────────────────────────────────────────
                // Youniversal: inset + rounded like the feed's cards so the
                // header speaks the same visual language as posts.
                val youniversalHeader = YouniversalTheme.enabled
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(BANNER_HEIGHT + AVATAR_SIZE / 2)
                        .then(if (youniversalHeader) Modifier.padding(horizontal = 8.dp) else Modifier),
                ) {
                    // Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(BANNER_HEIGHT)
                            .appBackground(if (Meadowmark.active) Meadowmark.colors.skyLow else BonyColors.SurfaceAlt, MaterialTheme.shapes.medium),
                    ) {
                        val bannerUrl = profile?.banner?.takeIf { it.isNotBlank() }
                        val bannerContext = LocalContext.current
                        val bannerFilter = social.tbone.settings.LocalContentFilter.current
                        val bannerAiKey = bannerFilter.aiFilterConfig.takeIf { bannerFilter.aiHasInstalledModel }
                        if (bannerUrl != null) {
                            val bannerRequest = remember(bannerUrl, pubkey, bannerAiKey) {
                                coil.request.ImageRequest.Builder(bannerContext)
                                    .data(bannerUrl)
                                    .diskCacheKey(social.tbone.cache.CacheKeyPolicy.mediaDiskKey(bannerUrl))
                                    .memoryCacheKey(social.tbone.cache.CacheKeyPolicy.mediaMemoryKey(bannerUrl, social.tbone.cache.CacheKeyPolicy.VARIANT_BANNER))
                                    .setParameter(social.tbone.ai.AiCoilParams.SURFACE, social.tbone.ai.ScanSurface.BANNER.name, memoryCacheKey = null)
                                    .setParameter(social.tbone.ai.AiCoilParams.AUTHOR_PUBKEY, pubkey, memoryCacheKey = null)
                                    .build()
                            }
                            coil.compose.SubcomposeAsyncImage(
                                model = bannerRequest,
                                contentDescription = "view banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clickable { profileImage = bannerUrl to social.tbone.ai.ScanSurface.BANNER },
                                error = {
                                    // Fall back cleanly to diagonal stripes if offline AI blocks an explicit banner.
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val stripeColor = BonyColors.Rule.copy(alpha = 0.8f)
                                        val pitch = 16.dp.toPx()
                                        clipRect {
                                            var off = -size.height
                                            while (off < size.width + size.height) {
                                                drawLine(
                                                    color = stripeColor,
                                                    start = Offset(off, 0f),
                                                    end = Offset(off + size.height, size.height),
                                                    strokeWidth = 8.dp.toPx(),
                                                )
                                                off += pitch
                                            }
                                        }
                                    }
                                },
                            )
                        } else {
                            // Diagonal stripe placeholder
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stripeColor = BonyColors.Rule.copy(alpha = 0.8f)
                                val pitch = 16.dp.toPx()
                                clipRect {
                                    var off = -size.height
                                    while (off < size.width + size.height) {
                                        drawLine(
                                            color = stripeColor,
                                            start = Offset(off, 0f),
                                            end = Offset(off + size.height, size.height),
                                            strokeWidth = 8.dp.toPx(),
                                        )
                                        off += pitch
                                    }
                                }
                            }
                        }
                    }

                    // Avatar — overlapping banner, with a light Jewel Garden wreath in Meadowmark.
                    if (Meadowmark.active) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = 10.dp)
                                .size(AVATAR_SIZE + 8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(1.dp, Meadowmark.colors.accent.copy(alpha = 0.58f), CircleShape),
                            )
                            FlowerIcon(JewelGarden.forgetMeNot, null, true, Modifier.align(Alignment.TopStart), 12.dp)
                            FlowerIcon(JewelGarden.buttercup, null, true, Modifier.align(Alignment.TopEnd), 12.dp)
                            FlowerIcon(JewelGarden.beeBalm, null, true, Modifier.align(Alignment.BottomStart), 12.dp)
                            FlowerIcon(JewelGarden.daisy, null, true, Modifier.align(Alignment.BottomEnd), 12.dp)
                            UserAvatar(
                                pubkeyHex = pubkey,
                                profile = profile,
                                size = AVATAR_SIZE,
                                modifier = Modifier.align(Alignment.Center).clickable(
                                    enabled = !profile?.picture.isNullOrBlank(),
                                ) { profile?.picture?.let { profileImage = it to social.tbone.ai.ScanSurface.AVATAR } },
                            )
                        }
                    } else {
                        UserAvatar(
                            pubkeyHex = pubkey,
                            profile = profile,
                            size = AVATAR_SIZE,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = 14.dp)
                                .clickable(enabled = !profile?.picture.isNullOrBlank()) { profile?.picture?.let { profileImage = it to social.tbone.ai.ScanSurface.AVATAR } },
                        )
                    }
                }

                // ── Profile info ──────────────────────────────────────────────
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    val name = profile?.bestName
                    if (name != null) {
                        Text(name, style = BonyType.title.copy(color = BonyColors.Text))
                        Spacer(Modifier.height(2.dp))
                    }

                    identities.forEach { identity ->
                        Text(
                            text = (if (identity.verified) "✓ " else "") + identity.address,
                            style = BonyType.meta.copy(color = if (identity.verified) BonyColors.Accent else BonyColors.TextMute),
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    // Fingerprint pill
                    Box(
                        modifier = Modifier
                            .appBorder(1.dp, BonyColors.Rule)
                            .background(BonyColors.SurfaceAlt)
                            .clickable { onVerifyClick(pubkey) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Column {
                            if (Meadowmark.active) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                ) {
                                    listOf(Meadowmark.colors.stone, Meadowmark.colors.stoneMid, Meadowmark.colors.stoneDeep).forEachIndexed { index, stone ->
                                        Box(
                                            modifier = Modifier
                                                .size(width = (18 + index * 3).dp, height = 7.dp)
                                                .background(stone.copy(alpha = 0.88f), RoundedCornerShape(50)),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "FINGERPRINT ↗",
                                style = BonyType.caption.copy(color = BonyColors.TextMute),
                            )
                            Spacer(Modifier.height(4.dp))
                            // Row 1: words 0-2
                            Row {
                                phrase6.take(3).forEachIndexed { i, word ->
                                    if (i > 0) {
                                        Text(" · ", style = BonyType.body.copy(color = BonyColors.TextMute))
                                    }
                                    Text(word, style = BonyType.body.copy(color = BonyColors.Text))
                                }
                            }
                            // Row 2: words 3-5
                            Row {
                                phrase6.drop(3).forEachIndexed { i, word ->
                                    if (i > 0) {
                                        Text(" · ", style = BonyType.body.copy(color = BonyColors.TextMute))
                                    }
                                    Text(word, style = BonyType.body.copy(color = BonyColors.Text))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "tap to verify · 66 bits",
                        style = BonyType.caption.copy(color = BonyColors.TextMute),
                    )

                    if (!profile?.about.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        // NoteBodyText, not plain Text: a bio full of http(s)
                        // URLs must open them on tap. Plain Text swallowed
                        // every link tap here, which read as "links never
                        // open" when a profile was where the user always tried.
                        social.tbone.ui.feed.NoteBodyText(
                            content = profile?.about ?: "",
                            style = BonyType.body.copy(color = BonyColors.TextDim),
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // ── Profile Steaks badge chip (NIP-XX) ────────────────────
                    val pendingClaimableCount = remember(incomingSteaks, nowEpochSec, isActiveUserProfile) {
                        if (!isActiveUserProfile) 0
                        else incomingSteaks.count { it.statusAt(nowEpochSec) == OfferStatus.CLAIMABLE }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .appBorder(1.dp, if (pendingClaimableCount > 0) BonyColors.Accent else BonyColors.Rule)
                            .background(BonyColors.SurfaceAlt)
                            .clickable { showSteakSheet = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        SteakIcon(size = 20.dp, contentDescription = "Steaks")
                        Spacer(Modifier.width(8.dp))
                        val steakCount = steakSummary.count
                        Text(
                            text = "$steakCount ${if (steakCount == 1) "steak" else "steaks"}",
                            style = BonyType.body.copy(color = BonyColors.Text),
                        )
                        val streak = activePubkey?.let { social.tbone.tokens.SteakStreaks.days(it, pubkey, mutualSteakReceipts, nowEpochSec) } ?: 0
                        if (streak >= 2) {
                            Spacer(Modifier.width(8.dp))
                            Text("↔ $streak d", style = BonyType.tag.copy(color = BonyColors.Accent),
                                modifier = Modifier.appBorder(1.dp, BonyColors.AccentDim).padding(horizontal = 5.dp, vertical = 3.dp)
                                    .semantics { contentDescription = "$streak day mutual steak streak; UTC acceptance days" })
                        }
                        if (steakSummary.isLoading) {
                            Spacer(Modifier.width(8.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                color = BonyColors.Accent,
                                strokeWidth = 1.dp,
                            )
                        } else if (pendingClaimableCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "· $pendingClaimableCount to claim",
                                style = BonyType.caption.copy(color = BonyColors.Accent),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "↗",
                            style = BonyType.caption.copy(color = BonyColors.TextMute),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Own profile: edit picture / banner.
                    if (isActiveUserProfile) {
                        BonyButton(
                            label = "✎ EDIT PROFILE",
                            primary = false,
                            onClick = onEditProfile,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    if (!isActiveUserProfile) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isFollowLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = BonyColors.Accent,
                                    strokeWidth = 1.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            BonyButton(
                                label = if (isFollowing) "UNFOLLOW" else "+ FOLLOW",
                                primary = !isFollowing,
                                enabled = !isFollowLoading,
                                onClick = if (isFollowing) viewModel::unfollow else viewModel::follow,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                minHeight = 28.dp,
                                shape = MaterialTheme.shapes.small,
                            )
                            Spacer(Modifier.width(8.dp))
                            BonyButton(
                                label = if (isBlocked) "UNMUTE" else "MUTE",
                                primary = false,
                                enabled = !isBlockLoading,
                                onClick = viewModel::toggleBlock,
                                modifier = Modifier.weight(0.7f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                minHeight = 28.dp,
                                shape = MaterialTheme.shapes.small,
                            )
                            Spacer(Modifier.width(8.dp))
                            BonyButton(
                                label = "↗ SHARE",
                                primary = false,
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("nostr:$npub"))
                                        .addCategory(Intent.CATEGORY_BROWSABLE)
                                    val others = context.packageManager
                                        .queryIntentActivities(intent, 0)
                                        .filter { it.activityInfo.packageName != context.packageName }
                                    if (others.size == 1) {
                                        context.startActivity(intent.setPackage(others.first().activityInfo.packageName))
                                    } else if (others.size > 1) {
                                        val bonyComponent = ComponentName(
                                            context.packageName,
                                            "${context.packageName}.MainActivity",
                                        )
                                        context.startActivity(
                                            Intent.createChooser(intent, "Open with").apply {
                                                putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(bonyComponent))
                                            }
                                        )
                                    } else {
                                        scope.launch { snackbarHostState.showSnackbar("No DM app found") }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                minHeight = 28.dp,
                                shape = MaterialTheme.shapes.small,
                            )
                        }
                        if (followIsLocal || blockIsLocal) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = when {
                                    followIsLocal && blockIsLocal -> "offline lists on · follow and mute stay on this device only"
                                    followIsLocal -> "offline follow list on · follow stays on this device only"
                                    else -> "offline mute list on · mute stays on this device only"
                                },
                                style = BonyType.caption.copy(color = BonyColors.TextMute),
                            )
                        }

                        // ── Send daily Steak button (profile-only entry point) ──
                        Spacer(Modifier.height(8.dp))
                        val cooldownRemaining = (steakCooldownUntil - nowEpochSec).coerceAtLeast(0L)
                        val canSendSteak = !isSendingSteak && cooldownRemaining <= 0L
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appBorder(1.dp, if (canSendSteak) BonyColors.Accent else BonyColors.Rule)
                                .background(if (canSendSteak) BonyColors.Surface else BonyColors.SurfaceAlt)
                                .then(
                                    if (canSendSteak) Modifier.clickable { showSendSteakConfirm = true }
                                    else Modifier,
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            if (isSendingSteak) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = BonyColors.Accent,
                                    strokeWidth = 1.5.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "SIZZLING STEAK…",
                                    style = BonyType.tag.copy(color = BonyColors.Accent),
                                )
                            } else {
                                SteakIcon(
                                    size = 18.dp,
                                    dimmed = !canSendSteak,
                                    contentDescription = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (cooldownRemaining > 0L) {
                                        "SENT · NEXT IN ${DailyTokens.formatRemainingDuration(cooldownRemaining).uppercase()}"
                                    } else {
                                        "SEND STEAK"
                                    },
                                    style = BonyType.tag.copy(
                                        color = if (canSendSteak) BonyColors.Accent else BonyColors.TextMute,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(if (Meadowmark.active) Meadowmark.colors.rule else BonyColors.Rule))

                // ── Note tab header ───────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (Meadowmark.active) Color.Transparent else BonyColors.Surface)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    ProfileTab.entries.forEachIndexed { index, tab ->
                        if (index > 0) Spacer(Modifier.width(20.dp))
                        val isSelected = tab == selectedTab
                        if (Meadowmark.active) {
                            val flower = when (index % 5) {
                                0 -> JewelGarden.forgetMeNot
                                1 -> JewelGarden.morningGlory
                                2 -> JewelGarden.beeBalm
                                3 -> JewelGarden.dandelion
                                else -> JewelGarden.buttercup
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) Meadowmark.colors.cloud.copy(alpha = 0.86f) else Color.Transparent)
                                    .clickable { viewModel.selectTab(tab) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FlowerIcon(flower, null, isSelected, size = 16.dp)
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = tab.label,
                                    style = BonyType.tag.copy(color = if (isSelected) Meadowmark.colors.accent else BonyColors.TextMute),
                                )
                            }
                        } else {
                            Text(
                                text = tab.label,
                                style = BonyType.tag.copy(
                                    color = if (isSelected) BonyColors.Accent else BonyColors.TextMute,
                                ),
                                modifier = Modifier
                                    .clickable { viewModel.selectTab(tab) }
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(if (Meadowmark.active) Meadowmark.colors.rule else BonyColors.Rule))
            }

            if (isLoading && visibleNotes.isEmpty() && mediaItems.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = BonyColors.Accent, strokeWidth = 1.dp)
                    }
                }
            }

            // ── Media tab: five-wide gallery ──────────────────────────────────
            if (selectedTab == ProfileTab.MEDIA) {
                if (mediaItems.isEmpty()) {
                    if (!isLoading) {
                        item {
                            EmptyTabLabel("no media yet")
                        }
                    }
                } else {
                    // One lazy item per gallery row (5 pictures wide) so only the
                    // rows on screen are composed while flinging.
                    val rows = mediaItems.chunked(GALLERY_COLUMNS)
                    itemsIndexed(rows, key = { index, _ -> "media_row_$index" }) { rowIndex, row ->
                        ProfileGalleryRow(
                            items = row,
                            baseIndex = rowIndex * GALLERY_COLUMNS,
                            onMediaClick = { index ->
                                val item = mediaItems.getOrNull(index)
                                if (item?.isVideo == true) videoViewerUrl = item.url
                                else galleryViewerIndex = index
                            },
                        )
                    }
                }
            } else {
                if (visibleNotes.isEmpty() && !isLoading) {
                    item {
                        EmptyTabLabel(
                            if (selectedTab == ProfileTab.REPLIES) "no replies yet" else "no notes yet",
                        )
                    }
                }

                items(
                    items = visibleNotes,
                    key = { it.id },
                    contentType = { event ->
                        when (event.kind) {
                            EventKind.REPOST, EventKind.GENERIC_REPOST -> "repost"
                            EventKind.POLL -> "poll"
                            else -> "note"
                        }
                    },
                ) { event ->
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
                        fallbackAuthorProfile = profile.takeIf { event.pubkey == pubkey },
                        isPinned = event.id in pinnedIds,
                        onThreadClick = onThreadClick,
                        onProfileClick = onProfileClick,
                        onHashtagClick = onHashtagClick,
                        onReply = onReplyClick,
                        onBoost = viewModel::boost,
                        onQuote = onQuoteClick,
                        onLike = viewModel::react,
                        onPollVote = viewModel::voteOnPoll,
                    )
                }
            }
        }

        MeadowmarkAwareSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Full-screen swipeable gallery, opened from a thumbnail.
        galleryViewerIndex?.let { index ->
            ProfileGalleryViewer(
                items = mediaItems,
                startIndex = index,
                onClose = { galleryViewerIndex = null },
                onOpenNote = onThreadClick,
            )
        }
        videoViewerUrl?.let { url ->
            VideoViewerDialog(
                url = url,
                quality = LocalVideoQuality.current,
                onClose = { videoViewerUrl = null },
            )
        }
        if (showSendSteakConfirm) {
            val targetName = profile?.bestName ?: phrase6.take(2).joinToString("·")
            AlertDialog(
                onDismissRequest = { showSendSteakConfirm = false },
                containerColor = BonyColors.Surface,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SteakIcon(size = 26.dp, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Send a Steak?",
                            style = BonyType.title.copy(color = BonyColors.Text),
                        )
                    }
                },
                text = {
                    Text(
                        text = "Send a steak to $targetName. They have 24 hours to accept it for it to count on their profile. You can send 1 steak per person every 24 hours.",
                        style = BonyType.body.copy(color = BonyColors.TextDim),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showSendSteakConfirm = false
                            viewModel.sendSteak()
                        },
                    ) {
                        Text("SEND STEAK", style = BonyType.tag.copy(color = BonyColors.Accent))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSendSteakConfirm = false }) {
                        Text("CANCEL", style = BonyType.tag.copy(color = BonyColors.TextMute))
                    }
                },
            )
        }
        if (showSteakSheet) {
            ProfileSteakShelfSheet(
                summary = steakSummary,
                profiles = allProfiles,
                isOwnProfile = isActiveUserProfile,
                incomingSteaks = incomingSteaks,
                unlistedClaims = unlistedSteakClaims,
                nowEpochSec = nowEpochSec,
                onClaimSteak = viewModel::claimSteak,
                onSyncShelf = viewModel::syncSteakShelf,
                onRefresh = viewModel::refreshSteaks,
                onOpenProfile = { pk ->
                    showSteakSheet = false
                    if (pk != pubkey) onProfileClick(pk)
                },
                onOpenLeaderboard = {
                    showSteakSheet = false
                    onSteakLeaderboardClick()
                },
                onDismiss = { showSteakSheet = false },
            )
        }

        if (showLocalProfileMenu) {
            AlertDialog(
                onDismissRequest = { showLocalProfileMenu = false },
                containerColor = BonyColors.Surface,
                title = { Text("Local profile options", style = BonyType.title.copy(color = BonyColors.Text)) },
                text = {
                    Column {
                        Text(
                            text = "Private to this account and device. Nicknames and NickPic are never uploaded, signed, or published.",
                            style = BonyType.body.copy(color = BonyColors.TextDim),
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = {
                            showLocalProfileMenu = false
                            nicknameDraft = localOverride?.nickname ?: rawProfile?.bestName.orEmpty()
                            showNicknameEditor = true
                        }) {
                            Text("Edit Nickname", style = BonyType.body.copy(color = BonyColors.Accent))
                        }
                        TextButton(onClick = {
                            showLocalProfileMenu = false
                            nickPicPicker.launch("image/*")
                        }) {
                            Text("Edit NickPic", style = BonyType.body.copy(color = BonyColors.Accent))
                        }
                        if (localOverride != null) {
                            TextButton(onClick = {
                                showLocalProfileMenu = false
                                viewModel.resetLocalOverrides()
                            }) {
                                Text("Reset local overrides", style = BonyType.body.copy(color = BonyColors.TextMute))
                            }
                        }
                        Text(
                            text = buildString {
                                append("Nickname: ")
                                append(localOverride?.nickname ?: rawProfile?.bestName ?: "not set")
                                append("  ·  NickPic: ")
                                append(if (localOverride?.picturePath != null) "custom" else "published")
                            },
                            style = BonyType.caption.copy(color = BonyColors.TextMute),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLocalProfileMenu = false }) { Text("CLOSE") }
                },
            )
        }
        if (showNicknameEditor) {
            AlertDialog(
                onDismissRequest = { showNicknameEditor = false },
                containerColor = BonyColors.Surface,
                title = { Text("Edit local nickname", style = BonyType.title.copy(color = BonyColors.Text)) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = nicknameDraft,
                            onValueChange = { nicknameDraft = it },
                            label = { Text("Nickname") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Leave blank to use the published name. This changes only your local display.",
                            style = BonyType.caption.copy(color = BonyColors.TextMute),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.setLocalNickname(nicknameDraft)
                        showNicknameEditor = false
                    }) { Text("SAVE LOCALLY") }
                },
                dismissButton = {
                    TextButton(onClick = { showNicknameEditor = false }) { Text("CANCEL") }
                },
            )
        }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSteakShelfSheet(
    summary: ProfileSteakSummary,
    profiles: Map<String, ProfileContent>,
    isOwnProfile: Boolean,
    incomingSteaks: List<IncomingSteakOffer>,
    unlistedClaims: Int,
    nowEpochSec: Long,
    onClaimSteak: (Event) -> Unit,
    onSyncShelf: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenLeaderboard: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pending = remember(incomingSteaks, nowEpochSec, isOwnProfile) {
        if (!isOwnProfile) emptyList()
        else incomingSteaks.filter {
            val st = it.statusAt(nowEpochSec)
            st == OfferStatus.CLAIMABLE || st == OfferStatus.CLAIMING
        }
    }

    MeadowmarkModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SteakIcon(size = 32.dp, contentDescription = "Steaks")
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${summary.count} verified ${if (summary.count == 1) "steak" else "steaks"}",
                        style = BonyType.title.copy(color = BonyColors.Text),
                    )
                    Text(
                        text = "NIP-XX · 16-bit PoW · 24h claim window",
                        style = BonyType.caption.copy(color = BonyColors.TextMute),
                    )
                }
                Text(
                    text = if (summary.isLoading) "…" else "↻",
                    style = BonyType.body.copy(color = BonyColors.Accent),
                    modifier = Modifier
                        .clickable(enabled = !summary.isLoading, onClick = onRefresh)
                        .padding(8.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
            BonyButton(
                label = "STEAK LEADERBOARD →",
                primary = true,
                onClick = onOpenLeaderboard,
                modifier = Modifier.fillMaxWidth(),
            )

            if (isOwnProfile && unlistedClaims > 0) {
                Spacer(Modifier.height(8.dp))
                BonyButton(
                    label = "SYNC $unlistedClaims CLAIMED STEAK${if (unlistedClaims == 1) "" else "S"} TO PROFILE",
                    primary = false,
                    onClick = onSyncShelf,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (pending.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "FRESH STEAKS TO CLAIM",
                    style = BonyType.caption.copy(color = BonyColors.Accent),
                )
                Spacer(Modifier.height(6.dp))
                pending.forEach { item ->
                    val senderProfile = profiles[item.offer.senderPubkey]
                    val senderName = senderProfile?.bestName
                        ?: Phrase.wordsFor(item.offer.senderPubkey, 2).joinToString("·")
                    val remaining = item.remainingSecondsAt(nowEpochSec)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(
                            pubkeyHex = item.offer.senderPubkey,
                            profile = senderProfile,
                            size = 30.dp,
                            modifier = Modifier.clickable { onOpenProfile(item.offer.senderPubkey) },
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = senderName,
                                style = BonyType.body.copy(color = BonyColors.Text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "expires in ${DailyTokens.formatRemainingDuration(remaining)}",
                                style = BonyType.caption.copy(color = BonyColors.TextMute),
                            )
                        }
                        if (item.claiming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = BonyColors.Accent,
                                strokeWidth = 1.5.dp,
                            )
                        } else {
                            Text(
                                text = "ACCEPT",
                                style = BonyType.tag.copy(color = BonyColors.Bg),
                                modifier = Modifier
                                    .background(BonyColors.Accent)
                                    .clickable { onClaimSteak(item.offer.event) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = BonyColors.Rule)
            Spacer(Modifier.height(10.dp))

            if (summary.receipts.isEmpty()) {
                Text(
                    text = if (summary.isLoading) "verifying profile steaks…" else "no verified steaks yet",
                    style = BonyType.meta.copy(color = BonyColors.TextMute),
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                Text(
                    text = "ACCEPTED STEAKS",
                    style = BonyType.caption.copy(color = BonyColors.TextMute),
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                ) {
                    items(summary.receipts, key = { it.offerId }) { receipt ->
                        val senderProfile = profiles[receipt.senderPubkey]
                        val senderName = senderProfile?.bestName
                            ?: Phrase.wordsFor(receipt.senderPubkey, 2).joinToString("·")
                        val claimedDate = remember(receipt.claimedAt) {
                            java.time.Instant.ofEpochSecond(receipt.claimedAt)
                                .atZone(java.time.ZoneId.systemDefault())
                                .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy"))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProfile(receipt.senderPubkey) }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SteakIcon(size = 18.dp, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            UserAvatar(
                                pubkeyHex = receipt.senderPubkey,
                                profile = senderProfile,
                                size = 28.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = senderName,
                                    style = BonyType.bodyDim.copy(color = BonyColors.Text),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "accepted $claimedDate",
                                    style = BonyType.caption.copy(color = BonyColors.TextMute),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
