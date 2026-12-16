package social.tbone.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.youniversal.theme.youniversalHighContrast
import androidx.compose.ui.graphics.luminance
import dev.youniversal.theme.YouniversalTheme
import dev.youniversal.theme.YouniversalThemeState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import social.tbone.settings.AppSettings
import social.tbone.settings.ThemeMode
import social.tbone.settings.UiTheme
import javax.inject.Inject
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import social.tbone.account.AccountRepository

/**
 * Reads the persisted theme + accent and applies them around the app content.
 * Lives at the activity root so a change anywhere re-themes everything.
 *
 * Supports three engines: the original Bony theme, the Youniversal design
 * system, and Meadowmark (see social.tbone.ui.meadowmark). When Youniversal is selected the whole composition is wrapped
 * in [YouniversalTheme]; otherwise the classic [BonyTheme] is used. Legacy
 * screens that still read `BonyColors.*` remain correct in Youniversal mode
 * because we mirror the Material scheme into `BonyColors` via `applyYouniversal`.
 */
@Composable
fun ThemeHost(content: @Composable () -> Unit) {
    val viewModel: ThemeViewModel = hiltViewModel()
    val context = LocalContext.current
    DisposableEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = viewModel.refreshLocalDate()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    val uiTheme by viewModel.uiTheme.collectAsStateWithLifecycle()
    val mode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accentHex by viewModel.accentColor.collectAsStateWithLifecycle()
    val holiday by viewModel.holidays.config.collectAsStateWithLifecycle()
    val localDate by viewModel.localDate.collectAsStateWithLifecycle()
    val activePubkey by viewModel.activePubkey.collectAsStateWithLifecycle()
    val meadowmarkVisible = SeasonalThemeSchedule.isMeadowmarkVisible(localDate, activePubkey)
    val seasonalAccess = SeasonalThemeAccess(localDate, meadowmarkVisible)
    val resolvedUiTheme = if (uiTheme == UiTheme.MEADOWMARK && !meadowmarkVisible) UiTheme.BONY else uiTheme
    val effectiveHoliday = holiday.takeIf { SeasonalThemeSchedule.isChristmasVisible(localDate) } ?: HolidayConfig()
    val youniversalState = viewModel.youniversalState
    // Observe the persisted font choice at the root too, so explicit BonyType
    // styles used by legacy screens track Youniversal typography app-wide.
    val youniversalFontFamily = youniversalState.fontOption.fontFamily

    androidx.compose.runtime.SideEffect {
        BonyType.setYouniversalFontFamily(
            when (resolvedUiTheme) {
                UiTheme.YOUNIVERSAL -> youniversalFontFamily
                UiTheme.MEADOWMARK -> social.tbone.ui.meadowmark.MeadowmarkContentFont
                UiTheme.BONY -> null
            },
        )
    }

    // Keep Youniversal's own enabled flag in sync with the app's UiTheme
    // so selecting YOUNIVERSAL in settings actually lights up the engine.
    androidx.compose.runtime.LaunchedEffect(resolvedUiTheme) {
        youniversalState.setEnabled(resolvedUiTheme == UiTheme.YOUNIVERSAL)
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalSeasonalThemeAccess provides seasonalAccess) {
    if (resolvedUiTheme == UiTheme.YOUNIVERSAL) {
        // Youniversal is the primary engine; its fallback is the Bony theme so
        // any Youniversal component rendered while disabled still has a valid
        // MaterialTheme. We also mirror its resolved scheme into BonyColors for
        // backwards-compat with the 200+ places that read BonyColors directly.
        YouniversalTheme(
            backgroundStyle = effectiveHoliday.style?.let { if (it.dark) dev.youniversal.theme.YouniversalBackgroundStyle.Dark else dev.youniversal.theme.YouniversalBackgroundStyle.Cream } ?: youniversalState.backgroundStyle,
            dynamicColor = youniversalState.dynamicColor,
            contrast = youniversalState.contrast,
            accentSeed = youniversalState.accentSeed,
            cornerScale = youniversalState.cornerScale,
            fontScale = youniversalState.fontScale,
            fontFamily = youniversalState.fontOption.fontFamily,
            animateTransitions = youniversalState.animateTransitions,
            enabled = true,
            styleSystemBars = false,
            fallback = { fallbackContent ->
                BonyTheme(mode = mode, accent = parseHexColor(accentHex)) {
                    fallbackContent()
                }
            },
        ) {
            // Bridge: keep BonyColors in sync with the Youniversal scheme so
            // old UI (BonyColors.Bg etc.) matches Youniversal's palette.
            val seasonal = effectiveHoliday.style?.scheme()?.let {
                if (youniversalState.contrast == dev.youniversal.theme.YouniversalContrast.High)
                    it.youniversalHighContrast(effectiveHoliday.style!!.dark) else it
            }
            val scheme = seasonal ?: MaterialTheme.colorScheme
            dev.youniversal.theme.YouniversalSystemBars(darkIcons = scheme.background.luminance() > .179f)
            androidx.compose.runtime.SideEffect {
                if (effectiveHoliday.style != null) BonyColors.applyHoliday(effectiveHoliday.style!!, scheme) else BonyColors.applyYouniversal(scheme)
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalHolidayStyle provides effectiveHoliday.style) {
                MaterialTheme(colorScheme = scheme) { content() }
            }
        }
    } else if (resolvedUiTheme == UiTheme.MEADOWMARK) {
        // Third, fully separate engine. Mirrors its palette into BonyColors the
        // same way Youniversal does, from inside its own adapter.
        social.tbone.ui.meadowmark.MeadowmarkHost(state = viewModel.meadowmarkState) {
            content()
        }
    } else {
        androidx.compose.runtime.CompositionLocalProvider(LocalHolidayStyle provides effectiveHoliday.style) {
            BonyTheme(mode = mode, accent = parseHexColor(accentHex), holiday = effectiveHoliday.style) { content() }
        }
    }
    }
}

