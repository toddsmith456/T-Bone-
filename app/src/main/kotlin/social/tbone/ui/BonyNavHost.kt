package social.tbone.ui

import social.tbone.settings.search.settingsDestination
import dev.meadowmark.material.birchIvyRoom
import social.tbone.settings.search.settingsSearchDestination
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import dev.youniversal.theme.YouniversalMotion
import dev.youniversal.theme.YouniversalTheme
import social.tbone.ui.theme.youniversalNavMotion
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import social.tbone.ui.meadowmark.MEADOWMARK_DOCK_CLEARANCE_DP
import androidx.navigation.navArgument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import social.tbone.account.AccountRepository
import social.tbone.account.AccountStartupStatus
import social.tbone.notifications.DeepLinkHandler
import social.tbone.notifications.PendingNavigation
import social.tbone.security.AppLockManager
import social.tbone.ui.components.BonyBottomBar
import social.tbone.ui.components.LocalUiDeclutter
import social.tbone.ui.components.BottomTab
import social.tbone.ui.compose.ComposeScreen
import social.tbone.ui.lock.PinLockScreen
import social.tbone.ui.lock.PinSetupScreen
import social.tbone.ui.media.LocalAnimatedAvatars
import social.tbone.ui.media.LocalAvatarMode
import social.tbone.ui.media.LocalImageLoadMode
import social.tbone.ui.media.LocalVideoPlaybackMode
import social.tbone.ui.media.LocalVideoQuality
import social.tbone.ui.media.LocalVideoThumbnails
import social.tbone.ui.media.LocalMediaFitted
import social.tbone.ui.media.LocalMediaBackgroundPlayback
import social.tbone.ui.media.MediaSettingsViewModel
import social.tbone.ui.notifications.NotificationsScreen
import social.tbone.ui.notes.ChecklistEditorScreen
import social.tbone.ui.notes.NoteEditorScreen
import social.tbone.ui.notes.NotesInfoScreen
import social.tbone.ui.notes.FolderContentsScreen
import social.tbone.ui.notes.NotesScreen
import social.tbone.ui.toolbox.ToolboxScreen
import social.tbone.ui.toolbox.UpdateCenterScreen
import social.tbone.ui.toolbox.ToolboxSettingsScreen
import social.tbone.ui.toolbox.VoiceRecorderScreen
import social.tbone.ui.toolbox.WalletToolScreen
import social.tbone.ui.toolbox.calendar.CalendarEventEditorScreen
import social.tbone.ui.toolbox.calendar.CalendarScreen
import social.tbone.ui.toolbox.geohash.GeohashChannelScreen
import social.tbone.ui.toolbox.geohash.GeohashChatScreen
import social.tbone.ui.feed.FeedScreen
import social.tbone.toolbox.feeds.FeedViewerScreen
import social.tbone.ui.home.HomeFeedsScreen
import social.tbone.ui.bookmarks.BookmarksScreen
import social.tbone.ui.audio.AudioPlayerScreen
import social.tbone.ui.hashtag.HashtagFeedScreen
import social.tbone.ui.onboarding.OnboardingScreen
import social.tbone.ui.profile.ProfileScreen
import social.tbone.ui.profile.VerifyIdentityScreen
import social.tbone.ui.search.SearchScreen
import social.tbone.ui.settings.AccountManagementScreen
import social.tbone.ui.settings.RelayManagementScreen
import social.tbone.ui.settings.ContentFiltersScreen
import social.tbone.ui.settings.BlossomSettingsScreen
import social.tbone.ui.settings.OfflineListScreen
import social.tbone.ui.lists.FollowListsScreen
import social.tbone.ui.settings.ScreenTimeSettingsScreen
import social.tbone.ui.settings.SettingsScreen
import social.tbone.ui.profile.ProfileEditScreen
import social.tbone.ui.thread.ThreadScreen
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.ThemeViewModel
import javax.inject.Inject

