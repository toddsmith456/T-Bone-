package social.tbone.ui.theme

import androidx.compose.material3.ColorScheme
import dev.youniversal.theme.YouniversalContrast
import dev.youniversal.theme.YouniversalMotion
import dev.youniversal.theme.YouniversalTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import social.tbone.R
import social.tbone.settings.ThemeMode
import kotlin.math.roundToInt

/**
 * The T-bone palette, as live Compose state.
 *
 * Every screen reads these colors during composition, so switching theme mode
 * or the accent color re-composes the whole app instantly. The values are
 * applied by [BonyTheme] (and at startup by BonyApp); nothing else writes them.
 *
 * Only the accent family (green by default) is user-customizable — everything
 * else comes from the chosen light / dark / cream palette.
 */
object BonyColors {
    var Bg by mutableStateOf(Color(0xFF0A0A0A))
        private set
    var Surface by mutableStateOf(Color(0xFF0F0F0E))
        private set
    var SurfaceAlt by mutableStateOf(Color(0xFF0D0D0C))
        private set
    var Rule by mutableStateOf(Color(0xFF2A2826))
        private set
    var RuleStrong by mutableStateOf(Color(0xFF3A3733))
        private set
    var Text by mutableStateOf(Color(0xFFE8E6DF))
        private set
    var TextDim by mutableStateOf(Color(0xFF9A968D))
        private set
    var TextMute by mutableStateOf(Color(0xFF6B6862))
        private set
    var Warn by mutableStateOf(Color(0xFFE89A4A))
        private set
    var WarnDim by mutableStateOf(Color(0xFF7A5028))
        private set
    var WarnBg by mutableStateOf(Color(0x0FE89A4A))
        private set
    var Danger by mutableStateOf(Color(0xFFD96A5A))
        private set
    var Link by mutableStateOf(Color(0xFF82C8FF))
        private set

    /**
     * Greentext colour for lines starting with `>`. Bright matrix green on
     * dark backgrounds; a deeper green on light/cream backgrounds so the
     * text stays readable. Updated with the palette in [applyMode] and
     * [applyYouniversal].
     */
    var GreenText by mutableStateOf(Color(0xFF33FF66))
        private set

    /** The accent color — green by default, user-customizable via Settings. */
    var Accent by mutableStateOf(Color(0xFF7FDE6B))
        private set

    /** Darker variant of the accent (borders, secondary accents). */
    val AccentDim: Color get() = lerpColor(Accent, Color.Black, 0.5f)

    /** Very translucent accent (highlight backgrounds). */
    val AccentBg: Color get() = Accent.copy(alpha = 10f / 255f)

    /** Default accent color (the original Bony green). */
    val DefaultAccent: Color get() = Color(0xFF7FDE6B)

    /** Applies the base palette for a theme mode (does not touch the accent). */
    fun applyMode(mode: ThemeMode) {
        when (mode) {
            ThemeMode.LIGHT -> {
                Bg = Color(0xFFF7F6F3)
                Surface = Color(0xFFFFFFFF)
                SurfaceAlt = Color(0xFFF0EFEB)
                Rule = Color(0xFFE2E0DA)
                RuleStrong = Color(0xFFC9C6BF)
                Text = Color(0xFF1C1B19)
                TextDim = Color(0xFF55534D)
                TextMute = Color(0xFF8A8780)
                Warn = Color(0xFFB26A1F)
                WarnDim = Color(0xFF8A5318)
                WarnBg = Color(0x14E89A4A)
                Danger = Color(0xFFC74B3D)
                Link = Color(0xFF1E6FB8)
                GreenText = Color(0xFF1B7A2E)
            }
            ThemeMode.DARK -> {
                Bg = Color(0xFF0A0A0A)
                Surface = Color(0xFF0F0F0E)
                SurfaceAlt = Color(0xFF0D0D0C)
                Rule = Color(0xFF2A2826)
                RuleStrong = Color(0xFF3A3733)
                Text = Color(0xFFE8E6DF)
                TextDim = Color(0xFF9A968D)
                TextMute = Color(0xFF6B6862)
                Warn = Color(0xFFE89A4A)
                WarnDim = Color(0xFF7A5028)
                WarnBg = Color(0x0FE89A4A)
                Danger = Color(0xFFD96A5A)
                Link = Color(0xFF82C8FF)
                GreenText = Color(0xFF33FF66)
            }
            ThemeMode.CREAM -> {
                // Dimmed warm cream — an old book page, muted several steps
                // down from the original so it's easy on the eyes.
                Bg = Color(0xFFD9CEB0)
                Surface = Color(0xFFE1D7BB)
                SurfaceAlt = Color(0xFFD0C3A1)
                Rule = Color(0xFFB8A987)
                RuleStrong = Color(0xFF9E8D68)
                Text = Color(0xFF262015)
                TextDim = Color(0xFF4B422D)
                TextMute = Color(0xFF6A5E44)
                Warn = Color(0xFFA8641B)
                WarnDim = Color(0xFF7D4B14)
                WarnBg = Color(0x14A8641B)
                Danger = Color(0xFFB23A2C)
                Link = Color(0xFF1E63A5)
                GreenText = Color(0xFF1E7A34)
            }
        }
    }

