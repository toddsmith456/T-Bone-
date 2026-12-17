package social.tbone.ui.meadowmark

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Build
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.meadowmark.theme.Meadowmark
import dev.meadowmark.morph.LocalMeadowmarkTextures
import dev.meadowmark.morph.MeadowmarkTextureSet
import dev.meadowmark.theme.MeadowmarkFonts
import dev.meadowmark.theme.MeadowmarkTheme
import dev.meadowmark.theme.MeadowmarkThemeState
import social.tbone.R
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.JetBrainsMono

/*
 * The adapter between the Meadowmark engine (dev.meadowmark.*, which knows
 * nothing about T-Bone) and the app. This package is the only place that
 * imports from both worlds.
 */

/** Nunito Sans (bundled variable font) — Meadowmark's reading face. */
val MeadowmarkContentFont: FontFamily = FontFamily(
    Font(R.font.nunito_sans_variable, weight = FontWeight.Light),
    Font(R.font.nunito_sans_variable, weight = FontWeight.Normal),
    Font(R.font.nunito_sans_variable, weight = FontWeight.Medium),
    Font(R.font.nunito_sans_variable, weight = FontWeight.SemiBold),
    Font(R.font.nunito_sans_variable, weight = FontWeight.Bold),
)

/** Greentext (lines starting with `>`): legible on cloud and stone by day and by night. */
private val GreenTextDay = Color(0xFF1E5C2C)
private val GreenTextNight = Color(0xFF86D894)

/** Reading face for content, JetBrains Mono for technical strings and the wordmark. */
val MeadowmarkAppFonts: MeadowmarkFonts = MeadowmarkFonts(
    content = MeadowmarkContentFont,
    technical = JetBrainsMono,
)

/**
 * Wraps the app in the Meadowmark engine and mirrors its palette into the
 * legacy `BonyColors` roles, so every screen that has not been given a
 * dedicated Meadowmark treatment yet still renders in Meadowmark colours.
 *
 * The mirror runs as a SideEffect (same frame), not a LaunchedEffect, so the
 * first Meadowmark frame never shows the previous engine's palette.
 */
@Composable
fun MeadowmarkHost(state: MeadowmarkThemeState, content: @Composable () -> Unit) {
    MeadowmarkTheme(state = state, fonts = MeadowmarkAppFonts) {
        val c = Meadowmark.colors
        val context = LocalContext.current
        val textureSet = remember(context) {
            MeadowmarkTextureSet(
                cloudGrain = BitmapFactory.decodeResource(context.resources, R.drawable.meadowmark_cloud_grain).asImageBitmap(),
                stoneGrain = BitmapFactory.decodeResource(context.resources, R.drawable.meadowmark_stone_grain).asImageBitmap(),
            )
        }
        val navGlassAlpha = if (Meadowmark.environment.reduceTransparency) 0.96f else 0.62f
        MeadowmarkSystemBars(
            darkIcons = !c.isNight,
            navigationBarColor = c.surface.copy(alpha = navGlassAlpha),
        )
        SideEffect {
            // Explicit role mapping: muted and dim text use the note-ink family,
            // which is contrast-tested on page, surface, cloud and stone alike.
            BonyColors.applyPalette(
                bg = c.page,
                surface = c.surface,
                surfaceAlt = c.surfaceAlt,
                rule = c.rule,
                ruleStrong = c.ruleStrong,
                text = c.text,
                textDim = c.inkDim,
                textMute = c.inkMute,
                accent = c.accent,
                danger = c.danger,
                link = c.link,
                warn = c.warn,
                greenText = if (c.isNight) GreenTextNight else GreenTextDay,
            )
        }
        // Meadowmark owns its palette, but many established screens use
        // Material3 defaults. Provide a matching scheme here instead of letting
        // those components inherit Material's light/black defaults on a night
        // Meadowmark surface (notably profile search results and fields).
        val materialScheme = if (c.isNight) {
            darkColorScheme(
                primary = c.accent,
                onPrimary = c.onAccent,
                primaryContainer = c.accentContainer,
                onPrimaryContainer = c.text,
                secondary = c.ivy,
                onSecondary = c.onAccent,
                tertiary = c.brass,
                onTertiary = c.bark,
                background = c.page,
                onBackground = c.text,
                surface = c.surface,
                onSurface = c.text,
                surfaceVariant = c.surfaceAlt,
                onSurfaceVariant = c.textDim,
                outline = c.ruleStrong,
                outlineVariant = c.rule,
                error = c.danger,
                onError = c.page,
            )
        } else {
            lightColorScheme(
                primary = c.accent,
                onPrimary = c.onAccent,
                primaryContainer = c.accentContainer,
                onPrimaryContainer = c.text,
                secondary = c.ivy,
                onSecondary = c.onAccent,
                tertiary = c.brass,
                onTertiary = c.bark,
                background = c.page,
                onBackground = c.text,
                surface = c.surface,
                onSurface = c.text,
                surfaceVariant = c.surfaceAlt,
                onSurfaceVariant = c.textDim,
                outline = c.ruleStrong,
                outlineVariant = c.rule,
                error = c.danger,
                onError = c.page,
            )
        }
        MaterialTheme(colorScheme = materialScheme) {
            CompositionLocalProvider(LocalMeadowmarkTextures provides textureSet) {
                content()
            }
        }
    }
}

/** Status and navigation bar icons that stay legible on the morning sky and the night sky. */
@Composable
private fun MeadowmarkSystemBars(darkIcons: Boolean, navigationBarColor: Color) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = view.context.findActivity()?.window ?: return
    val originalNavigationBarColor = remember(window) { window.navigationBarColor }
    val originalContrastEnforced = remember(window) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && window.isNavigationBarContrastEnforced
    }
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
        // Android's three-button navigation surface sits outside Compose. Give
        // it the same translucent palette as the dock, with contrast enforcement
        // disabled so the OS does not replace the glass tint with an opaque scrim.
        window.navigationBarColor = navigationBarColor.toArgb()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }
    DisposableEffect(window, originalNavigationBarColor, originalContrastEnforced) {
        onDispose {
            window.navigationBarColor = originalNavigationBarColor
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = originalContrastEnforced
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