private const val ROUTE_ONBOARDING        = "onboarding"
private const val ROUTE_FEED              = "feed"
private const val ROUTE_THREAD            = "thread/{eventId}"
private const val ROUTE_COMPOSE           = "compose?replyToId={replyToId}&quoteToId={quoteToId}&quoteFolderId={quoteFolderId}&draft={draft}&audioPath={audioPath}"
private const val ROUTE_SETTINGS          = "settings?q={q}"
private const val ROUTE_HOME_FEEDS        = "home_feeds"
private const val ROUTE_FEED_VIEWER       = "feed_viewer"
private const val ROUTE_CONTENT_FILTERS   = "content_filters?q={q}"
private const val ROUTE_BLOSSOM           = "blossom_settings?q={q}"
private const val ROUTE_OFFLINE_LIST      = "offline_list/{type}"
private const val ROUTE_FOLLOW_LISTS        = "follow_lists"
private const val ROUTE_SCREEN_TIME       = "screen_time_settings?q={q}"
private const val ROUTE_PROFILE_EDIT      = "profile_edit"
private const val ROUTE_PROFILE           = "profile/{pubkey}"
private const val ROUTE_VERIFY_IDENTITY   = "verify/{pubkey}"
private const val ROUTE_ADD_ACCOUNT       = "add_account"
private const val ROUTE_ACCOUNT_MANAGEMENT = "account_management?q={q}"
private const val ROUTE_RELAY_MANAGEMENT  = "relay_management?q={q}"
private const val ROUTE_NOTIFICATIONS     = "notifications"
private const val ROUTE_NOTES              = "notes"
private const val ROUTE_BOOKMARKS          = "bookmarks"
private const val ROUTE_BOOKMARK_FOLDER    = "bookmarks/{folderId}"
private const val ROUTE_NOTE_EDITOR        = "note_editor?id={id}&folder={folder}"
private const val ROUTE_CHECKLIST_EDITOR   = "checklist_editor?id={id}&folder={folder}"
private const val ROUTE_FOLDER             = "folder/{id}?name={name}"
private const val ROUTE_NOTES_INFO         = "notes_info"
private const val ROUTE_TOOLBOX            = "toolbox"
private const val ROUTE_AUDIO_PLAYER       = "audio_player?url={url}&poster={poster}&source={source}"
private const val ROUTE_STEAK_LEADERBOARD  = "steak_leaderboard"
private const val ROUTE_VOICE              = "voice"
private const val ROUTE_WALLET             = "wallet"
private const val ROUTE_UPDATE_CENTER      = "update_center"
private const val ROUTE_TOOLBOX_SETTINGS = "toolbox_settings"
private const val ROUTE_GEOHASH          = "geohash"
private const val ROUTE_GEOHASH_CHAT     = "geohash_chat?code={code}"
private const val ROUTE_CALENDAR         = "calendar"
private const val ROUTE_CALENDAR_EVENT   = "calendar_event?dateMillis={dateMillis}&id={id}"
private const val ROUTE_SEARCH            = "search?query={query}&autoOpen={autoOpen}"
private const val ROUTE_HASHTAG           = "hashtag/{tag}"
private const val ROUTE_PIN_SETUP         = "pin_setup?duress={duress}"

// ── Decoy Notepad routes ─────────────────────────────────────────────────────
private const val ROUTE_DECOY_NOTES            = "decoy_notes"
private const val ROUTE_DECOY_NOTE_EDITOR      = "decoy_note_editor?id={id}&folder={folder}"
private const val ROUTE_DECOY_CHECKLIST_EDITOR = "decoy_checklist_editor?id={id}&folder={folder}"
private const val ROUTE_DECOY_FOLDER           = "decoy_folder/{id}?name={name}"
private const val ROUTE_DECOY_NOTES_INFO       = "decoy_notes_info"