    /** Sets a custom accent color (or resets to the default green when null). */
    fun setAccent(color: Color?) {
        Accent = color ?: DefaultAccent
    }

    /**
     * Mirrors an explicit palette into the Bony roles. Used by engines (Meadowmark)
     * whose roles do not map one-to-one onto a Material scheme — notably muted
     * text, which must stay legible on note surfaces as well as on the page.
     */
    fun applyPalette(
        bg: Color,
        surface: Color,
        surfaceAlt: Color,
        rule: Color,
        ruleStrong: Color,
        text: Color,
        textDim: Color,
        textMute: Color,
        accent: Color,
        danger: Color,
        link: Color,
        warn: Color,
        greenText: Color,
    ) {
        Bg = bg
        Surface = surface
        SurfaceAlt = surfaceAlt
        Rule = rule
        RuleStrong = ruleStrong
        Text = text
        TextDim = textDim
        TextMute = textMute
        Accent = accent
        Danger = danger
        Link = link
        Warn = warn
        WarnDim = warn
        WarnBg = warn.copy(alpha = 0.12f)
        GreenText = greenText
    }

    /** Mirrors a Material3 [ColorScheme] (e.g. Youniversal) into the Bony palette so legacy screens
     *  that read `BonyColors.*` still look correct when the Youniversal engine is active. */
    fun applyYouniversal(scheme: ColorScheme) {
        // The kit paints background and surface identically, which leaves every
        // Surface element (toolbars, strips, cards) invisible against its page.
        // Classic semantics: the page is the deeper tone, surfaces lift off it.
        val isDark = scheme.background.luminance() < 0.5f
        Bg = feedPageColor(scheme, isDark)
        Surface = feedCardColor(scheme, isDark)
        SurfaceAlt = scheme.surfaceContainer
        Rule = scheme.outlineVariant
        RuleStrong = scheme.outline
        Text = scheme.onBackground
        TextDim = scheme.onSurfaceVariant
        TextMute = scheme.onSurfaceVariant.copy(alpha = 0.64f)
        // Map Youniversal primary/tertiary/error to Bony's semantic roles
        Accent = scheme.primary
        Danger = scheme.error
        Link = scheme.primary
        Warn = scheme.tertiary
        WarnDim = scheme.onTertiaryContainer
        WarnBg = scheme.tertiaryContainer.copy(alpha = 0.12f)
        // Matrix green only reads as greentext on dark surfaces; on light
        // Youniversal schemes use the deep green instead.
        GreenText = if (scheme.background.luminance() < 0.5f) Color(0xFF33FF66) else Color(0xFF1B7A2E)
    }
    fun applyHoliday(style: HolidayStyle, scheme: ColorScheme = style.scheme()) {
        Bg = style.page; Surface = style.card; SurfaceAlt = style.card
        Rule = scheme.outlineVariant; RuleStrong = scheme.outline
        Text = scheme.onBackground; TextDim = scheme.onSurfaceVariant; TextMute = scheme.onSurfaceVariant
        Accent = style.accent; Danger = scheme.error; Link = style.accent
        Warn = scheme.tertiary; WarnDim = scheme.tertiary; WarnBg = scheme.tertiary.copy(alpha = .12f)
        GreenText = if (style.dark) Color(0xFF33FF66) else Color(0xFF1B7A2E)
    }

}

private fun lerpColor(a: Color, b: Color, t: Float): Color =
    Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )

// JetBrains Mono NL (No Ligatures), OFL license — https://www.jetbrains.com/lp/mono/
val JetBrainsMono: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

object BonyType {
    // Legacy screens use explicit BonyType styles instead of MaterialTheme
    // typography. Keep the original mono family in the classic UI, but let the
    // Youniversal theme replace it app-wide without rewriting hundreds of call
    // sites. Reading this snapshot state from a style getter also makes a font
    // change recompose every screen that uses BonyType.
    private var activeYouniversalFontFamily by mutableStateOf<FontFamily?>(null)

