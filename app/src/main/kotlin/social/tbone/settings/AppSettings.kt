package social.tbone.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import social.tbone.media.blossom.BlossomServerUrl
import social.tbone.nostr.geohash.GeohashChannelEntry
import social.tbone.nostr.geohash.GeohashChannelStore
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
) {
    companion object {
        /** Default anchor for the clock feed: six hours back. */
        const val DEFAULT_CLOCK_HOURS = 6
        val GEOHASH_CACHE_OPTIONS = listOf(0L, 30*60_000L, 60*60_000L, 5*60*60_000L, 24*60*60_000L, 7*24*60*60_000L)

        private val CONFIRM_LINKS = booleanPreferencesKey("confirm_external_links")
        private val TOR_ENABLED = booleanPreferencesKey("tor_enabled")
        private val TOR_KILL_SWITCH = booleanPreferencesKey("tor_kill_switch")
        // False until the user (or auto-detect) explicitly sets the preference.
        // Lets first-run logic distinguish "never set" from "user chose off".
        private val TOR_EXPLICITLY_SET = booleanPreferencesKey("tor_explicitly_set")
        private val LAST_VIEWED_NOTIFICATIONS_AT = longPreferencesKey("last_viewed_notifications_at")
        private val LAST_VIEWED_NOTIFICATIONS_OWNER = stringPreferencesKey("last_viewed_notifications_owner")
        private val GLOBAL_AUTO_LOAD_ENABLED = booleanPreferencesKey("global_auto_load_enabled")
        private val GLOBAL_AUTO_LOAD_INTERVAL_MINUTES = intPreferencesKey("global_auto_load_interval_minutes")
        /** Reversible Phase 1 lifecycle/relay-work test. Default OFF. */
        private val RELAY_WORK_LIFECYCLE_TEST = booleanPreferencesKey("relay_work_lifecycle_test_enabled")
        // Clock feed: how many hours back the timeline is anchored. Persists across launches.
        private val CLOCK_FEED_HOURS = intPreferencesKey("clock_feed_hours")
        private val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        private val PIN_HASH = stringPreferencesKey("pin_hash")
        private val PIN_AUTO_LOCK_MINUTES = intPreferencesKey("pin_auto_lock_minutes")
        private val PIN_LAST_UNLOCK_MILLIS = longPreferencesKey("pin_last_unlock_millis")
        // Duress pin: entering it on the lock screen wipes all app data instead
        // of unlocking. Default OFF.
        private val DURESS_PIN_ENABLED = booleanPreferencesKey("duress_pin_enabled")
        private val DURESS_PIN_HASH = stringPreferencesKey("duress_pin_hash")
        private val IMAGE_LOAD_MODE = stringPreferencesKey("image_load_mode")
        private val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        private val VIDEO_PLAYBACK_MODE = stringPreferencesKey("video_playback_mode")
        private val VIDEO_THUMBNAILS = booleanPreferencesKey("video_thumbnails")
        private val MEDIA_BACKGROUND_PLAYBACK = booleanPreferencesKey("media_background_playback")
        private val MEDIA_FITTED_LAYOUT = booleanPreferencesKey("media_fitted_layout")
        private val IMAGE_CACHE_LIGHTWEIGHT = booleanPreferencesKey("image_cache_lightweight")
        private val CACHE_PRESET = stringPreferencesKey("cache_preset")
        private val AVATAR_MODE = stringPreferencesKey("avatar_mode")
        private val AVATAR_ANIMATED = booleanPreferencesKey("avatar_animated")
        // Enabled notification-type filters (names of NotifFilter). Empty set = all on.
        private val NOTIFICATION_ENABLED_TYPES = stringSetPreferencesKey("notification_enabled_types")
        /**
         * Set once the filter defaults have been migrated. A stored filter set
         * cannot express "the user never chose"; a stored *empty* set is
         * indistinguishable from "never set", so without this flag the
         * migration below would re-enable filters somebody deliberately turned
         * off on every launch.
         */
        private val NOTIFICATION_FILTERS_MIGRATED = booleanPreferencesKey("notification_filters_migrated")
        private val NOTIFICATION_STEAKS_MIGRATED = booleanPreferencesKey("notification_steaks_migrated")
        // Global relay list — separate from personal relay list, used only for the Global feed.
        private val GLOBAL_RELAYS = stringSetPreferencesKey("global_relays")
        private val GLOBAL_ACTIVE_RELAYS = stringSetPreferencesKey("global_active_relays")

        // Color theme: light / dark / cream.
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        // Custom accent color as "#RRGGBB"; null/absent = default green.
        private val ACCENT_COLOR = stringPreferencesKey("accent_color")
        // UI engine: bony (default) vs youniversal
        private val UI_THEME = stringPreferencesKey("ui_theme")
        // One-switch compact chrome and separately randomized PIN keypads.
        private val UI_DECLUTTER_ENABLED = booleanPreferencesKey("ui_declutter_enabled")
        private val WRITE_ACCOUNT_SWITCHER_STYLE = stringPreferencesKey("write_account_switcher_style")
        private val APP_PIN_KEYPAD_SCRAMBLED = booleanPreferencesKey("app_pin_keypad_scrambled")
        private val TOOLBOX_PIN_KEYPAD_SCRAMBLED = booleanPreferencesKey("toolbox_pin_keypad_scrambled")
        // Screenshot blocker (FLAG_SECURE) — app-wide.
        private val SCREENSHOT_BLOCK_ENABLED = booleanPreferencesKey("screenshot_block_enabled")
        // Toolbox-only settings.
        private val TOOLBOX_SCREENSHOT_BLOCK_ENABLED = booleanPreferencesKey("toolbox_screenshot_block_enabled")
        private val TOOLBOX_PIN_ENABLED = booleanPreferencesKey("toolbox_pin_enabled")
        private val TOOLBOX_PIN_HASH = stringPreferencesKey("toolbox_pin_hash")
        private val TOOLBOX_DURESS_PIN_ENABLED = booleanPreferencesKey("toolbox_duress_pin_enabled")
        private val TOOLBOX_DURESS_PIN_HASH = stringPreferencesKey("toolbox_duress_pin_hash")
        private val TOOLBOX_PIN_AUTO_LOCK_MINUTES = intPreferencesKey("toolbox_pin_auto_lock_minutes")
        private val TOOLBOX_PIN_LAST_UNLOCK_MILLIS = longPreferencesKey("toolbox_pin_last_unlock_millis")
        private val TOOLBOX_TOOL_ORDER = stringPreferencesKey("toolbox_tool_order")
        // Geohash identity seed (base64, 32 bytes) — random per install, like Amethyst's remote-signer path.
        private val GEOHASH_IDENTITY_SEED = stringPreferencesKey("geohash_identity_seed")
        private val GEOHASH_CHANNELS = stringPreferencesKey("geohash_channels")
        private val GEOHASH_NICKNAME = stringPreferencesKey("geohash_nickname")
        private val GEOHASH_CACHE_MILLIS = longPreferencesKey("geohash_cache_millis")
        // Content filtering: blocked pubkeys, NSFW hiding, word bleep/hide.
        private val BLOCKED_PUBKEYS = stringSetPreferencesKey("blocked_pubkeys")
        private val NOTE_MENU_MODERATION = booleanPreferencesKey("note_menu_moderation")
        private val CLIENT_TAG_ENABLED = booleanPreferencesKey("client_tag_enabled")
        private val HIDE_NSFW = booleanPreferencesKey("hide_nsfw")
        private val NSFW_MODE = stringPreferencesKey("nsfw_mode")
        private val BLEEP_WORDS = stringSetPreferencesKey("bleep_words")
        private val HIDE_WORDS = stringSetPreferencesKey("hide_words")
        // Automatic spam signals (both default OFF): mixed-script lookalike
        // letters and the same message posted by many accounts.
        private val ADVANCED_FILTERS = stringPreferencesKey("advanced_filters_v1")
        private val LOOKALIKE_FILTER_ON = booleanPreferencesKey("lookalike_filter_on")
        private val TEMPLATE_FILTER_ON = booleanPreferencesKey("template_filter_on")
        // Offline AI NSFW media scanner (optional installable add-on models)
        private val AI_NSFW_MODE = stringPreferencesKey("ai_nsfw_mode")
        private val AI_SENSITIVITY = stringPreferencesKey("ai_sensitivity")
        private val AI_SCAN_MODE = stringPreferencesKey("ai_scan_mode")
        private val AI_SCAN_AVATARS = booleanPreferencesKey("ai_scan_avatars")
        private val AI_SCAN_BANNERS = booleanPreferencesKey("ai_scan_banners")
        private val AI_EXEMPT_FOLLOWS = booleanPreferencesKey("ai_exempt_follows")
        private val AI_REQUIRE_PIN_REVEAL = booleanPreferencesKey("ai_require_pin_reveal")
        // Parental PIN: locks the content-filter settings behind a 4-digit pin
        // so a child can't change what the parent configured (e.g. NSFW hiding).
        private val PARENTAL_PIN_ENABLED = booleanPreferencesKey("parental_pin_enabled")
        private val PARENTAL_PIN_HASH = stringPreferencesKey("parental_pin_hash")

        // Multi emoji reactions: on/off + up to 10 saved emojis (newline-joined,
        // order preserved).
        private val MULTI_REACTIONS_ENABLED = booleanPreferencesKey("multi_reactions_enabled")
        private val REACTION_EMOJIS = stringPreferencesKey("reaction_emojis")

        /** Maximum number of saved reaction emojis. */
        const val MAX_REACTION_EMOJIS = 10
        // Blossom media uploads: enabled servers (defaults + custom), the
        // preferred default server, and whether uploads are compressed.
        private val BLOSSOM_SERVERS = stringSetPreferencesKey("blossom_servers")

        /**
         * Whether the server list has ever been written.
         *
         * Needed because an *empty* stored set is ambiguous: it means both "this
         * install has never configured servers" (→ seed the defaults) and "the
         * user removed every server" (→ must stay empty). Without this flag,
         * removing all the defaults silently resurrected them on next launch.
         */
        private val BLOSSOM_SERVERS_CONFIGURED = booleanPreferencesKey("blossom_servers_configured")
        private val BLOSSOM_DEFAULT_SERVER = stringPreferencesKey("blossom_default_server")
        private val BLOSSOM_COMPRESS = booleanPreferencesKey("blossom_compress")
        private val BLOSSOM_AUDIO_COMPRESS = booleanPreferencesKey("blossom_audio_compress")
        private val BLOSSOM_IMAGE_FORMAT = stringPreferencesKey("blossom_image_format")
        private val BLOSSOM_VIDEO_PROFILE = stringPreferencesKey("blossom_video_profile")

        /**
         * "Beaver Mode": ignore the locally-configured server list and re-read
         * the account's published Blossom list (kind 10063) on every upload.
         */
        private val BLOSSOM_BEAVER_MODE = booleanPreferencesKey("blossom_beaver_mode")
        // Monero xaps.
        private val LIGHTNING_ZAPS_ENABLED = booleanPreferencesKey("lightning_zaps_enabled")
        private val MONERO_XAPS_ENABLED = booleanPreferencesKey("monero_xaps_enabled")
        // Legacy preset keys — removed from UI but wiped on migration.
        private val LIGHTNING_ZAP_AMOUNT_SATS = longPreferencesKey("lightning_zap_amount_sats")
        private val LIGHTNING_ZAP_AMOUNTS = stringPreferencesKey("lightning_zap_amounts")

        // One-time migration sources from the removed NWC wallet feature. The
        // old connection and payment outcome data is deleted during migration.
        private val LEGACY_NWC_ZAPS_ENABLED = booleanPreferencesKey("nwc_zaps_enabled")
        private val LEGACY_NWC_ZAP_AMOUNT_SATS = longPreferencesKey("nwc_zap_amount_sats")
        private val LEGACY_NWC_ZAP_AMOUNTS = stringPreferencesKey("nwc_zap_amounts")
        private val LEGACY_NWC_USER_DISCONNECTED = booleanPreferencesKey("nwc_user_disconnected")
        private val LEGACY_NWC_WALLET_PUBKEY = stringPreferencesKey("nwc_wallet_pubkey")
        private val LEGACY_NWC_RELAY_URLS = stringPreferencesKey("nwc_relay_urls")
        private val LEGACY_NWC_CLIENT_PUBKEY = stringPreferencesKey("nwc_client_pubkey")
        private val LEGACY_NWC_ENCRYPTED_SECRET = stringPreferencesKey("nwc_encrypted_secret")
        private val LEGACY_NWC_LUD16 = stringPreferencesKey("nwc_lud16")
        private val LEGACY_NWC_PAID_ZAP_IDS = stringSetPreferencesKey("nwc_paid_zap_ids")
        private val LEGACY_NWC_UNCERTAIN_ZAP_IDS = stringSetPreferencesKey("nwc_uncertain_zap_ids")
        // Screen time (parental): daily allowance + rollover tracking.
        private val SCREEN_TIME_ENABLED = booleanPreferencesKey("screen_time_enabled")
        private val SCREEN_TIME_MINUTES = intPreferencesKey("screen_time_minutes")
        private val SCREEN_TIME_DATE = stringPreferencesKey("screen_time_date")
        private val SCREEN_TIME_USED_SECONDS = longPreferencesKey("screen_time_used_seconds")
        private val SCREEN_TIME_GRACE_UNTIL = longPreferencesKey("screen_time_grace_until")

        // Follow lists tool: follower list is off by default, disclaimer shown once
        private val FOLLOWERS_ENABLED = booleanPreferencesKey("followers_enabled")
        private val FOLLOWERS_DISCLAIMER_SHOWN = booleanPreferencesKey("followers_disclaimer_shown")

        // ── Missing notes & Fediverse bridge fallback (Relay Settings) ─────────
        private val FOLLOW_RELAY_HINTS_MISSING_NOTES = booleanPreferencesKey("follow_relay_hints_missing_notes")
        private val FEDIVERSE_BRIDGE_RELAYS_ENABLED = booleanPreferencesKey("fediverse_bridge_relays_enabled")
        private val BRAINSTORM_SEARCH_ENABLED = booleanPreferencesKey("brainstorm_search_enabled")
        private val BRAINSTORM_PERSONAL_OBSERVER = booleanPreferencesKey("brainstorm_personal_observer")

        // ── Stealth: Notepad front ──────────────────────────────────────────────
        private val NOTEPAD_FRONT_ENABLED = booleanPreferencesKey("notepad_front_enabled")
        private val NOTEPAD_FRONT_DISCLAIMER_SHOWN = booleanPreferencesKey("notepad_front_disclaimer_shown")

        /** The three default Blossom servers, always available unless disabled. */
        val BLOSSOM_DEFAULTS = setOf(
            "https://nostr.download",
            "https://blossom.data.haus",
            "https://blossom.ditto.pub",
        )

        /** Default relays for the Global feed — as requested. */
        val GLOBAL_RELAY_DEFAULTS = setOf(
            "wss://primus.nostr1.com",
            "wss://trending.relay.com",
            "wss://nostr.wine",
            "wss://pyramid.fiatjaf.com",
        )
    }

    private val _torEnabled = MutableStateFlow(false)
    val torEnabled = _torEnabled.asStateFlow()

    private val _torKillSwitch = MutableStateFlow(false)
    val torKillSwitch = _torKillSwitch.asStateFlow()

    private val _initialized = MutableStateFlow(false)
    val initialized = _initialized.asStateFlow()

    private val _confirmExternalLinks = MutableStateFlow(false)
    val confirmExternalLinks = _confirmExternalLinks.asStateFlow()

    private val _torExplicitlySet = MutableStateFlow(false)
    val torExplicitlySet = _torExplicitlySet.asStateFlow()

    private val _lastViewedNotificationsAt = MutableStateFlow(0L)
    val lastViewedNotificationsAt = _lastViewedNotificationsAt.asStateFlow()

    private val _globalAutoLoadEnabled = MutableStateFlow(true)
    val globalAutoLoadEnabled = _globalAutoLoadEnabled.asStateFlow()

    private val _globalAutoLoadIntervalMinutes = MutableStateFlow(5)
    val globalAutoLoadIntervalMinutes = _globalAutoLoadIntervalMinutes.asStateFlow()

    /** Phase 1 lifecycle governance test; absent preference means fully off. */
    private val _relayWorkLifecycleTestEnabled = MutableStateFlow(false)
    val relayWorkLifecycleTestEnabled = _relayWorkLifecycleTestEnabled.asStateFlow()

    /** Global feed's dedicated relay list — separate from personal relays. */
    private val _globalRelays = MutableStateFlow<Set<String>>(GLOBAL_RELAY_DEFAULTS)
    val globalRelays = _globalRelays.asStateFlow()

    /** Which global relays are currently enabled for viewing (subset of globalRelays). */
    private val _globalActiveRelays = MutableStateFlow<Set<String>>(GLOBAL_RELAY_DEFAULTS)
    val globalActiveRelays = _globalActiveRelays.asStateFlow()

    /** Hours back the clock feed is anchored (1..24). */
    private val _clockFeedHours = MutableStateFlow(DEFAULT_CLOCK_HOURS)
    val clockFeedHours = _clockFeedHours.asStateFlow()

    private val _pinEnabled = MutableStateFlow(false)
    val pinEnabled = _pinEnabled.asStateFlow()

    private val _pinAutoLockMinutes = MutableStateFlow(5)
    val pinAutoLockMinutes = _pinAutoLockMinutes.asStateFlow()
    private val _pinLastUnlockMillis = MutableStateFlow(0L)
    val pinLastUnlockMillis = _pinLastUnlockMillis.asStateFlow()

    private val _duressPinEnabled = MutableStateFlow(false)
    val duressPinEnabled = _duressPinEnabled.asStateFlow()

    private val _appPinKeypadScrambled = MutableStateFlow(false)
    val appPinKeypadScrambled = _appPinKeypadScrambled.asStateFlow()

    private val _imageLoadMode = MutableStateFlow(ImageLoadMode.ON)
    val imageLoadMode = _imageLoadMode.asStateFlow()

    private val _videoQuality = MutableStateFlow(VideoQuality.REGULAR)
    val videoQuality = _videoQuality.asStateFlow()

    private val _videoPlaybackMode = MutableStateFlow(VideoPlaybackMode.LOAD_ON_TAP)
    val videoPlaybackMode = _videoPlaybackMode.asStateFlow()

    private val _videoThumbnails = MutableStateFlow(true)
    val videoThumbnails = _videoThumbnails.asStateFlow()

    /** When enabled, explicitly started fullscreen video/audio may continue in the background. */
    private val _mediaBackgroundPlayback = MutableStateFlow(true)
    val mediaBackgroundPlayback = _mediaBackgroundPlayback.asStateFlow()

    /** When true, inline media frames take the media's real shape instead of the fixed box. */
    private val _mediaFittedLayout = MutableStateFlow(true)
    val mediaFittedLayout = _mediaFittedLayout.asStateFlow()

    private val _imageCacheLightweight = MutableStateFlow(false)
    val imageCacheLightweight = _imageCacheLightweight.asStateFlow()

    private val _cachePreset = MutableStateFlow(CachePreset.BALANCED)
    val cachePreset = _cachePreset.asStateFlow()

    private val _avatarMode = MutableStateFlow(AvatarMode.REGULAR)
    val avatarMode = _avatarMode.asStateFlow()

    private val _avatarAnimated = MutableStateFlow(true)
    val avatarAnimated = _avatarAnimated.asStateFlow()

    /** Enabled notification-type filters. Empty set = all types shown. */
    private val _notificationEnabledTypes = MutableStateFlow<Set<String>>(emptySet())
    val notificationEnabledTypes = _notificationEnabledTypes.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.DARK)
    val themeMode = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow<String?>(null)
    val accentColor = _accentColor.asStateFlow()

    private val _uiTheme = MutableStateFlow(UiTheme.BONY)
    val uiTheme = _uiTheme.asStateFlow()

    private val _uiDeclutterEnabled = MutableStateFlow(false)
    val uiDeclutterEnabled = _uiDeclutterEnabled.asStateFlow()

    private val _writeAccountSwitcherStyle = MutableStateFlow(WriteAccountSwitcherStyle.AVATAR)
    val writeAccountSwitcherStyle = _writeAccountSwitcherStyle.asStateFlow()

    private val _screenshotBlockEnabled = MutableStateFlow(false)
    val screenshotBlockEnabled = _screenshotBlockEnabled.asStateFlow()

    private val _toolboxScreenshotBlockEnabled = MutableStateFlow(false)
    val toolboxScreenshotBlockEnabled = _toolboxScreenshotBlockEnabled.asStateFlow()

    private val _toolboxPinEnabled = MutableStateFlow(false)
    val toolboxPinEnabled = _toolboxPinEnabled.asStateFlow()

    private val _toolboxPinAutoLockMinutes = MutableStateFlow(5)
    val toolboxPinAutoLockMinutes = _toolboxPinAutoLockMinutes.asStateFlow()
    private val _toolboxPinLastUnlockMillis = MutableStateFlow(0L)
    val toolboxPinLastUnlockMillis = _toolboxPinLastUnlockMillis.asStateFlow()

    private val _toolboxPinKeypadScrambled = MutableStateFlow(false)
    val toolboxPinKeypadScrambled = _toolboxPinKeypadScrambled.asStateFlow()

    private val _toolboxDuressPinEnabled = MutableStateFlow(false)
    val toolboxDuressPinEnabled = _toolboxDuressPinEnabled.asStateFlow()

    /** Ordered list of tool ids in the toolbox. */
    private val _toolboxToolOrder = MutableStateFlow<List<String>>(emptyList())
    val toolboxToolOrder = _toolboxToolOrder.asStateFlow()

    /** Saved geohash channels (messenger contact list), in display order. */
    private val _geohashChannels = MutableStateFlow<List<GeohashChannelEntry>>(emptyList())
    val geohashChannels = _geohashChannels.asStateFlow()

    private val _geohashCacheMillis = MutableStateFlow(0L)
    val geohashCacheMillis = _geohashCacheMillis.asStateFlow()

    /** Consistent nickname used when posting to geohash channels. */
    private val _geohashNickname = MutableStateFlow("")
    val geohashNickname = _geohashNickname.asStateFlow()

    /** Pubkeys whose notes are completely hidden (block). */
    private val _blockedPubkeys = MutableStateFlow<Set<String>>(emptySet())
    val blockedPubkeys = _blockedPubkeys.asStateFlow()

    /** Show block/report actions in each note's overflow menu (off by default). */
    private val _noteMenuModerationEnabled = MutableStateFlow(false)
    val noteMenuModerationEnabled = _noteMenuModerationEnabled.asStateFlow()

    /** Add the NIP-89 [client, T-Bone] tag when signing events (on by default). */
    private val _clientTagEnabled = MutableStateFlow(true)
    val clientTagEnabled = _clientTagEnabled.asStateFlow()


    /**
     * When true, missing quoted/reposted/addressed/referenced notes may
     * temporarily query read-only relay hints embedded in tags or NIP-19 URIs
     * (Tor-safe, SSRF-filtered, never added to the user's saved relay list).
     */
    private val _followRelayHintsForMissingNotes = MutableStateFlow(true)
    val followRelayHintsForMissingNotes = _followRelayHintsForMissingNotes.asStateFlow()

    /**
     * When true, missing quoted/reposted/referenced notes may temporarily
     * check built-in Fediverse bridge relays (Mostr, Ditto, Momostr) read-only
     * (Tor-safe, never published to, never added to the user's saved relay list).
     */
    private val _fediverseBridgeRelaysEnabled = MutableStateFlow(true)
    val fediverseBridgeRelaysEnabled = _fediverseBridgeRelaysEnabled.asStateFlow()

    /** Search-only Brainstorm overlay. It is never a personal/feed relay. */
    private val _brainstormSearchEnabled = MutableStateFlow(true)
    val brainstormSearchEnabled = _brainstormSearchEnabled.asStateFlow()

    /** Opt-in personal Web-of-Trust observer; house observer is the default. */
    private val _brainstormPersonalObserver = MutableStateFlow(false)
    val brainstormPersonalObserver = _brainstormPersonalObserver.asStateFlow()

    /** Whether the content-filters screen is locked behind the parental pin. */
    private val _parentalPinEnabled = MutableStateFlow(false)
    val parentalPinEnabled = _parentalPinEnabled.asStateFlow()

    /**
     * In-memory (never persisted) unlock of the Content Filters folder. Shared
     * by every screen inside the folder (filters + screen time) so one pin
     * entry opens the whole folder; it relocks when the folder is left.
     */
    private val _multiReactionsEnabled = MutableStateFlow(false)
    val multiReactionsEnabled = _multiReactionsEnabled.asStateFlow()

    private val _reactionEmojis = MutableStateFlow<List<String>>(emptyList())
    val reactionEmojis = _reactionEmojis.asStateFlow()

    suspend fun setMultiReactionsEnabled(enabled: Boolean) {
        _multiReactionsEnabled.value = enabled
        dataStore.edit { it[MULTI_REACTIONS_ENABLED] = enabled }
    }

    suspend fun setReactionEmojis(emojis: List<String>) {
        val clean = emojis.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_REACTION_EMOJIS)
        _reactionEmojis.value = clean
        dataStore.edit { it[REACTION_EMOJIS] = clean.joinToString("\n") }
    }

    private val _parentalUnlocked = MutableStateFlow(false)
    val parentalUnlocked = _parentalUnlocked.asStateFlow()
    fun setParentalUnlocked(unlocked: Boolean) { _parentalUnlocked.value = unlocked }

    /** Enabled Blossom servers (defaults + custom), for media uploads. */
    private val _blossomServers = MutableStateFlow<Set<String>>(BLOSSOM_DEFAULTS)
    val blossomServers = _blossomServers.asStateFlow()

    /** The preferred Blossom server, or null to pick randomly from the pool. */
    private val _blossomDefaultServer = MutableStateFlow<String?>(null)
    val blossomDefaultServer = _blossomDefaultServer.asStateFlow()

    /** Whether image/video uploads are compressed before sending. */
    private val _blossomCompress = MutableStateFlow(true)
    val blossomCompress = _blossomCompress.asStateFlow()

    /** Upload image encoding: JPEG is the compatibility-first default; WebP is opt-in. */
    private val _blossomImageFormat = MutableStateFlow("jpeg")
    val blossomImageFormat = _blossomImageFormat.asStateFlow()

    /** Video quality/size target profile; unset or legacy preferences resolve to Smallest. */
    private val _blossomVideoProfile = MutableStateFlow("smallest")
    val blossomVideoProfile = _blossomVideoProfile.asStateFlow()

    /** Audio transcoding is opt-in; original audio is uploaded by default. */
    private val _blossomAudioCompress = MutableStateFlow(false)
    val blossomAudioCompress = _blossomAudioCompress.asStateFlow()

    /**
     * Beaver Mode: bypass the local server list and read the online (published)
     * Blossom list on every upload, so the servers used always match whatever the
     * account publishes — including changes made from another client.
     */
    private val _blossomBeaverMode = MutableStateFlow(false)
    val blossomBeaverMode = _blossomBeaverMode.asStateFlow()


    private val _lightningZapsEnabled = MutableStateFlow(true)
    val lightningZapsEnabled = _lightningZapsEnabled.asStateFlow()

    private val _moneroXapsEnabled = MutableStateFlow(false)
    val moneroXapsEnabled = _moneroXapsEnabled.asStateFlow()

    /** Parental screen time: enabled / daily minutes / rollover tracking. */
    private val _screenTimeEnabled = MutableStateFlow(false)
    val screenTimeEnabled = _screenTimeEnabled.asStateFlow()

    private val _screenTimeMinutes = MutableStateFlow(120)
    val screenTimeMinutes = _screenTimeMinutes.asStateFlow()

    /** What happens to notes carrying a NIP-36 content-warning tag. */
    private val _nsfwMode = MutableStateFlow(NsfwMode.OFF)
    val nsfwMode = _nsfwMode.asStateFlow()

    /** Mixed-script lookalike-letter spam check (Settings → Content filters, default OFF). */
    private val _advancedFilters = MutableStateFlow(social.tbone.spam.AdvancedFilterConfig())
    val advancedFilters = _advancedFilters.asStateFlow()

    suspend fun setAdvancedFilters(config: social.tbone.spam.AdvancedFilterConfig) {
        val clean = config.copy(instantSeconds = config.instantSeconds.coerceIn(1, 30))
        dataStore.edit { it[ADVANCED_FILTERS] = social.tbone.nostr.NostrJson.encodeToString(social.tbone.spam.AdvancedFilterConfig.serializer(), clean) }
    }

    private val _lookalikeFilterOn = MutableStateFlow(false)
    val lookalikeFilterOn = _lookalikeFilterOn.asStateFlow()

    /** Same-message-from-many-accounts spam check (Settings → Content filters, default OFF). */
    private val _templateFilterOn = MutableStateFlow(false)
    val templateFilterOn = _templateFilterOn.asStateFlow()

    /** Offline on-device AI NSFW scanner configuration (default OFF until user installs add-on). */
    private val _aiNsfwMode = MutableStateFlow(NsfwMode.OFF)
    val aiNsfwMode = _aiNsfwMode.asStateFlow()

    private val _aiSensitivity = MutableStateFlow(social.tbone.ai.AiSensitivity.BALANCED)
    val aiSensitivity = _aiSensitivity.asStateFlow()

    private val _aiScanMode = MutableStateFlow(social.tbone.ai.AiScanMode.AUTO_CASCADE)
    val aiScanMode = _aiScanMode.asStateFlow()

    private val _aiScanAvatars = MutableStateFlow(false)
    val aiScanAvatars = _aiScanAvatars.asStateFlow()

    private val _aiScanBanners = MutableStateFlow(true)
    val aiScanBanners = _aiScanBanners.asStateFlow()

    private val _aiExemptFollows = MutableStateFlow(false)
    val aiExemptFollows = _aiExemptFollows.asStateFlow()

    private val _aiRequirePinToReveal = MutableStateFlow(true)
    val aiRequirePinToReveal = _aiRequirePinToReveal.asStateFlow()

    private val _aiFilterConfig = MutableStateFlow(social.tbone.ai.AiFilterConfig())
    val aiFilterConfig = _aiFilterConfig.asStateFlow()

    private fun refreshAiFilterConfig() {
        _aiFilterConfig.value = social.tbone.ai.AiFilterConfig(
            action = _aiNsfwMode.value,
            sensitivity = _aiSensitivity.value,
            scanMode = _aiScanMode.value,
            scanAvatars = _aiScanAvatars.value,
            scanBanners = _aiScanBanners.value,
            exemptFollowedAuthors = _aiExemptFollows.value,
            parentalPinActive = _parentalPinEnabled.value,
            requirePinToReveal = _aiRequirePinToReveal.value,
        )
    }

    /** Words replaced with asterisks in note text (bleep), each with its match mode. */
    private val _bleepWords = MutableStateFlow<Set<FilterWord>>(emptySet())
    val bleepWords = _bleepWords.asStateFlow()

    /** Words that hide any note matching them, each with its match mode. */
    private val _hideWords = MutableStateFlow<Set<FilterWord>>(emptySet())
    val hideWords = _hideWords.asStateFlow()

    // Followers (centralized via Primal) — off by default, opt-in with one switch
    private val _followersEnabled = MutableStateFlow(false)
    val followersEnabled = _followersEnabled.asStateFlow()

    private val _followersDisclaimerShown = MutableStateFlow(false)
    val followersDisclaimerShown = _followersDisclaimerShown.asStateFlow()

    // ── Stealth: notepad front (persisted) + session unlock (in-memory) ───────
    private val _notepadFrontEnabled = MutableStateFlow(false)
    val notepadFrontEnabled = _notepadFrontEnabled.asStateFlow()

    private val _notepadFrontDisclaimerShown = MutableStateFlow(false)
    val notepadFrontDisclaimerShown = _notepadFrontDisclaimerShown.asStateFlow()

    /** Session-only: true after the user taps key storage 10× in decoy info. */
    private val _decoyUnlocked = MutableStateFlow(false)
    val decoyUnlocked = _decoyUnlocked.asStateFlow()
    fun setDecoyUnlocked(unlocked: Boolean) { _decoyUnlocked.value = unlocked }

    /** Session-only set of hidden pubkeys that have been unlocked via PIN. */
    private val hiddenSessionLock = Any()
    private var hiddenSessionGeneration = 0L
    private var hiddenSessionBlocked = false
    private val _hiddenUnlockedPubkeys = MutableStateFlow<Set<String>>(emptySet())
    val hiddenUnlockedPubkeys = _hiddenUnlockedPubkeys.asStateFlow()
    fun hiddenSessionEpoch(): Long = synchronized(hiddenSessionLock) {
        if (hiddenSessionBlocked) Long.MIN_VALUE else hiddenSessionGeneration
    }

    /** Apply a whole account transition only if it began in this session. */
    fun updateHiddenSession(epoch: Long, relock: String?, unlock: Collection<String>): Boolean = synchronized(hiddenSessionLock) {
        if (hiddenSessionBlocked || epoch != hiddenSessionGeneration) return@synchronized false
        _hiddenUnlockedPubkeys.update { current ->
            (if (relock == null) current else current - relock) + unlock
        }
        true
    }

    fun addHiddenUnlocked(pubkey: String) {
        val epoch = hiddenSessionEpoch()
        updateHiddenSession(epoch, null, listOf(pubkey))
    }
    fun removeHiddenUnlocked(pubkey: String) {
        val epoch = hiddenSessionEpoch()
        updateHiddenSession(epoch, pubkey, emptyList())
    }
    fun clearHiddenUnlocked() = synchronized(hiddenSessionLock) {
        hiddenSessionGeneration++
        _hiddenUnlockedPubkeys.value = emptySet()
    }

    /** Called before the full wipe starts; late callbacks cannot reopen old sessions. */
    fun clearSessionUnlocksForWipe() = synchronized(hiddenSessionLock) {
        hiddenSessionBlocked = true
        hiddenSessionGeneration++
        _hiddenUnlockedPubkeys.value = emptySet()
        _decoyUnlocked.value = false
        _parentalUnlocked.value = false
    }

    fun resumeHiddenSessionsAfterWipe() = synchronized(hiddenSessionLock) {
        hiddenSessionBlocked = false
    }

    init {
        scope.launch {
            migrateRemovedNwcPreferences()
            dataStore.data.collect { prefs ->
                _confirmExternalLinks.value = prefs[CONFIRM_LINKS] ?: false
                _torExplicitlySet.value = prefs[TOR_EXPLICITLY_SET] == true
                val torMode = prefs[TOR_ENABLED] ?: false
                // Cancel old-mode tracked calls before publishing the new mode.
                social.tbone.di.TorCallPolicy.guard.update(torMode)
                _torEnabled.value = torMode
                _torKillSwitch.value = prefs[TOR_KILL_SWITCH] ?: false
                _lastViewedNotificationsAt.value = prefs[LAST_VIEWED_NOTIFICATIONS_AT] ?: 0L
                _globalAutoLoadEnabled.value = prefs[GLOBAL_AUTO_LOAD_ENABLED] ?: true
                _globalAutoLoadIntervalMinutes.value = (prefs[GLOBAL_AUTO_LOAD_INTERVAL_MINUTES] ?: 5).coerceIn(1, 20)
                _relayWorkLifecycleTestEnabled.value = prefs[RELAY_WORK_LIFECYCLE_TEST] ?: false
                _clockFeedHours.value = (prefs[CLOCK_FEED_HOURS] ?: DEFAULT_CLOCK_HOURS).coerceIn(1, 24)
                _pinEnabled.value = prefs[PIN_ENABLED] ?: false
                _pinAutoLockMinutes.value = (prefs[PIN_AUTO_LOCK_MINUTES] ?: 5).coerceIn(1,30)
                _pinLastUnlockMillis.value = prefs[PIN_LAST_UNLOCK_MILLIS] ?: 0L
                _duressPinEnabled.value = prefs[DURESS_PIN_ENABLED] ?: false
                _appPinKeypadScrambled.value = prefs[APP_PIN_KEYPAD_SCRAMBLED] ?: false
                _imageLoadMode.value = ImageLoadMode.fromPref(prefs[IMAGE_LOAD_MODE])
                _videoQuality.value = VideoQuality.fromPref(prefs[VIDEO_QUALITY])
                _videoPlaybackMode.value = VideoPlaybackMode.fromPref(prefs[VIDEO_PLAYBACK_MODE])
                _videoThumbnails.value = prefs[VIDEO_THUMBNAILS] ?: true
                _mediaBackgroundPlayback.value = prefs[MEDIA_BACKGROUND_PLAYBACK] ?: true
                // On by default. Only an explicit previous "off" turns it off, so
                // existing installs that never touched this switch get the fitted
                // layout too.
                _mediaFittedLayout.value = prefs[MEDIA_FITTED_LAYOUT] ?: true
                val legacyLightweight = prefs[IMAGE_CACHE_LIGHTWEIGHT]
                val resolvedPreset = CachePreset.fromPref(prefs[CACHE_PRESET], legacyLightweight)
                _cachePreset.value = resolvedPreset
                _imageCacheLightweight.value = resolvedPreset.isLightweightCompatible
                _avatarMode.value = AvatarMode.fromPref(prefs[AVATAR_MODE])
                _avatarAnimated.value = prefs[AVATAR_ANIMATED] ?: true
                val storedFilters = prefs[NOTIFICATION_ENABLED_TYPES]
                // Zap notifications existed as a row type before they existed as
                // a filter, and a filter name that is absent from the saved set
                // reads as "switched off". Silently add ZAPS once for users who
                // narrowed their filters before ZAPS existed, and persist so it
                // never overrides a later opt-out.
                val zapsAddedByThisMigration = !storedFilters.isNullOrEmpty() &&
                    NotifFilterNames.ZAPS !in storedFilters &&
                    prefs[NOTIFICATION_FILTERS_MIGRATED] != true
                val steaksAddedByThisMigration = !storedFilters.isNullOrEmpty() &&
                    NotifFilterNames.STEAKS !in storedFilters &&
                    prefs[NOTIFICATION_STEAKS_MIGRATED] != true
                val effectiveFilters = when {
                    // Never set = every filter on.
                    storedFilters.isNullOrEmpty() -> NotifFilterNames.ALL
                    else -> buildSet {
                        addAll(storedFilters)
                        if (zapsAddedByThisMigration) add(NotifFilterNames.ZAPS)
                        if (steaksAddedByThisMigration) add(NotifFilterNames.STEAKS)
                    }
                }
                _notificationEnabledTypes.value = effectiveFilters
                if (zapsAddedByThisMigration || steaksAddedByThisMigration) {
                    scope.launch {
                        runCatching {
                            dataStore.edit { editPrefs ->
                                editPrefs[NOTIFICATION_ENABLED_TYPES] = effectiveFilters
                                if (zapsAddedByThisMigration) editPrefs[NOTIFICATION_FILTERS_MIGRATED] = true
                                if (steaksAddedByThisMigration) editPrefs[NOTIFICATION_STEAKS_MIGRATED] = true
                            }
                        }
                    }
                }
                _themeMode.value = ThemeMode.fromPref(prefs[THEME_MODE])
                _accentColor.value = prefs[ACCENT_COLOR]
                _uiTheme.value = UiTheme.fromPref(prefs[UI_THEME])
                _uiDeclutterEnabled.value = prefs[UI_DECLUTTER_ENABLED] ?: false
                _writeAccountSwitcherStyle.value = WriteAccountSwitcherStyle.fromPref(prefs[WRITE_ACCOUNT_SWITCHER_STYLE])
                _screenshotBlockEnabled.value = prefs[SCREENSHOT_BLOCK_ENABLED] ?: false
                _toolboxScreenshotBlockEnabled.value = prefs[TOOLBOX_SCREENSHOT_BLOCK_ENABLED] ?: false
                _toolboxPinEnabled.value = prefs[TOOLBOX_PIN_ENABLED] ?: false
                _toolboxPinAutoLockMinutes.value = (prefs[TOOLBOX_PIN_AUTO_LOCK_MINUTES] ?: 5).coerceIn(1,30)
                _toolboxPinLastUnlockMillis.value = prefs[TOOLBOX_PIN_LAST_UNLOCK_MILLIS] ?: 0L
                _toolboxPinKeypadScrambled.value = prefs[TOOLBOX_PIN_KEYPAD_SCRAMBLED] ?: false
                _toolboxDuressPinEnabled.value = prefs[TOOLBOX_DURESS_PIN_ENABLED] ?: false
                _toolboxToolOrder.value = prefs[TOOLBOX_TOOL_ORDER]
                    ?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
                _geohashChannels.value = prefs[GEOHASH_CHANNELS]?.let { GeohashChannelStore.decode(it) } ?: emptyList()
                _geohashNickname.value = prefs[GEOHASH_NICKNAME] ?: ""
                _geohashCacheMillis.value = prefs[GEOHASH_CACHE_MILLIS]?.takeIf { it in GEOHASH_CACHE_OPTIONS } ?: 0L
                _blockedPubkeys.value = prefs[BLOCKED_PUBKEYS] ?: emptySet()
                _noteMenuModerationEnabled.value = prefs[NOTE_MENU_MODERATION] ?: false
                _clientTagEnabled.value = prefs[CLIENT_TAG_ENABLED] ?: true
                _followRelayHintsForMissingNotes.value = prefs[FOLLOW_RELAY_HINTS_MISSING_NOTES] ?: true
                _fediverseBridgeRelaysEnabled.value = prefs[FEDIVERSE_BRIDGE_RELAYS_ENABLED] ?: true
                _brainstormSearchEnabled.value = prefs[BRAINSTORM_SEARCH_ENABLED] ?: true
                _brainstormPersonalObserver.value = prefs[BRAINSTORM_PERSONAL_OBSERVER] ?: false
                _nsfwMode.value = prefs[NSFW_MODE]?.let { stored ->
                    runCatching { NsfwMode.valueOf(stored) }.getOrNull()
                } ?: if (prefs[HIDE_NSFW] == true) NsfwMode.HIDE else NsfwMode.OFF
                _bleepWords.value = (prefs[BLEEP_WORDS] ?: emptySet()).map(::decodeFilterWord).toSet()
                _hideWords.value = (prefs[HIDE_WORDS] ?: emptySet()).map(::decodeFilterWord).toSet()
                _advancedFilters.value = prefs[ADVANCED_FILTERS]?.let { raw ->
                    runCatching { social.tbone.nostr.NostrJson.decodeFromString(social.tbone.spam.AdvancedFilterConfig.serializer(), raw) }.getOrNull()
                } ?: social.tbone.spam.AdvancedFilterConfig()
                social.tbone.spam.AdvancedFilterRuntime.configure(_advancedFilters.value)
                _lookalikeFilterOn.value = prefs[LOOKALIKE_FILTER_ON] ?: false
                _templateFilterOn.value = prefs[TEMPLATE_FILTER_ON] ?: false
                _followersEnabled.value = prefs[FOLLOWERS_ENABLED] ?: false
                _followersDisclaimerShown.value = prefs[FOLLOWERS_DISCLAIMER_SHOWN] ?: false
                _notepadFrontEnabled.value = prefs[NOTEPAD_FRONT_ENABLED] ?: false
                _notepadFrontDisclaimerShown.value = prefs[NOTEPAD_FRONT_DISCLAIMER_SHOWN] ?: false
                _parentalPinEnabled.value = prefs[PARENTAL_PIN_ENABLED] ?: false
                _aiNsfwMode.value = prefs[AI_NSFW_MODE]?.let { stored ->
                    runCatching { NsfwMode.valueOf(stored) }.getOrNull()
                } ?: NsfwMode.OFF
                _aiSensitivity.value = social.tbone.ai.AiSensitivity.fromKey(prefs[AI_SENSITIVITY])
                _aiScanMode.value = social.tbone.ai.AiScanMode.fromKey(prefs[AI_SCAN_MODE])
                _aiScanAvatars.value = prefs[AI_SCAN_AVATARS] ?: false
                _aiScanBanners.value = prefs[AI_SCAN_BANNERS] ?: true
                _aiExemptFollows.value = prefs[AI_EXEMPT_FOLLOWS] ?: false
                _aiRequirePinToReveal.value = prefs[AI_REQUIRE_PIN_REVEAL] ?: true
                refreshAiFilterConfig()
                _multiReactionsEnabled.value = prefs[MULTI_REACTIONS_ENABLED] ?: false
                _reactionEmojis.value = prefs[REACTION_EMOJIS]
                    ?.split("\n")?.filter { it.isNotBlank() }?.take(MAX_REACTION_EMOJIS) ?: emptyList()
                // Normalise on load: earlier builds stored whatever the user typed,
                // so a scheme-less entry ("blossom.example.com") would be handed to
                // OkHttp verbatim and every upload failed before leaving the device.
                val storedServers = prefs[BLOSSOM_SERVERS]
                    ?.mapNotNull { BlossomServerUrl.normalize(it) }
                    ?.toSet()
                    .orEmpty()
                // Seed the defaults only on a genuine first run. Once the user has
                // saved a list, an empty set means "no servers", not "unset".
                val configured = prefs[BLOSSOM_SERVERS_CONFIGURED]
                    ?: storedServers.isNotEmpty()
                _blossomServers.value = if (configured) storedServers else BLOSSOM_DEFAULTS
                _blossomDefaultServer.value =
                    prefs[BLOSSOM_DEFAULT_SERVER]?.let { BlossomServerUrl.normalize(it) }
                        ?.takeIf { it in storedServers }
                _blossomCompress.value = prefs[BLOSSOM_COMPRESS] ?: true
                _blossomAudioCompress.value = prefs[BLOSSOM_AUDIO_COMPRESS] ?: false
                _blossomImageFormat.value = prefs[BLOSSOM_IMAGE_FORMAT]?.takeIf { it == "webp" } ?: "jpeg"
                _blossomVideoProfile.value = prefs[BLOSSOM_VIDEO_PROFILE]?.takeIf { it in setOf("smallest", "balanced", "higher_quality") } ?: "smallest"
                _blossomBeaverMode.value = prefs[BLOSSOM_BEAVER_MODE] ?: false
                _lightningZapsEnabled.value = prefs[LIGHTNING_ZAPS_ENABLED] ?: true
                _moneroXapsEnabled.value = prefs[MONERO_XAPS_ENABLED] ?: false
                _screenTimeEnabled.value = prefs[SCREEN_TIME_ENABLED] ?: false
                _screenTimeMinutes.value = prefs[SCREEN_TIME_MINUTES] ?: 120
                // Absence means first-run defaults; a stored empty set is intentional.
                val storedGlobal = prefs[GLOBAL_RELAYS]?.mapNotNull { normalizeGlobalRelay(it) }?.toSet()
                _globalRelays.value = storedGlobal ?: GLOBAL_RELAY_DEFAULTS
                val storedActive = prefs[GLOBAL_ACTIVE_RELAYS]?.mapNotNull { normalizeGlobalRelay(it) }?.toSet()
                _globalActiveRelays.value = storedActive?.intersect(_globalRelays.value) ?: _globalRelays.value
                _initialized.value = true
            }
        }
    }

    suspend fun setTorKillSwitch(enabled: Boolean) {
        _torKillSwitch.value = enabled
        dataStore.edit { it[TOR_KILL_SWITCH] = enabled }
    }

    suspend fun setTorEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TOR_ENABLED] = enabled
            prefs[TOR_EXPLICITLY_SET] = true
        }
    }

    /** Read cursor scoped to an account so switching identities cannot hide its unread rows. */
    fun lastViewedNotificationsAtFor(pubkey: String): kotlinx.coroutines.flow.Flow<Long> {
        val key = longPreferencesKey("notifications_last_read_${pubkey.take(64)}")
        return dataStore.data.map { prefs ->
            prefs[key] ?: run {
                val legacyOwner = prefs[LAST_VIEWED_NOTIFICATIONS_OWNER]
                if (legacyOwner == null || legacyOwner == pubkey) prefs[LAST_VIEWED_NOTIFICATIONS_AT] ?: 0L else 0L
            }
        }
    }

    suspend fun setLastViewedNotificationsAtFor(pubkey: String, epochSeconds: Long) {
        val key = longPreferencesKey("notifications_last_read_${pubkey.take(64)}")
        dataStore.edit { prefs ->
            prefs[key] = epochSeconds
            if (prefs[LAST_VIEWED_NOTIFICATIONS_OWNER] == null) prefs[LAST_VIEWED_NOTIFICATIONS_OWNER] = pubkey
            if (prefs[LAST_VIEWED_NOTIFICATIONS_OWNER] == pubkey) prefs[LAST_VIEWED_NOTIFICATIONS_AT] = epochSeconds
        }
    }

    suspend fun setLastViewedNotificationsAt(epochSeconds: Long) {
        dataStore.edit { it[LAST_VIEWED_NOTIFICATIONS_AT] = epochSeconds }
    }

    suspend fun setGlobalAutoLoadEnabled(enabled: Boolean) {
        _globalAutoLoadEnabled.value = enabled
        dataStore.edit { it[GLOBAL_AUTO_LOAD_ENABLED] = enabled }
    }

    suspend fun setGlobalAutoLoadIntervalMinutes(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 20)
        _globalAutoLoadIntervalMinutes.value = safeMinutes
        dataStore.edit { it[GLOBAL_AUTO_LOAD_INTERVAL_MINUTES] = safeMinutes }
    }

    suspend fun setRelayWorkLifecycleTestEnabled(enabled: Boolean) {
        _relayWorkLifecycleTestEnabled.value = enabled
        dataStore.edit { it[RELAY_WORK_LIFECYCLE_TEST] = enabled }
    }

    /** Clamps to 1..24 and persists, so the clock feed survives a restart. */
    suspend fun setClockFeedHours(hours: Int) {
        val safe = hours.coerceIn(1, 24)
        _clockFeedHours.value = safe
        dataStore.edit { it[CLOCK_FEED_HOURS] = safe }
    }

    suspend fun setConfirmExternalLinks(enabled: Boolean) {
        _confirmExternalLinks.value = enabled
        dataStore.edit { it[CONFIRM_LINKS] = enabled }
    }

    suspend fun setPinEnabled(enabled: Boolean) {
        dataStore.edit { it[PIN_ENABLED] = enabled }
        // Do not return while callers can still see a stale disabled PIN.
        pinEnabled.first { it == enabled }
    }

    suspend fun setPinAutoLockMinutes(minutes: Int) {
        val safe = minutes.coerceIn(1,30)
        _pinAutoLockMinutes.value = safe
        dataStore.edit { it[PIN_AUTO_LOCK_MINUTES] = safe }
    }

    suspend fun setPinLastUnlockMillis(millis: Long) {
        _pinLastUnlockMillis.value = millis
        dataStore.edit { it[PIN_LAST_UNLOCK_MILLIS] = millis }
    }

    suspend fun getPinAutoLockMinutes(): Int = dataStore.data.first()[PIN_AUTO_LOCK_MINUTES] ?: 5
    suspend fun getPinLastUnlockMillis(): Long = dataStore.data.first()[PIN_LAST_UNLOCK_MILLIS] ?: 0L

    suspend fun setAppPinKeypadScrambled(enabled: Boolean) {
        _appPinKeypadScrambled.value = enabled
        dataStore.edit { it[APP_PIN_KEYPAD_SCRAMBLED] = enabled }
    }

    suspend fun setPinHash(hash: String) {
        dataStore.edit { it[PIN_HASH] = hash }
    }

    suspend fun getPinEnabled(): Boolean =
        dataStore.data.first()[PIN_ENABLED] ?: false

    suspend fun getPinHash(): String? =
        dataStore.data.first()[PIN_HASH]

    suspend fun getDuressPinEnabled(): Boolean =
        dataStore.data.first()[DURESS_PIN_ENABLED] ?: false

    suspend fun getDuressPinHash(): String? =
        dataStore.data.first()[DURESS_PIN_HASH]

    suspend fun setDuressPinEnabled(enabled: Boolean) {
        dataStore.edit { it[DURESS_PIN_ENABLED] = enabled }
    }

    suspend fun setDuressPinHash(hash: String) {
        dataStore.edit { it[DURESS_PIN_HASH] = hash }
    }

    suspend fun setImageLoadMode(mode: ImageLoadMode) {
        dataStore.edit { it[IMAGE_LOAD_MODE] = mode.prefValue }
    }

    suspend fun setVideoQuality(quality: VideoQuality) {
        dataStore.edit { it[VIDEO_QUALITY] = quality.prefValue }
    }

    suspend fun setVideoPlaybackMode(mode: VideoPlaybackMode) {
        dataStore.edit { it[VIDEO_PLAYBACK_MODE] = mode.prefValue }
    }

    suspend fun setVideoThumbnails(enabled: Boolean) {
        dataStore.edit { it[VIDEO_THUMBNAILS] = enabled }
    }

    suspend fun setMediaBackgroundPlayback(enabled: Boolean) {
        _mediaBackgroundPlayback.value = enabled
        dataStore.edit { it[MEDIA_BACKGROUND_PLAYBACK] = enabled }
    }

    suspend fun setMediaFittedLayout(enabled: Boolean) {
        dataStore.edit { it[MEDIA_FITTED_LAYOUT] = enabled }
    }

    suspend fun setImageCacheLightweight(enabled: Boolean) {
        setCachePreset(if (enabled) CachePreset.COMPACT else CachePreset.BALANCED)
    }

    suspend fun setCachePreset(preset: CachePreset) {
        _cachePreset.value = preset
        _imageCacheLightweight.value = preset.isLightweightCompatible
        dataStore.edit {
            it[CACHE_PRESET] = preset.prefValue
            it[IMAGE_CACHE_LIGHTWEIGHT] = preset.isLightweightCompatible
        }
    }

    suspend fun setAvatarMode(mode: AvatarMode) {
        dataStore.edit { it[AVATAR_MODE] = mode.prefValue }
    }

    suspend fun setAvatarAnimated(animated: Boolean) {
        dataStore.edit { it[AVATAR_ANIMATED] = animated }
    }

    /** Persist the enabled notification-type filters (empty set = all on). */
    suspend fun setNotificationEnabledTypes(names: Set<String>) {
        dataStore.edit {
            it[NOTIFICATION_ENABLED_TYPES] = names
            // An explicit choice supersedes the one-time zap migration.
            it[NOTIFICATION_FILTERS_MIGRATED] = true
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.prefValue }
    }

    suspend fun setUiTheme(theme: UiTheme) {
        dataStore.edit { it[UI_THEME] = theme.prefValue }
    }

    suspend fun setUiDeclutterEnabled(enabled: Boolean) {
        _uiDeclutterEnabled.value = enabled
        dataStore.edit { it[UI_DECLUTTER_ENABLED] = enabled }
    }

    suspend fun setWriteAccountSwitcherStyle(style: WriteAccountSwitcherStyle) {
        _writeAccountSwitcherStyle.value = style
        dataStore.edit { it[WRITE_ACCOUNT_SWITCHER_STYLE] = style.name }
    }

    /** Custom accent color as "#RRGGBB", or null to use the default green. */
    suspend fun setAccentColor(hex: String?) {
        dataStore.edit { prefs ->
            if (hex == null) prefs.remove(ACCENT_COLOR)
            else prefs[ACCENT_COLOR] = hex
        }
    }

    suspend fun setScreenshotBlockEnabled(enabled: Boolean) {
        dataStore.edit { it[SCREENSHOT_BLOCK_ENABLED] = enabled }
    }

    suspend fun setToolboxToolOrder(order: List<String>) {
        _toolboxToolOrder.value = order
        dataStore.edit { it[TOOLBOX_TOOL_ORDER] = order.joinToString(",") }
    }

    suspend fun setToolboxScreenshotBlockEnabled(enabled: Boolean) {
        dataStore.edit { it[TOOLBOX_SCREENSHOT_BLOCK_ENABLED] = enabled }
    }

    /** Clear toolbox credentials as one atomic finalization after a successful wipe. */
    suspend fun clearToolboxSecurity() {
        dataStore.edit { prefs ->
            prefs.remove(TOOLBOX_PIN_ENABLED)
            prefs.remove(TOOLBOX_PIN_HASH)
            prefs.remove(TOOLBOX_DURESS_PIN_ENABLED)
            prefs.remove(TOOLBOX_DURESS_PIN_HASH)
            prefs.remove(TOOLBOX_SCREENSHOT_BLOCK_ENABLED)
        }
    }

    suspend fun getToolboxPinEnabled(): Boolean =
        dataStore.data.first()[TOOLBOX_PIN_ENABLED] ?: false

    suspend fun getToolboxPinHash(): String? =
        dataStore.data.first()[TOOLBOX_PIN_HASH]

    suspend fun setToolboxPinEnabled(enabled: Boolean) {
        dataStore.edit { it[TOOLBOX_PIN_ENABLED] = enabled }
    }

    suspend fun setToolboxPinAutoLockMinutes(minutes: Int) {
        val safe = minutes.coerceIn(1,30)
        _toolboxPinAutoLockMinutes.value = safe
        dataStore.edit { it[TOOLBOX_PIN_AUTO_LOCK_MINUTES] = safe }
    }

    suspend fun setToolboxPinLastUnlockMillis(millis: Long) {
        _toolboxPinLastUnlockMillis.value = millis
        dataStore.edit { it[TOOLBOX_PIN_LAST_UNLOCK_MILLIS] = millis }
    }

    suspend fun getToolboxPinAutoLockMinutes(): Int = dataStore.data.first()[TOOLBOX_PIN_AUTO_LOCK_MINUTES] ?: 5
    suspend fun getToolboxPinLastUnlockMillis(): Long = dataStore.data.first()[TOOLBOX_PIN_LAST_UNLOCK_MILLIS] ?: 0L

    suspend fun setToolboxPinKeypadScrambled(enabled: Boolean) {
        _toolboxPinKeypadScrambled.value = enabled
        dataStore.edit { it[TOOLBOX_PIN_KEYPAD_SCRAMBLED] = enabled }
    }

    suspend fun setToolboxPinHash(hash: String) {
        dataStore.edit { it[TOOLBOX_PIN_HASH] = hash }
    }

    suspend fun getToolboxDuressPinEnabled(): Boolean =
        dataStore.data.first()[TOOLBOX_DURESS_PIN_ENABLED] ?: false

    suspend fun getToolboxDuressPinHash(): String? =
        dataStore.data.first()[TOOLBOX_DURESS_PIN_HASH]

    suspend fun setToolboxDuressPinEnabled(enabled: Boolean) {
        dataStore.edit { it[TOOLBOX_DURESS_PIN_ENABLED] = enabled }
    }

    suspend fun setToolboxDuressPinHash(hash: String) {
        dataStore.edit { it[TOOLBOX_DURESS_PIN_HASH] = hash }
    }

    suspend fun setBlockedPubkeys(pubkeys: Set<String>) {
        _blockedPubkeys.value = pubkeys
        dataStore.edit { it[BLOCKED_PUBKEYS] = pubkeys }
    }

    suspend fun getParentalPinEnabled(): Boolean =
        dataStore.data.first()[PARENTAL_PIN_ENABLED] ?: false

    suspend fun getParentalPinHash(): String? =
        dataStore.data.first()[PARENTAL_PIN_HASH]

    suspend fun setParentalPinEnabled(enabled: Boolean) {
        _parentalPinEnabled.value = enabled
        refreshAiFilterConfig()
        dataStore.edit { it[PARENTAL_PIN_ENABLED] = enabled }
    }

    suspend fun setParentalPinHash(hash: String) {
        dataStore.edit { it[PARENTAL_PIN_HASH] = hash }
    }

    // ── Blossom media uploads ────────────────────────────────────────────────

    suspend fun setBlossomServers(servers: Set<String>) {
        _blossomServers.value = servers
        dataStore.edit {
            it[BLOSSOM_SERVERS] = servers
            // Marks the list as configured, so an empty set survives a restart
            // instead of being replaced by the defaults.
            it[BLOSSOM_SERVERS_CONFIGURED] = true
        }
    }

    suspend fun addBlossomServer(url: String) {
        // Accepts what people actually type: "blossom.example.com" gets an
        // https:// scheme, trailing slashes are dropped, junk is ignored.
        val normalized = BlossomServerUrl.normalize(url) ?: return
        val next = (_blossomServers.value + normalized)
        _blossomServers.value = next
        dataStore.edit {
            it[BLOSSOM_SERVERS] = next
            it[BLOSSOM_SERVERS_CONFIGURED] = true
        }
    }

    suspend fun removeBlossomServer(url: String) {
        val next = _blossomServers.value - url
        _blossomServers.value = next
        dataStore.edit {
            it[BLOSSOM_SERVERS] = next
            it[BLOSSOM_SERVERS_CONFIGURED] = true
        }
        if (_blossomDefaultServer.value == url) {
            _blossomDefaultServer.value = null
            dataStore.edit { it.remove(BLOSSOM_DEFAULT_SERVER) }
        }
    }

    suspend fun setBlossomDefaultServer(url: String?) {
        _blossomDefaultServer.value = url
        dataStore.edit {
            if (url == null) it.remove(BLOSSOM_DEFAULT_SERVER)
            else it[BLOSSOM_DEFAULT_SERVER] = url
        }
    }

    suspend fun setBlossomCompress(enabled: Boolean) {
        _blossomCompress.value = enabled
        dataStore.edit { it[BLOSSOM_COMPRESS] = enabled }
    }

    suspend fun setBlossomImageFormat(format: String) {
        val safe = if (format == "webp") "webp" else "jpeg"
        _blossomImageFormat.value = safe
        dataStore.edit { it[BLOSSOM_IMAGE_FORMAT] = safe }
    }

    suspend fun setBlossomVideoProfile(profile: String) {
        val safe = profile.takeIf { it in setOf("smallest", "balanced", "higher_quality") } ?: "smallest"
        _blossomVideoProfile.value = safe
        dataStore.edit { it[BLOSSOM_VIDEO_PROFILE] = safe }
    }

    suspend fun setBlossomAudioCompress(enabled: Boolean) {
        _blossomAudioCompress.value = enabled
        dataStore.edit { it[BLOSSOM_AUDIO_COMPRESS] = enabled }
    }

    suspend fun setBlossomBeaverMode(enabled: Boolean) {
        _blossomBeaverMode.value = enabled
        dataStore.edit { it[BLOSSOM_BEAVER_MODE] = enabled }
    }

    suspend fun setNoteMenuModerationEnabled(enabled: Boolean) {
        _noteMenuModerationEnabled.value = enabled
        dataStore.edit { it[NOTE_MENU_MODERATION] = enabled }
    }

    suspend fun setClientTagEnabled(enabled: Boolean) {
        _clientTagEnabled.value = enabled
        dataStore.edit { it[CLIENT_TAG_ENABLED] = enabled }
    }

    // ── External-wallet payments ────────────────────────────────────────────

    suspend fun setLightningZapsEnabled(enabled: Boolean) {
        _lightningZapsEnabled.value = enabled
        dataStore.edit { it[LIGHTNING_ZAPS_ENABLED] = enabled }
    }

    suspend fun setMoneroXapsEnabled(enabled: Boolean) {
        _moneroXapsEnabled.value = enabled
        dataStore.edit { it[MONERO_XAPS_ENABLED] = enabled }
    }

    /** Wipes removed wallet connection and payment preferences on upgrade. */
    private suspend fun migrateRemovedNwcPreferences() {
        dataStore.edit { prefs ->
            prefs.remove(LEGACY_NWC_ZAPS_ENABLED)
            prefs.remove(LEGACY_NWC_ZAP_AMOUNT_SATS)
            prefs.remove(LEGACY_NWC_ZAP_AMOUNTS)
            prefs.remove(LEGACY_NWC_USER_DISCONNECTED)
            prefs.remove(LEGACY_NWC_WALLET_PUBKEY)
            prefs.remove(LEGACY_NWC_RELAY_URLS)
            prefs.remove(LEGACY_NWC_CLIENT_PUBKEY)
            prefs.remove(LEGACY_NWC_ENCRYPTED_SECRET)
            prefs.remove(LEGACY_NWC_LUD16)
            prefs.remove(LEGACY_NWC_PAID_ZAP_IDS)
            prefs.remove(LEGACY_NWC_UNCERTAIN_ZAP_IDS)
            // Wipe old preset keys (now handled via NIP-A3)
            prefs.remove(LIGHTNING_ZAP_AMOUNT_SATS)
            prefs.remove(LIGHTNING_ZAP_AMOUNTS)
            prefs.remove(LEGACY_NWC_ZAPS_ENABLED)
        }
    }

    // ── Screen time (parental) ───────────────────────────────────────────────

    suspend fun setScreenTimeEnabled(enabled: Boolean) {
        _screenTimeEnabled.value = enabled
        dataStore.edit { it[SCREEN_TIME_ENABLED] = enabled }
    }

    suspend fun setScreenTimeMinutes(minutes: Int) {
        _screenTimeMinutes.value = minutes
        dataStore.edit { it[SCREEN_TIME_MINUTES] = minutes }
    }

    /** Today's already-used screen time in seconds (rolls over at midnight). */
    suspend fun getScreenTimeUsedSeconds(): Long {
        val today = java.time.LocalDate.now().toString()
        val date = dataStore.data.first()[SCREEN_TIME_DATE]
        val used = dataStore.data.first()[SCREEN_TIME_USED_SECONDS] ?: 0L
        return if (date == today) used else 0L
    }

    suspend fun addScreenTimeSeconds(seconds: Long) {
        if (seconds <= 0L) return
        val today = java.time.LocalDate.now().toString()
        dataStore.edit { prefs ->
            val prev = if (prefs[SCREEN_TIME_DATE] == today) prefs[SCREEN_TIME_USED_SECONDS] ?: 0L else 0L
            prefs[SCREEN_TIME_DATE] = today
            prefs[SCREEN_TIME_USED_SECONDS] = prev + seconds
        }
    }

    /** Parental unlock grace: until when (epoch millis) the app stays open. */
    suspend fun getScreenTimeGraceUntil(): Long =
        dataStore.data.first()[SCREEN_TIME_GRACE_UNTIL] ?: 0L

    suspend fun setScreenTimeGraceUntil(epochMillis: Long) {
        dataStore.edit { it[SCREEN_TIME_GRACE_UNTIL] = epochMillis }
    }

    suspend fun toggleBlockPubkey(pubkey: String) {
        val current = _blockedPubkeys.value
        val next = if (pubkey in current) current - pubkey else current + pubkey
        _blockedPubkeys.value = next
        dataStore.edit { it[BLOCKED_PUBKEYS] = next }
    }

    // Filter words persist as "w:<word>" (whole word) / "a:<word>" (anywhere).
    // Entries stored before match modes existed have no prefix and migrate to
    // whole-word matching, the new default.
    private fun encodeFilterWord(word: FilterWord): String =
        (if (word.mode == WordMatchMode.ANYWHERE) "a:" else "w:") + word.word

    private fun decodeFilterWord(stored: String): FilterWord = when {
        stored.startsWith("a:") -> FilterWord(stored.drop(2), WordMatchMode.ANYWHERE)
        stored.startsWith("w:") -> FilterWord(stored.drop(2), WordMatchMode.WHOLE_WORD)
        else -> FilterWord(stored, WordMatchMode.WHOLE_WORD)
    }

    suspend fun setNsfwMode(mode: NsfwMode) {
        _nsfwMode.value = mode
        dataStore.edit { it[NSFW_MODE] = mode.name }
    }

    suspend fun setLookalikeFilterOn(enabled: Boolean) {
        _lookalikeFilterOn.value = enabled
        dataStore.edit { it[LOOKALIKE_FILTER_ON] = enabled }
    }

    suspend fun setTemplateFilterOn(enabled: Boolean) {
        _templateFilterOn.value = enabled
        dataStore.edit { it[TEMPLATE_FILTER_ON] = enabled }
    }

    suspend fun setAiNsfwMode(mode: NsfwMode) {
        _aiNsfwMode.value = mode
        refreshAiFilterConfig()
        dataStore.edit { it[AI_NSFW_MODE] = mode.name }
    }

    suspend fun setAiSensitivity(sensitivity: social.tbone.ai.AiSensitivity) {
        _aiSensitivity.value = sensitivity
        refreshAiFilterConfig()
        dataStore.edit { it[AI_SENSITIVITY] = sensitivity.key }
    }

    suspend fun setAiScanMode(mode: social.tbone.ai.AiScanMode) {
        _aiScanMode.value = mode
        refreshAiFilterConfig()
        dataStore.edit { it[AI_SCAN_MODE] = mode.key }
    }

    suspend fun setAiScanAvatars(enabled: Boolean) {
        _aiScanAvatars.value = enabled
        refreshAiFilterConfig()
        dataStore.edit { it[AI_SCAN_AVATARS] = enabled }
    }

    suspend fun setAiScanBanners(enabled: Boolean) {
        _aiScanBanners.value = enabled
        refreshAiFilterConfig()
        dataStore.edit { it[AI_SCAN_BANNERS] = enabled }
    }

    suspend fun setAiExemptFollows(enabled: Boolean) {
        _aiExemptFollows.value = enabled
        refreshAiFilterConfig()
        dataStore.edit { it[AI_EXEMPT_FOLLOWS] = enabled }
    }

    suspend fun setAiRequirePinToReveal(enabled: Boolean) {
        _aiRequirePinToReveal.value = enabled
        refreshAiFilterConfig()
        dataStore.edit { it[AI_REQUIRE_PIN_REVEAL] = enabled }
    }

    suspend fun setBleepWords(words: Set<FilterWord>) {
        _bleepWords.value = words
        dataStore.edit { it[BLEEP_WORDS] = words.map(::encodeFilterWord).toSet() }
    }

    suspend fun addBleepWord(word: String, mode: WordMatchMode = WordMatchMode.WHOLE_WORD) {
        val cleaned = word.trim().lowercase()
        if (cleaned.isEmpty()) return
        val next = _bleepWords.value.filterNot { it.word == cleaned }.toSet() + FilterWord(cleaned, mode)
        _bleepWords.value = next
        dataStore.edit { it[BLEEP_WORDS] = next.map(::encodeFilterWord).toSet() }
    }

    suspend fun removeBleepWord(word: FilterWord) {
        val next = _bleepWords.value - word
        _bleepWords.value = next
        dataStore.edit { it[BLEEP_WORDS] = next.map(::encodeFilterWord).toSet() }
    }

    suspend fun setBleepWordMode(word: FilterWord, mode: WordMatchMode) {
        val next = _bleepWords.value - word + FilterWord(word.word, mode)
        _bleepWords.value = next
        dataStore.edit { it[BLEEP_WORDS] = next.map(::encodeFilterWord).toSet() }
    }

    suspend fun setHideWords(words: Set<FilterWord>) {
        _hideWords.value = words
        dataStore.edit { it[HIDE_WORDS] = words.map(::encodeFilterWord).toSet() }
    }

    suspend fun addHideWord(word: String, mode: WordMatchMode = WordMatchMode.WHOLE_WORD) {
        val cleaned = word.trim().lowercase()
        if (cleaned.isEmpty()) return
        val next = _hideWords.value.filterNot { it.word == cleaned }.toSet() + FilterWord(cleaned, mode)
        _hideWords.value = next
        dataStore.edit { it[HIDE_WORDS] = next.map(::encodeFilterWord).toSet() }
    }

    suspend fun removeHideWord(word: FilterWord) {
        val next = _hideWords.value - word
        _hideWords.value = next
        dataStore.edit { it[HIDE_WORDS] = next.map(::encodeFilterWord).toSet() }
    }

    suspend fun setHideWordMode(word: FilterWord, mode: WordMatchMode) {
        val next = _hideWords.value - word + FilterWord(word.word, mode)
        _hideWords.value = next
        dataStore.edit { it[HIDE_WORDS] = next.map(::encodeFilterWord).toSet() }
    }

    suspend fun setFollowersEnabled(enabled: Boolean) {
        _followersEnabled.value = enabled
        dataStore.edit { it[FOLLOWERS_ENABLED] = enabled }
    }

    suspend fun setFollowersDisclaimerShown(shown: Boolean) {
        _followersDisclaimerShown.value = shown
        dataStore.edit { it[FOLLOWERS_DISCLAIMER_SHOWN] = shown }
    }

    // ── Stealth: notepad front ────────────────────────────────────────────────

    suspend fun setNotepadFrontEnabled(enabled: Boolean) {
        _notepadFrontEnabled.value = enabled
        dataStore.edit { it[NOTEPAD_FRONT_ENABLED] = enabled }
        // Keep current session unlocked so enabling doesn't immediately hide
        // the full app — stealth only takes effect after the process restarts.
        if (enabled) _decoyUnlocked.value = true else _decoyUnlocked.value = false
    }

    suspend fun setNotepadFrontDisclaimerShown(shown: Boolean) {
        _notepadFrontDisclaimerShown.value = shown
        dataStore.edit { it[NOTEPAD_FRONT_DISCLAIMER_SHOWN] = shown }
    }

    /**
     * Removes all geohash identity data: saved channels, the posting nickname
     * and the per-install identity seed. Used by the toolbox duress wipe so a
     * wiped device can't be re-identified through its geohash identity.
     */
    suspend fun clearGeohashData() {
        _geohashChannels.value = emptyList()
        _geohashNickname.value = ""
        dataStore.edit { prefs ->
            prefs.remove(GEOHASH_CHANNELS)
            prefs.remove(GEOHASH_NICKNAME)
            prefs.remove(GEOHASH_IDENTITY_SEED)
        }
    }

    suspend fun setGeohashChannels(entries: List<GeohashChannelEntry>) {
        _geohashChannels.value = entries
        dataStore.edit { it[GEOHASH_CHANNELS] = GeohashChannelStore.encode(entries) }
    }

    /** Read committed preferences, not the eventually updated presentation flow. */
    suspend fun getGeohashCacheMillis(): Long =
        dataStore.data.first()[GEOHASH_CACHE_MILLIS]?.takeIf { it in GEOHASH_CACHE_OPTIONS } ?: 0L

    suspend fun setGeohashCacheMillis(millis: Long) {
        require(millis in GEOHASH_CACHE_OPTIONS)
        _geohashCacheMillis.value = millis
        dataStore.edit { it[GEOHASH_CACHE_MILLIS] = millis }
    }

    suspend fun setGeohashNickname(name: String) {
        _geohashNickname.value = name
        dataStore.edit { it[GEOHASH_NICKNAME] = name }
    }

    /** Returns the persistent geohash identity seed (32 random bytes), creating it if absent. */
    suspend fun geohashIdentitySeed(): ByteArray {
        val existing = dataStore.data.first()[GEOHASH_IDENTITY_SEED]?.let {
            runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull()
        }?.takeIf { it.size == 32 }
        if (existing != null) return existing
        var result: ByteArray? = null
        dataStore.edit { prefs ->
            val existing = prefs[GEOHASH_IDENTITY_SEED]?.let {
                runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull()
            }?.takeIf { it.size == 32 }
            val seed = existing ?: ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
            if (existing == null) prefs[GEOHASH_IDENTITY_SEED] = java.util.Base64.getEncoder().encodeToString(seed)
            result = seed
        }
        return checkNotNull(result)
    }

    // ── Global relays (separate from personal relay list) ───────────────────

    private fun normalizeGlobalRelay(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "wss" && scheme != "ws") return null
        if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
        return trimmed
    }

    private fun Preferences.globalConfigured(): Set<String> =
        this[GLOBAL_RELAYS]?.mapNotNull { normalizeGlobalRelay(it) }?.toSet() ?: GLOBAL_RELAY_DEFAULTS

    private fun Preferences.globalEnabled(configured: Set<String>): Set<String> =
        this[GLOBAL_ACTIVE_RELAYS]?.mapNotNull { normalizeGlobalRelay(it) }?.toSet()?.intersect(configured) ?: configured

    suspend fun setGlobalRelays(relays: Set<String>) {
        val next = relays.mapNotNull { normalizeGlobalRelay(it) }.toSet()
        dataStore.edit { prefs ->
            val active = prefs.globalEnabled(prefs.globalConfigured()).intersect(next)
            prefs[GLOBAL_RELAYS] = next
            prefs[GLOBAL_ACTIVE_RELAYS] = active
        }
    }

    suspend fun addGlobalRelay(url: String) {
        val normalized = normalizeGlobalRelay(url) ?: return
        dataStore.edit { prefs ->
            val current = prefs.globalConfigured()
            if (normalized !in current) {
                prefs[GLOBAL_RELAYS] = current + normalized
                prefs[GLOBAL_ACTIVE_RELAYS] = prefs.globalEnabled(current) + normalized
            }
        }
    }

    suspend fun removeGlobalRelay(url: String) {
        val normalized = normalizeGlobalRelay(url) ?: return
        dataStore.edit { prefs ->
            val current = prefs.globalConfigured()
            prefs[GLOBAL_RELAYS] = current - normalized
            prefs[GLOBAL_ACTIVE_RELAYS] = prefs.globalEnabled(current) - normalized
        }
    }

    suspend fun setGlobalActiveRelays(active: Set<String>) {
        val normalized = active.mapNotNull { normalizeGlobalRelay(it) }.toSet()
        dataStore.edit { prefs -> prefs[GLOBAL_ACTIVE_RELAYS] = normalized.intersect(prefs.globalConfigured()) }
    }

    suspend fun toggleGlobalRelayActive(url: String) {
        val normalized = normalizeGlobalRelay(url) ?: return
        dataStore.edit { prefs ->
            val current = prefs.globalConfigured()
            if (normalized in current) {
                val active = prefs.globalEnabled(current)
                prefs[GLOBAL_ACTIVE_RELAYS] = if (normalized in active) active - normalized else active + normalized
            }
        }
    }

    suspend fun soloGlobalRelay(url: String) {
        val normalized = normalizeGlobalRelay(url) ?: return
        dataStore.edit { prefs ->
            if (normalized in prefs.globalConfigured()) prefs[GLOBAL_ACTIVE_RELAYS] = setOf(normalized)
        }
    }

    suspend fun enableAllGlobalRelays() {
        dataStore.edit { prefs -> prefs[GLOBAL_ACTIVE_RELAYS] = prefs.globalConfigured() }
    }

    suspend fun resetGlobalRelays() {
        dataStore.edit { prefs ->
            prefs[GLOBAL_RELAYS] = GLOBAL_RELAY_DEFAULTS
            prefs[GLOBAL_ACTIVE_RELAYS] = GLOBAL_RELAY_DEFAULTS
        }
    }

    suspend fun setFollowRelayHintsForMissingNotes(enabled: Boolean) {
        _followRelayHintsForMissingNotes.value = enabled
        dataStore.edit { it[FOLLOW_RELAY_HINTS_MISSING_NOTES] = enabled }
    }

    suspend fun setFediverseBridgeRelaysEnabled(enabled: Boolean) {
        _fediverseBridgeRelaysEnabled.value = enabled
        dataStore.edit { it[FEDIVERSE_BRIDGE_RELAYS_ENABLED] = enabled }
    }

    suspend fun setBrainstormSearchEnabled(enabled: Boolean) {
        _brainstormSearchEnabled.value = enabled
        dataStore.edit { it[BRAINSTORM_SEARCH_ENABLED] = enabled }
    }

    suspend fun setBrainstormPersonalObserver(enabled: Boolean) {
        _brainstormPersonalObserver.value = enabled
        dataStore.edit { it[BRAINSTORM_PERSONAL_OBSERVER] = enabled }
    }

}


/**
 * Names of every notification filter, mirroring `NotifFilter` in the UI layer.
 *
 * The settings layer must not depend on a UI enum, so the one place that needs
 * to know "the full default set" keeps its own list. `NotifFilterTest` asserts
 * the two lists agree, so a new filter cannot be added to one and forgotten in
 * the other — which is exactly how zaps went missing.
 */
object NotifFilterNames {
    const val REPLIES = "REPLIES"
    const val REACTIONS = "REACTIONS"
    const val REPOSTS = "REPOSTS"
    const val MENTIONS = "MENTIONS"
    const val VOTES = "VOTES"
    const val ZAPS = "ZAPS"
    const val STEAKS = "STEAKS"
    const val CALENDAR = "CALENDAR"

    /** Every filter enabled — the state a brand-new install starts in. */
    val ALL: Set<String> = setOf(REPLIES, REACTIONS, REPOSTS, MENTIONS, VOTES, ZAPS, STEAKS, CALENDAR)
}