@Composable
fun BonyNavHost() {
    val context = LocalContext.current
    val viewModel: StartupViewModel = hiltViewModel()
    val lockViewModel: LockViewModel = hiltViewModel()
    val mediaSettings: MediaSettingsViewModel = hiltViewModel()
    val chromeSettings: ThemeViewModel = hiltViewModel()
    val stealthGate: StealthGateViewModel = hiltViewModel()
    val notepadFrontEnabled by stealthGate.notepadFrontEnabled.collectAsStateWithLifecycle()
    val decoyUnlocked by stealthGate.decoyUnlocked.collectAsStateWithLifecycle()
    val isStealthLocked = notepadFrontEnabled && !decoyUnlocked

    // Stealth: show only the decoy Notepad — no feed, no toolbox, no settings.
    if (isStealthLocked) {
        DecoyNavHost(onUnlock = { stealthGate.unlock() })
        return
    }
    val uiDeclutter by chromeSettings.uiDeclutterEnabled.collectAsStateWithLifecycle()
    val startupState by viewModel.startupState.collectAsStateWithLifecycle()
    val isLocked by lockViewModel.isLocked.collectAsStateWithLifecycle()
    val imageLoadMode by mediaSettings.imageLoadMode.collectAsStateWithLifecycle()
    val videoQuality by mediaSettings.videoQuality.collectAsStateWithLifecycle()
    val videoPlaybackMode by mediaSettings.videoPlaybackMode.collectAsStateWithLifecycle()
    val videoThumbnails by mediaSettings.videoThumbnails.collectAsStateWithLifecycle()
    val mediaBackgroundPlayback by mediaSettings.mediaBackgroundPlayback.collectAsStateWithLifecycle()
    val mediaFittedLayout by mediaSettings.mediaFittedLayout.collectAsStateWithLifecycle()
    val avatarMode by mediaSettings.avatarMode.collectAsStateWithLifecycle()
    val avatarAnimated by mediaSettings.avatarAnimated.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    LaunchedEffect(startupState, isLocked) {
        if (!isLocked && (startupState as? StartupState.Ready)?.hasAccount == true) {
            navController.currentBackStackEntryFlow.first()
            viewModel.pendingNavigation.collect { destination ->
                when (destination) {
                    is PendingNavigation.Thread -> navController.navigate("thread/${destination.eventId}")
                    is PendingNavigation.Profile -> navController.navigate("profile/${destination.pubkey}")
                }
            }
        }
    }
    LaunchedEffect(startupState) {
        if (startupState is StartupState.Ready && !(startupState as StartupState.Ready).hasAccount) {
            navController.navigate(ROUTE_ONBOARDING) { popUpTo(0) { inclusive = true } }
        }
    }

    // Locked: draw ONLY the lock screen — the app content is never composed,
    // so a returning user can never see a flash of the previous screen.
    if (isLocked) {
        PinLockScreen(onUnlocked = { lockViewModel.unlock() })
        return
    }

    when (startupState) {
        StartupState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BonyColors.Accent, strokeWidth = 1.dp)
            }
        }
        StartupState.AccountDataUnavailable -> AccountDataUnavailableScreen()
        is StartupState.Ready -> {
            val start = if ((startupState as StartupState.Ready).hasAccount) ROUTE_FEED else ROUTE_ONBOARDING

            CompositionLocalProvider(
                LocalUiDeclutter provides uiDeclutter,
                social.tbone.ui.media.LocalOpenAudioPlayer provides { url, poster, source -> navController.navigate("audio_player?url=" + Uri.encode(url) + "&poster=" + Uri.encode(poster.orEmpty()) + "&source=" + Uri.encode(source.orEmpty())) },
                LocalImageLoadMode provides imageLoadMode,
                LocalVideoQuality provides videoQuality,
                LocalVideoPlaybackMode provides videoPlaybackMode,
                LocalVideoThumbnails provides videoThumbnails,
                LocalMediaBackgroundPlayback provides mediaBackgroundPlayback,
                LocalMediaFitted provides mediaFittedLayout,
                LocalAvatarMode provides avatarMode,
                LocalAnimatedAvatars provides avatarAnimated,
            ) {
                // Youniversal: snappy 12% slide + fade through YouniversalMotion.
                // Classic reproduces the library defaults byte-for-byte
                // (700ms fade in/out; pop transitions mirror their pair).
                val navMotion = youniversalNavMotion(YouniversalTheme.enabled)
                val enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition) =
                    if (navMotion == null) {
                        { fadeIn(animationSpec = tween(700)) }
                    } else {
                        val m = navMotion
                        {
                            slideInHorizontally(
                                animationSpec = tween(m.durationMs, easing = YouniversalMotion.EaseDecelerate),
                            ) { full -> (full * m.slideFraction).toInt() } + fadeIn(tween(m.durationMs))
                        }
                    }
                val exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition) =
                    if (navMotion == null) {
                        { fadeOut(animationSpec = tween(700)) }
                    } else {
                        val m = navMotion
                        { fadeOut(tween((m.durationMs * 3 / 4).toInt())) }
                    }
                val popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition) =
                    if (navMotion == null) {
                        { fadeIn(animationSpec = tween(700)) }
                    } else {
                        val m = navMotion
                        {
                            slideInHorizontally(
                                animationSpec = tween(m.durationMs, easing = YouniversalMotion.EaseDecelerate),
                            ) { full -> (-full * m.slideFraction).toInt() } + fadeIn(tween(m.durationMs))
                        }
                    }
                val popExitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition) =
                    if (navMotion == null) {
                        { fadeOut(animationSpec = tween(700)) }
                    } else {
                        val m = navMotion
                        {
                            slideOutHorizontally(
                                animationSpec = tween(m.durationMs, easing = YouniversalMotion.EaseAccelerate),
                            ) { full -> (full * m.slideFraction).toInt() } + fadeOut(tween(m.durationMs))
                        }
                    }
                Box(Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = start,
                    enterTransition = enterTransition,
                    exitTransition = exitTransition,
                    popEnterTransition = popEnterTransition,
                    popExitTransition = popExitTransition,
                ) {
                    composable(ROUTE_ONBOARDING) {
                        OnboardingScreen(
                            onAccountAdded = {
                                navController.navigate(ROUTE_FEED) {
                                    popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable(ROUTE_FEED) {
                        val seasonalAccess = social.tbone.ui.theme.LocalSeasonalThemeAccess.current
                        val christmasYear = social.tbone.ui.theme.SeasonalThemeSchedule.christmasSeasonYear(seasonalAccess.localDate)
                        when {
                            christmasYear != null -> social.tbone.ui.settings.ChristmasWelcome(
                                promptYear = christmasYear,
                                onChoose = { navController.navigate("settings?q=christmas") },
                            )
                            seasonalAccess.localDate >= social.tbone.ui.theme.SeasonalThemeSchedule.meadowmarkUnlockDate ->
                                social.tbone.ui.settings.MeadowmarkWelcome()
                        }
                        FeedScreen(
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onComposeClick = { navController.navigate("compose") },
                            onSettingsClick = { navController.navigate("settings") },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onHashtagClick = { tag -> navController.navigate("hashtag/" + Uri.encode(tag)) },
                            onRelayManagementClick = { navController.navigate(settingsDestination(ROUTE_RELAY_MANAGEMENT)) },
                            onSearchClick = { navController.navigate("search?query=&autoOpen=false") },
                            onNotificationsClick = { navController.switchToTab(BottomTab.NOTIF) },
                            onToolboxClick = { navController.switchToTab(BottomTab.TOOLS) },
                            onOpenGeohash = { code ->
                                navController.navigate("geohash_chat?code=" + Uri.encode(code))
                            },
                            onReplyClick = { event -> navController.navigate("compose?replyToId=${event.id}") },
                            onQuoteClick = { event -> navController.navigate("compose?quoteToId=${event.id}") },
                        )
                    }
                composable(ROUTE_TOOLBOX) {
                    // Bottom bar stays visible here, exactly as on the home tab.
                    WithBottomBar(current = BottomTab.TOOLS, navController = navController) {
                        ToolboxScreen(
                            onBack = { navController.switchToTab(BottomTab.HOME) },
                            onNotes = { navController.navigate(ROUTE_NOTES) },
                            onBookmarks = { navController.navigate(ROUTE_BOOKMARKS) },
                            onAudioPlayer = { navController.navigate("audio_player") },
                            onVoiceRecorder = { navController.navigate(ROUTE_VOICE) },
                            onGeohashChannels = { navController.navigate(ROUTE_GEOHASH) },
                            onCalendar = { navController.navigate(ROUTE_CALENDAR) },
                            onWallet = { navController.navigate(ROUTE_WALLET) },
                            onUpdateCenter = { navController.navigate(ROUTE_UPDATE_CENTER) },
                            onFollowLists = { navController.navigate(ROUTE_FOLLOW_LISTS) },
                            onToolboxSettings = { navController.navigate(ROUTE_TOOLBOX_SETTINGS) },
                            onFeedViewer = { navController.navigate(ROUTE_FEED_VIEWER) },
                            onSteakLeaderboard = { navController.navigate(ROUTE_STEAK_LEADERBOARD) },
                        )
                    }
                }
                composable(ROUTE_STEAK_LEADERBOARD) {
                    social.tbone.ui.tokens.SteakLeaderboardScreen(
                        onBack = { navController.popBackStack() },
                        onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                    )
                }
                composable(ROUTE_AUDIO_PLAYER, arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "" }, navArgument("poster") { type = NavType.StringType; defaultValue = "" }, navArgument("source") { type = NavType.StringType; defaultValue = "" })) { entry ->
                        AudioPlayerScreen(
                            initialUrl = entry.arguments?.getString("url").orEmpty(),
                            initialPoster = entry.arguments?.getString("poster").orEmpty(),
                            initialEventId = entry.arguments?.getString("source").orEmpty(),
                            onBack = { navController.popBackStack() },
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                        )
                }
                composable(ROUTE_BOOKMARKS) {
                    WithBottomBar(current = BottomTab.TOOLS, navController = navController) {
                        BookmarksScreen(
                            onBack = { navController.popBackStack() },
                            onOpenFolder = { id -> navController.navigate("bookmarks/${Uri.encode(id)}") },
                            onOpenEventSearch = { nevent ->
                                navController.navigate("search?query=${Uri.encode("nostr:$nevent")}&autoOpen=true")
                            },
                            onQuoteFolder = { id -> navController.navigate("compose?quoteFolderId=${Uri.encode(id)}") },
                        )
                    }
                }
                composable(
                    ROUTE_BOOKMARK_FOLDER,
                    arguments = listOf(navArgument("folderId") { type = NavType.StringType }),
                ) { entry ->
                    val folderId = entry.arguments?.getString("folderId") ?: ""
                    WithBottomBar(current = BottomTab.TOOLS, navController = navController) {
                        BookmarksScreen(
                            folderId = folderId,
                            onBack = { navController.popBackStack() },
                            onOpenFolder = { id -> navController.navigate("bookmarks/${Uri.encode(id)}") },
                            onOpenEventSearch = { nevent ->
                                navController.navigate("search?query=${Uri.encode("nostr:$nevent")}&autoOpen=true")
                            },
                            onQuoteFolder = { id -> navController.navigate("compose?quoteFolderId=${Uri.encode(id)}") },
                        )
                    }
                }
                composable(ROUTE_TOOLBOX_SETTINGS) {
                    ToolboxSettingsScreen(onBack = { navController.popBackStack() })
                }
                // Temporary saved-back-stack compatibility only: neither route
                // contains or launches the retired feature.
                composable("webxdc") {
                    LaunchedEffect(Unit) {
                        if (!navController.popBackStack(ROUTE_TOOLBOX, false)) navController.navigate(ROUTE_TOOLBOX)
                    }
                }
                composable("webxdc_player/{appId}", arguments = listOf(navArgument("appId") { type = NavType.StringType })) {
                    LaunchedEffect(Unit) {
                        if (!navController.popBackStack(ROUTE_TOOLBOX, false)) navController.navigate(ROUTE_TOOLBOX)
                    }
                }
                composable(ROUTE_WALLET) {
                    // Keep the shared navigation bar over the wallet screen;
                    // Meadowmark applies its insets and frosted backdrop in the adapter.
                    WithBottomBar(current = BottomTab.TOOLS, navController = navController) {
                        WalletToolScreen(onBack = { navController.popBackStack() })
                    }
                }
                composable(ROUTE_UPDATE_CENTER) {
                    WithBottomBar(current = BottomTab.TOOLS, navController = navController) {
                        UpdateCenterScreen(onBack = { navController.popBackStack() })
                    }
                }
                composable(ROUTE_GEOHASH) {
                    GeohashChannelScreen(
                        onBack = { navController.popBackStack() },
                        onOpenChannel = { code ->
                            navController.navigate("geohash_chat?code=" + Uri.encode(code))
                        },
                    )
                }
                composable(
                    ROUTE_GEOHASH_CHAT,
                    arguments = listOf(navArgument("code") { type = NavType.StringType; defaultValue = "" }),
                ) { entry ->
                    val code = entry.arguments?.getString("code") ?: ""
                    GeohashChatScreen(
                        code = code,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(ROUTE_CALENDAR) {
                    CalendarScreen(
                        onBack = { navController.popBackStack() },
                        onNewEvent = { dateMillis ->
                            navController.navigate("calendar_event?dateMillis=$dateMillis&id=")
                        },
                        onEditEvent = { id ->
                            navController.navigate("calendar_event?dateMillis=-1&id=" + Uri.encode(id))
                        },
                    )
                }
                composable(
                    ROUTE_CALENDAR_EVENT,
                    arguments = listOf(
                        navArgument("dateMillis") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("id") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val dateMillis = entry.arguments?.getLong("dateMillis") ?: -1L
                    CalendarEventEditorScreen(
                        id = id,
                        dateMillis = dateMillis,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(ROUTE_NOTES) {
                    NotesScreen(
                        onBack = { navController.popBackStack() },
                        onNewNote = { navController.navigate("note_editor?id=") },
                        onOpenNote = { id -> navController.navigate("note_editor?id=" + Uri.encode(id)) },
                        onNewChecklist = { navController.navigate("checklist_editor?id=&folder=") },
                        onOpenChecklist = { id -> navController.navigate("checklist_editor?id=" + Uri.encode(id) + "&folder=") },
                        onOpenFolder = { folderId, name ->
                            navController.navigate(
                                "folder/" + Uri.encode(folderId) + "?name=" + Uri.encode(name),
                            )
                        },
                        onInfo = { navController.navigate(ROUTE_NOTES_INFO) },
                        onShare = { text ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share note"))
                        },
                        onPublish = { text ->
                            navController.navigate("compose?draft=" + Uri.encode(text))
                        },
                    )
                }
                composable(
                    ROUTE_NOTE_EDITOR,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType; defaultValue = "" },
                        navArgument("folder") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val folder = entry.arguments?.getString("folder")?.takeIf { it.isNotBlank() }
                    NoteEditorScreen(
                        id = id,
                        folderId = folder,
                        onBack = { navController.popBackStack() },
                        onShare = { text ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share note"))
                        },
                        onPublish = { text ->
                            navController.navigate("compose?draft=" + Uri.encode(text))
                        },
                    )
                }
                composable(
                    ROUTE_CHECKLIST_EDITOR,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType; defaultValue = "" },
                        navArgument("folder") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val folder = entry.arguments?.getString("folder")?.takeIf { it.isNotBlank() }
                    ChecklistEditorScreen(
                        id = id,
                        folderId = folder,
                        onBack = { navController.popBackStack() },
                        onShare = { text ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share checklist"))
                        },
                        onPublish = { text ->
                            navController.navigate("compose?draft=" + Uri.encode(text))
                        },
                    )
                }
                composable(
                    ROUTE_FOLDER,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("name") { type = NavType.StringType; defaultValue = "folder" },
                    ),
                ) { entry ->
                    val folderId = entry.arguments?.getString("id") ?: ""
                    val folderName = entry.arguments?.getString("name") ?: "folder"
                    FolderContentsScreen(
                        folderId = folderId,
                        folderName = folderName,
                        onBack = { navController.popBackStack() },
                        onNewNote = { navController.navigate("note_editor?id=&folder=" + Uri.encode(folderId)) },
                        onOpenNote = { id -> navController.navigate("note_editor?id=" + Uri.encode(id) + "&folder=" + Uri.encode(folderId)) },
                        onNewChecklist = { navController.navigate("checklist_editor?id=&folder=" + Uri.encode(folderId)) },
                        onOpenChecklist = { id -> navController.navigate("checklist_editor?id=" + Uri.encode(id) + "&folder=" + Uri.encode(folderId)) },
                        onShare = { text ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share"))
                        },
                    )
                }
                composable(ROUTE_NOTES_INFO) {
                    NotesInfoScreen(onBack = { navController.popBackStack() })
                }
                composable(ROUTE_VOICE) {
                    VoiceRecorderScreen(
                        onBack = { navController.popBackStack() },
                        onUploadToWrite = { path ->
                            navController.navigate("compose?audioPath=" + Uri.encode(path))
                        },
                    )
                }
                composable(ROUTE_NOTIFICATIONS) {
                    // Bottom bar stays visible here, exactly as on the home tab.
                    WithBottomBar(current = BottomTab.NOTIF, navController = navController, reserveDockClearance = false) {
                        NotificationsScreen(
                            onBack = { navController.switchToTab(BottomTab.HOME) },
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onReplyClick = { event -> navController.navigate("compose?replyToId=${event.id}") },
                            onOpenCalendarEvent = { id ->
                                navController.navigate("calendar_event?dateMillis=-1&id=" + Uri.encode(id))
                            },
                        )
                    }
                }
                    composable(ROUTE_THREAD) {
                        ThreadScreen(
                            onBack = { navController.popBackStack() },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onHashtagClick = { tag -> navController.navigate("hashtag/" + Uri.encode(tag)) },
                            onReplyClick = { event -> navController.navigate("compose?replyToId=${event.id}") },
                            onQuoteClick = { event -> navController.navigate("compose?quoteToId=${event.id}") },
                        )
                    }
                    composable(
                        ROUTE_COMPOSE,
                        arguments = listOf(
                            navArgument("replyToId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("quoteToId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("quoteFolderId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("draft") { type = NavType.StringType; defaultValue = "" },
                            navArgument("audioPath") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) {
                        // One exit action for SEND and ×. Two popBackStack()
                        // calls in 0.5.1 could empty the graph and show black.
                        ComposeScreen(onExit = { navController.exitCompose() })
                    }
                    composable(
                        ROUTE_CONTENT_FILTERS,
                        arguments = listOf(navArgument("q") {
                            type = NavType.StringType; defaultValue = ""
                        }),
                    ) { entry ->
                        ContentFiltersScreen(
                            onBack = { navController.popBackStack() },
                            onScreenTime = { navController.navigate(settingsDestination(ROUTE_SCREEN_TIME)) },
                            initialSearch = entry.arguments?.getString("q").orEmpty(),
                        )
                    }
                    composable(
                        ROUTE_BLOSSOM,
                        arguments = listOf(navArgument("q") {
                            type = NavType.StringType; defaultValue = ""
                        }),
                    ) { entry ->
                        BlossomSettingsScreen(
                            onBack = { navController.popBackStack() },
                            initialSearch = entry.arguments?.getString("q").orEmpty(),
                        )
                    }
                    composable(
                        ROUTE_OFFLINE_LIST,
                        arguments = listOf(navArgument("type") { type = NavType.StringType }),
                    ) {
                        OfflineListScreen(onBack = { navController.popBackStack() })
                    }
                    composable(
                        ROUTE_SCREEN_TIME,
                        arguments = listOf(navArgument("q") {
                            type = NavType.StringType; defaultValue = ""
                        }),
                    ) { entry ->
                        ScreenTimeSettingsScreen(
                            onBack = { navController.popBackStack() },
                            initialSearch = entry.arguments?.getString("q").orEmpty(),
                        )
                    }
                    composable(ROUTE_PROFILE_EDIT) {
                        ProfileEditScreen(onBack = { navController.popBackStack() })
                    }
                    composable(ROUTE_FOLLOW_LISTS) {
                        FollowListsScreen(
                            onBack = { navController.popBackStack() },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                        )
                    }
                    composable(ROUTE_HOME_FEEDS) {
                        HomeFeedsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(ROUTE_FEED_VIEWER) {
                        // The launcher is drawn by the viewer itself rather than
                        // being a separate route, so choosing a feed hands it
                        // straight to the same view model that owns the tabs.
                        FeedViewerScreen(
                            onBack = { navController.popBackStack() },
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onHashtagClick = { tag -> navController.navigate("hashtag/$tag") },
                        )
                    }

                    composable(
                        ROUTE_SETTINGS,
                        arguments = listOf(navArgument("q") {
                            type = NavType.StringType; defaultValue = ""
                        }),
                    ) { entry ->
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            initialSearch = entry.arguments?.getString("q").orEmpty(),
                            onOpenSearchHit = { entryId ->
                                settingsSearchDestination(entryId)?.let { navController.navigate(it) }
                            },
                            onAddAccount = { navController.navigate(ROUTE_ADD_ACCOUNT) },
                            onAccountManagement = { navController.navigate(settingsDestination(ROUTE_ACCOUNT_MANAGEMENT)) },
                            onRelayManagement = { navController.navigate(settingsDestination(ROUTE_RELAY_MANAGEMENT)) },
                            onBlossom = { navController.navigate(settingsDestination(ROUTE_BLOSSOM)) },
                            onOfflineList = { type -> navController.navigate("offline_list/$type") },
                            onFollowLists = { navController.navigate(ROUTE_FOLLOW_LISTS) },
                            onProfileEdit = { navController.navigate(ROUTE_PROFILE_EDIT) },
                            onContentFilters = { navController.navigate(settingsDestination(ROUTE_CONTENT_FILTERS)) },
                            onHomeFeeds = { navController.navigate(ROUTE_HOME_FEEDS) },
                            onPinSetup = { navController.navigate("pin_setup?duress=false") },
                            onDuressPinSetup = { navController.navigate("pin_setup?duress=true") },
                        )
                    }
                    composable(
                        ROUTE_PIN_SETUP,
                        arguments = listOf(
                            navArgument("duress") { type = NavType.BoolType; defaultValue = false },
                        ),
                    ) { entry ->
                        val duress = entry.arguments?.getBoolean("duress") ?: false
                        PinSetupScreen(
                            onDone = { navController.popBackStack() },
                            onBack = { navController.popBackStack() },
                            isDuress = duress,
                        )
                    }
                    composable(
                        ROUTE_RELAY_MANAGEMENT,
                        arguments = listOf(navArgument("q") {
                            type = NavType.StringType; defaultValue = ""
                        }),
                    ) { entry ->
                        RelayManagementScreen(
                            onBack = { navController.popBackStack() },
                            initialSearch = entry.arguments?.getString("q").orEmpty(),
                        )
                    }
                    composable(
                        ROUTE_ACCOUNT_MANAGEMENT,
                        arguments = listOf(navArgument("q") {
                            type = NavType.StringType; defaultValue = ""
                        }),
                    ) { entry ->
                        AccountManagementScreen(
                            onBack = { navController.popBackStack() },
                            onAddAccount = { navController.navigate(ROUTE_ADD_ACCOUNT) },
                            initialSearch = entry.arguments?.getString("q").orEmpty(),
                        )
                    }
                    composable(ROUTE_ADD_ACCOUNT) {
                        OnboardingScreen(
                            onAccountAdded = {
                                navController.navigate(ROUTE_FEED) {
                                    popUpTo(ROUTE_FEED) { inclusive = false }
                                }
                            }
                        )
                    }
                    composable(ROUTE_PROFILE) {
                        ProfileScreen(
                            onBack = { navController.popBackStack() },
                            onVerifyClick = { pubkey -> navController.navigate("verify/$pubkey") },
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onHashtagClick = { tag -> navController.navigate("hashtag/" + Uri.encode(tag)) },
                            onReplyClick = { event -> navController.navigate("compose?replyToId=${event.id}") },
                            onQuoteClick = { event -> navController.navigate("compose?quoteToId=${event.id}") },
                            onEditProfile = { navController.navigate(ROUTE_PROFILE_EDIT) },
                            onSteakLeaderboardClick = { navController.navigate(ROUTE_STEAK_LEADERBOARD) },
                        )
                    }
                    composable(ROUTE_VERIFY_IDENTITY) {
                        VerifyIdentityScreen(onBack = { navController.popBackStack() })
                    }
                    composable(
                        ROUTE_SEARCH,
                        arguments = listOf(
                            navArgument("query") { type = NavType.StringType; defaultValue = "" },
                            navArgument("autoOpen") { type = NavType.BoolType; defaultValue = false },
                        ),
                    ) { entry ->
                        SearchScreen(
                            onBack = { navController.popBackStack() },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onHashtagClick = { tag -> navController.navigate("hashtag/$tag") },
                            initialQuery = entry.arguments?.getString("query") ?: "",
                            autoOpenEvent = entry.arguments?.getBoolean("autoOpen") ?: false,
                            onOpenEventInFeed = { navController.popBackStack(ROUTE_FEED, inclusive = false) },
                        )
                    }
                    composable(ROUTE_HASHTAG) {
                        HashtagFeedScreen(
                            onBack = { navController.popBackStack() },
                            onThreadClick = { eventId -> navController.navigate("thread/$eventId") },
                            onProfileClick = { pubkey -> navController.navigate("profile/$pubkey") },
                            onHashtagClick = { tag -> navController.navigate("hashtag/" + Uri.encode(tag)) },
                            onQuoteClick = { event -> navController.navigate("compose?quoteToId=${event.id}") },
                        )
                    }
                }
                val holidayVm: social.tbone.ui.theme.ThemeViewModel = hiltViewModel()
                val holidayConfig by holidayVm.holidays.config.collectAsStateWithLifecycle()
                val currentEntry by navController.currentBackStackEntryAsState()
                val route = currentEntry?.destination?.route.orEmpty()
                // Never decorate lock, decoy, onboarding, editors, signer or full-screen media.
                if (!dev.meadowmark.theme.Meadowmark.active) if (route == ROUTE_FEED || route == ROUTE_SETTINGS || route == ROUTE_PROFILE || route == ROUTE_TOOLBOX || route == ROUTE_NOTIFICATIONS || route == ROUTE_STEAK_LEADERBOARD) {
                    social.tbone.ui.theme.HolidayHeader(holidayConfig)
                }
                }
            }
        }
    }

}

// ── Decoy NavHost (shown when Notepad front is locked) ──────────────────────

@Composable
private fun DecoyNavHost(onUnlock: () -> Unit) {
    val navController = rememberNavController()
    val context = LocalContext.current
    NavHost(navController = navController, startDestination = ROUTE_DECOY_NOTES) {
        composable(ROUTE_DECOY_NOTES) {
            // Decoy notes — no bottom bar, no way back to T-Bone except the secret tap.
            social.tbone.ui.decoy.DecoyNotesScreen(
                onBack = { /* in decoy, back does nothing — it's the root */ },
                onNewNote = { navController.navigate("decoy_note_editor?id=") },
                onOpenNote = { id -> navController.navigate("decoy_note_editor?id=" + Uri.encode(id)) },
                onNewChecklist = { navController.navigate("decoy_checklist_editor?id=&folder=") },
                onOpenChecklist = { id -> navController.navigate("decoy_checklist_editor?id=" + Uri.encode(id) + "&folder=") },
                onOpenFolder = { folderId, name ->
                    navController.navigate("decoy_folder/" + Uri.encode(folderId) + "?name=" + Uri.encode(name))
                },
                onInfo = { navController.navigate(ROUTE_DECOY_NOTES_INFO) },
                onShare = { text ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share note"))
                },
                onPublish = { _ -> },
            )
        }
        composable(
            ROUTE_DECOY_NOTE_EDITOR,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType; defaultValue = "" },
                navArgument("folder") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val id = entry.arguments?.getString("id") ?: ""
            val folder = entry.arguments?.getString("folder")?.takeIf { it.isNotBlank() }
            social.tbone.ui.decoy.DecoyNoteEditorScreen(
                id = id,
                folderId = folder,
                onBack = { navController.popBackStack() },
                onShare = { text ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share note"))
                },
                onPublish = { _ -> },
            )
        }
        composable(
            ROUTE_DECOY_CHECKLIST_EDITOR,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType; defaultValue = "" },
                navArgument("folder") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val id = entry.arguments?.getString("id") ?: ""
            val folder = entry.arguments?.getString("folder")?.takeIf { it.isNotBlank() }
            social.tbone.ui.decoy.DecoyChecklistEditorScreen(
                id = id,
                folderId = folder,
                onBack = { navController.popBackStack() },
                onShare = { text ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share checklist"))
                },
                onPublish = { _ -> },
            )
        }
        composable(
            ROUTE_DECOY_FOLDER,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; defaultValue = "folder" },
            ),
        ) { entry ->
            val folderId = entry.arguments?.getString("id") ?: ""
            val folderName = entry.arguments?.getString("name") ?: "folder"
            social.tbone.ui.decoy.DecoyFolderContentsScreen(
                folderId = folderId,
                folderName = folderName,
                onBack = { navController.popBackStack() },
                onNewNote = { navController.navigate("decoy_note_editor?id=&folder=" + Uri.encode(folderId)) },
                onOpenNote = { id -> navController.navigate("decoy_note_editor?id=" + Uri.encode(id) + "&folder=" + Uri.encode(folderId)) },
                onNewChecklist = { navController.navigate("decoy_checklist_editor?id=&folder=" + Uri.encode(folderId)) },
                onOpenChecklist = { id -> navController.navigate("decoy_checklist_editor?id=" + Uri.encode(id) + "&folder=" + Uri.encode(folderId)) },
                onShare = { text ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share"))
                },
            )
        }
        composable(ROUTE_DECOY_NOTES_INFO) {
            social.tbone.ui.decoy.DecoyNotesInfoScreen(
                onBack = { navController.popBackStack() },
                onUnlock = onUnlock,
            )
        }
    }
}