    /** Called by ThemeHost when the active engine/typeface changes. */
    fun setYouniversalFontFamily(fontFamily: FontFamily?) {
        activeYouniversalFontFamily = fontFamily
    }

    private val currentFontFamily: FontFamily
        get() = activeYouniversalFontFamily ?: JetBrainsMono

    private fun style(
        weight: FontWeight,
        size: Int,
        lineHeight: Int,
        letterSpacing: Float = 0f,
        youniversalWeight: FontWeight? = null,
        youniversalSize: Int? = null,
        youniversalLineHeight: Int? = null,
    ): TextStyle {
        val customYouniversalFont = activeYouniversalFontFamily != null
        // Reading-hierarchy roles (name/body/count) carry an explicit
        // Youniversal ladder; everything else keeps the classic size with the
        // legacy +2 leading bump for the taller sans metrics.
        val resolvedWeight = if (customYouniversalFont) youniversalWeight ?: weight else weight
        val resolvedSize = if (customYouniversalFont) youniversalSize ?: size else size
        val resolvedLineHeight = if (customYouniversalFont) {
            youniversalLineHeight ?: (lineHeight + 2)
        } else {
            lineHeight
        }
        return TextStyle(
            fontFamily = currentFontFamily,
            fontWeight = resolvedWeight,
            fontSize = resolvedSize.sp,
            lineHeight = resolvedLineHeight.sp,
            letterSpacing = letterSpacing.sp,
            platformStyle = if (customYouniversalFont) PlatformTextStyle(includeFontPadding = true) else null,
        )
    }

    val wordmark get() = style(FontWeight.Bold, 30, 30, -1.0f)
    val title    get() = style(FontWeight.Bold, 20, 26, -0.3f)
    val body     get() = style(FontWeight.Normal, 15, 22, youniversalSize = 16, youniversalLineHeight = 25)
    val bodyDim  get() = style(FontWeight.Normal, 14, 20, youniversalSize = 15, youniversalLineHeight = 23)
    val meta     get() = style(FontWeight.Normal, 13, 18, 0.4f)
    val metaDim  get() = style(FontWeight.Normal, 12, 16, 0.4f)
    val caption  get() = style(FontWeight.Normal, 11, 14, 1.5f)
    val tag      get() = style(FontWeight.SemiBold, 11, 14, 1.0f)
    val button   get() = style(FontWeight.SemiBold, 13, 16, 1.0f)

    /**
     * Author name in a note row. Classic mode renders exactly like [bodyDim]
     * (the historical style); Youniversal promotes it to a larger semi-bold so
     * the eye lands on *who* first.
     */
    val name get() = style(
        FontWeight.Normal, 14, 20,
        youniversalWeight = FontWeight.SemiBold, youniversalSize = 16, youniversalLineHeight = 22,
    )

    /** Engagement counts (replies/likes). Classic equals [metaDim]; Youniversal bumps to a scannable medium weight. */
    val count get() = style(
        FontWeight.Normal, 12, 16, 0.4f,
        youniversalWeight = FontWeight.Medium, youniversalSize = 13, youniversalLineHeight = 18,
    )
}

/**
 * Applies the current theme mode + accent, then provides the Material theme.
 *
 * Reads the live BonyColors state during composition, so changing mode/accent
 * anywhere recomposes the whole tree with the new palette.
 */