/** Backwards-compat alias — some call sites still import ThemeHost. */
@Composable
fun AppThemeHost(content: @Composable () -> Unit) = ThemeHost(content)

/** Host-level access to the theme preferences so the whole app re-themes. */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val appSettings: AppSettings,
    private val accountRepository: AccountRepository,
    val youniversalState: YouniversalThemeState,
    val holidays: HolidaySettings,
    val meadowmarkState: dev.meadowmark.theme.MeadowmarkThemeState,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = appSettings.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.DARK)

    /** Custom accent as "#RRGGBB", or null for the default green. */
    val accentColor: StateFlow<String?> = appSettings.accentColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiTheme: StateFlow<UiTheme> = appSettings.uiTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiTheme.BONY)

    val activePubkey: StateFlow<String?> = accountRepository.activeAccount
        .map { it?.pubkey }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val mutableLocalDate = MutableStateFlow(LocalDate.now())
    val localDate: StateFlow<LocalDate> = mutableLocalDate.asStateFlow()

    /** Called for OS clock/time-zone changes; also reevaluated at local midnight. */
    fun refreshLocalDate() { mutableLocalDate.value = LocalDate.now() }

    init {
        viewModelScope.launch {
            while (true) {
                refreshLocalDate()
                val now = ZonedDateTime.now()
                val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                delay(Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1L))
            }
        }
    }

    val uiDeclutterEnabled: StateFlow<Boolean> = appSettings.uiDeclutterEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setUiDeclutterEnabled(enabled: Boolean) {
        viewModelScope.launch { appSettings.setUiDeclutterEnabled(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { appSettings.setThemeMode(mode) }
    }

    fun setAccentColor(hex: String?) {
        viewModelScope.launch { appSettings.setAccentColor(hex) }
    }

    init {
        // Bridge UiTheme → YouniversalThemeState.enabled so the persisted
        // Youniversal flag doesn't get stuck false after launch before
        // DataStore emits.
        viewModelScope.launch {
            appSettings.uiTheme.collect { theme ->
                youniversalState.setEnabled(theme == UiTheme.YOUNIVERSAL)
            }
        }
    }

    fun setUiTheme(theme: UiTheme) {
        viewModelScope.launch {
            appSettings.setUiTheme(theme)
            youniversalState.setEnabled(theme == UiTheme.YOUNIVERSAL)
        }
    }
}