@HiltViewModel
class StealthGateViewModel @Inject constructor(
    private val appSettings: social.tbone.settings.AppSettings,
    private val lockManager: AppLockManager,
) : ViewModel() {
    val notepadFrontEnabled: StateFlow<Boolean> = appSettings.notepadFrontEnabled
    val decoyUnlocked: StateFlow<Boolean> = appSettings.decoyUnlocked
    fun unlock() { viewModelScope.launch {
        lockManager.lockForStealthExit()
        appSettings.setDecoyUnlocked(true)
    } }
}

// ── Bottom-bar tab navigation ────────────────────────────────────────────────

/** Route for each bottom-bar tab. */
private fun routeFor(tab: BottomTab): String = when (tab) {
    BottomTab.HOME -> ROUTE_FEED
    BottomTab.COMPOSE -> "compose"
    BottomTab.NOTIF -> ROUTE_NOTIFICATIONS
    BottomTab.TOOLS -> ROUTE_TOOLBOX
    BottomTab.CONF -> "settings"
}

/**
 * Switches tabs the way a bottom bar should: one entry per tab (no stacking),
 * with each tab's own scroll position preserved.
 */
private fun NavHostController.switchToTab(tab: BottomTab) {
    navigate(routeFor(tab)) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Leaves the composer exactly once. If a restored/deep-linked graph ever has
 * compose as its only destination, fall back to the graph's start route rather
 * than leaving the NavHost with nothing to draw (a black screen).
 */
private fun NavHostController.exitCompose() {
    if (popBackStack()) return
    val startDestination = graph.findStartDestination()
    val fallbackRoute = startDestination.route
        ?.takeIf { it.isNotBlank() && !it.startsWith("compose") }
        ?: ROUTE_FEED
    navigate(fallbackRoute) {
        popUpTo(startDestination.id) { inclusive = false }
        launchSingleTop = true
    }
}

/**
 * Wraps a top-level screen in the shared bottom bar so the toolbox and
 * notifications screens keep it, exactly like the home tab does.
 */
@Composable
private fun WithBottomBar(
    current: BottomTab,
    navController: NavHostController,
    reserveDockClearance: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Meadowmark: the dock floats over the screen (birch/page/scrolling content)
    // so its translucent surface has material behind it. Other engines keep
    // the dock below the content (unchanged).
    if (dev.meadowmark.theme.Meadowmark.active) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(Modifier.birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors)),
        ) {
            // Reserve the dock footprint for routes that need their final rows
            // to scroll above it. Notifications intentionally retain their
            // previous edge-to-edge layout with no extra bottom buffer.
            Box(
                Modifier.fillMaxSize().then(
                    if (reserveDockClearance) Modifier.padding(bottom = MEADOWMARK_DOCK_CLEARANCE_DP.dp)
                    else Modifier,
                ),
            ) { content() }
            BonyBottomBar(
                selected = current,
                onSelect = { tab -> navController.switchToTab(tab) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BonyColors.Bg),
        ) {
            Box(modifier = Modifier.weight(1f)) { content() }
            BonyBottomBar(
                selected = current,
                onSelect = { tab -> navController.switchToTab(tab) },
            )
        }
    }
}