@Composable
fun BonyTheme(
    mode: ThemeMode = ThemeMode.DARK,
    accent: Color? = null,
    holiday: HolidayStyle? = null,
    content: @Composable () -> Unit,
) {
    androidx.compose.runtime.SideEffect {
        if (holiday != null) BonyColors.applyHoliday(holiday) else {
            BonyColors.applyMode(mode)
            BonyColors.setAccent(accent)
        }
    }
    dev.youniversal.theme.YouniversalSystemBars(darkIcons = !(holiday?.dark ?: mode.isDark))
    val scheme = holiday?.scheme() ?: if (mode.isDark) {
        darkColorScheme(
            background = BonyColors.Bg,
            surface = BonyColors.Surface,
            surfaceVariant = BonyColors.SurfaceAlt,
            onBackground = BonyColors.Text,
            onSurface = BonyColors.Text,
            onSurfaceVariant = BonyColors.TextDim,
            outline = BonyColors.Rule,
            outlineVariant = BonyColors.Rule,
            primary = BonyColors.Accent,
            onPrimary = BonyColors.Bg,
            error = BonyColors.Danger,
            onError = BonyColors.Bg,
        )
    } else {
        lightColorScheme(
            background = BonyColors.Bg,
            surface = BonyColors.Surface,
            surfaceVariant = BonyColors.SurfaceAlt,
            onBackground = BonyColors.Text,
            onSurface = BonyColors.Text,
            onSurfaceVariant = BonyColors.TextDim,
            outline = BonyColors.Rule,
            outlineVariant = BonyColors.Rule,
            primary = BonyColors.Accent,
            onPrimary = BonyColors.Bg,
            error = BonyColors.Danger,
            onError = BonyColors.Bg,
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content,
    )
}

/**
 * Feed page/card tonal pair. Youniversal's base palette paints background and
 * surface identically, so cards cannot lift off the page; these pick one
 * existing tonal step for each so posts float on a slightly deeper page.
 * Dark: deeper page / lifted cards. Light & Cream: soft grey page / bright cards.
 */
fun feedPageColor(scheme: ColorScheme, isDark: Boolean): Color =
    if (isDark) scheme.surfaceContainerLowest else scheme.surfaceContainerLow

fun feedCardColor(scheme: ColorScheme, isDark: Boolean): Color =
    if (isDark) scheme.surfaceContainerLow else scheme.surfaceContainerLowest

/** Hairline separators between posts: gone under Youniversal cards, kept at High contrast. */
fun showPostDividers(youniversalEnabled: Boolean, contrast: YouniversalContrast): Boolean =
    !youniversalEnabled || contrast == YouniversalContrast.High

/** Page background for the feed — classic keeps [BonyColors.Bg] exactly. */
@Composable
fun feedPageBackground(): Color =
    LocalHolidayStyle.current?.page ?: if (!YouniversalTheme.enabled) BonyColors.Bg
    else feedPageColor(MaterialTheme.colorScheme, YouniversalTheme.isDark)

/** Card background for feed posts — classic keeps [BonyColors.Bg] exactly. */
@Composable
fun feedCardBackground(): Color =
    LocalHolidayStyle.current?.card ?: if (!YouniversalTheme.enabled) BonyColors.Bg
    else feedCardColor(MaterialTheme.colorScheme, YouniversalTheme.isDark)

/**
 * Page paint for screens whose classic shell already painted the Scaffold
 * container ([androidx.compose.material3.colorScheme].surface): Youniversal
 * gets the deep feed page; classic keeps its exact previous container color.
 */
@Composable
fun feedShellBackground(): Color =
    if (YouniversalTheme.enabled) feedPageBackground()
    else MaterialTheme.colorScheme.surface

/** Press-feedback target scale for engagement controls (tap acknowledgement). */
fun engagementPressScale(pressed: Boolean): Float = if (pressed) 0.92f else 1f

/** Transient scale pop shown briefly when a like lands. */
fun likePopScale(pop: Boolean): Float = if (pop) 1.15f else 1f

/** Navigation motion for Youniversal; null = keep navigation-compose defaults (classic). */
data class NavMotionSpec(val durationMs: Int, val slideFraction: Float)

fun youniversalNavMotion(enabled: Boolean): NavMotionSpec? =
    if (enabled) {
        NavMotionSpec(
            durationMs = YouniversalMotion.DurationFast,
            slideFraction = 0.12f,
        )
    } else {
        null
    }

/** Parses "#RRGGBB" (or "#AARRGGBB") into a Compose Color; null on garbage. */
fun parseHexColor(hex: String?): Color? {
    if (hex == null) return null
    val cleaned = hex.removePrefix("#")
    if (cleaned.length != 6 && cleaned.length != 8) return null
    val value = cleaned.toLongOrNull(16) ?: return null
    return if (cleaned.length == 6) {
        // #RRGGBB — keep each channel in place (no shifting).
        Color(
            red = ((value ushr 16) and 0xFF) / 255f,
            green = ((value ushr 8) and 0xFF) / 255f,
            blue = (value and 0xFF) / 255f,
            alpha = 1f,
        )
    } else {
        Color(
            red = ((value ushr 16) and 0xFF) / 255f,
            green = ((value ushr 8) and 0xFF) / 255f,
            blue = (value and 0xFF) / 255f,
            alpha = ((value ushr 24) and 0xFF) / 255f,
        )
    }
}

/** Formats a Color as "#RRGGBB" for persistence. */
fun colorToHex(color: Color): String {
    val r = (color.red * 255).roundToInt().coerceIn(0, 255)
    val g = (color.green * 255).roundToInt().coerceIn(0, 255)
    val b = (color.blue * 255).roundToInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}