/** Do not mistake unreadable existing accounts for a fresh installation. */
@Composable
internal fun AccountDataUnavailableScreen() {
    Box(Modifier.fillMaxSize().background(BonyColors.Bg).padding(24.dp).verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Text(
            "Account data could not be read or the active account could not be found. " +
                "Your saved data has not been intentionally deleted. Close and reopen the app; " +
                "if the problem continues, seek help before clearing app data or reinstalling. A compatible newer app version may be needed.",
            color = BonyColors.Text,
        )
    }
}

// ── Startup ViewModel ─────────────────────────────────────────────────────────

sealed interface StartupState {
    data object Loading : StartupState
    data object AccountDataUnavailable : StartupState
    data class Ready(val hasAccount: Boolean) : StartupState
}

@HiltViewModel
class StartupViewModel @Inject constructor(
    accountRepository: AccountRepository,
    deepLinkHandler: DeepLinkHandler,
) : ViewModel() {
    val startupState: StateFlow<StartupState> = accountRepository.startupStatus
        .map { status ->
            when (status) {
                AccountStartupStatus.EMPTY -> StartupState.Ready(hasAccount = false)
                AccountStartupStatus.READY -> StartupState.Ready(hasAccount = true)
                AccountStartupStatus.UNREADABLE -> StartupState.AccountDataUnavailable
            }
        }
        .catch { emit(StartupState.AccountDataUnavailable) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StartupState.Loading)

    val pendingNavigation: Flow<PendingNavigation> = deepLinkHandler.destinations
}

// ── Lock ViewModel ────────────────────────────────────────────────────────────

@HiltViewModel
class LockViewModel @Inject constructor(
    private val lockManager: AppLockManager,
) : ViewModel() {
    val isLocked: StateFlow<Boolean> = lockManager.isLocked

    fun unlock() = lockManager.unlock()
}
