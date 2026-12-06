// SPDX-License-Identifier: MIT
package dev.meadowmark.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Everything a Meadowmark component needs to know about the environment. */
@Immutable
public class MeadowmarkEnvironment(
    public val active: Boolean,
    public val night: Boolean,
    public val ambient: MeadowmarkAmbient,
    /** True when the user asked for reduced motion OR the system animator scale is 0. */
    public val reduceMotion: Boolean,
    /** True when glass surfaces should use a more opaque, clearer treatment. */
    public val reduceTransparency: Boolean,
    public val fonts: MeadowmarkFonts,
)

private val InactiveEnvironment = MeadowmarkEnvironment(
    active = false,
    night = false,
    ambient = MeadowmarkAmbient.OFF,
    reduceMotion = false,
    reduceTransparency = false,
    fonts = MeadowmarkFonts.Default,
)

private val LocalMeadowmarkColors = compositionLocalOf { MeadowmarkColors.Day }

/** The engine's persisted state, for engine components that adjust it (the scene governor). */
public val LocalMeadowmarkState: androidx.compose.runtime.ProvidableCompositionLocal<MeadowmarkThemeState?> =
    staticCompositionLocalOf { null }
private val LocalMeadowmarkEnvironment = staticCompositionLocalOf { InactiveEnvironment }

/** Composition-time access to the active Meadowmark theme. */
public object Meadowmark {
    /** True only inside an active [MeadowmarkTheme]. Use it to choose Meadowmark UI over the default UI. */
    public val active: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalMeadowmarkEnvironment.current.active

    public val colors: MeadowmarkColors
        @Composable @ReadOnlyComposable
        get() = LocalMeadowmarkColors.current

    public val environment: MeadowmarkEnvironment
        @Composable @ReadOnlyComposable
        get() = LocalMeadowmarkEnvironment.current
}

/**
 * The Meadowmark theme engine root.
 *
 * Provides the palette (animated as one value between day and night), the
 * Material 3 colour scheme / typography / shapes derived from it, and the
 * [Meadowmark] locals. Also tints the system bar icons for the current sky and
 * restores the platform default when Meadowmark leaves the composition.
 */
@Composable
public fun MeadowmarkTheme(
    state: MeadowmarkThemeState,
    fonts: MeadowmarkFonts = MeadowmarkFonts.Default,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val night = state.mode.resolveNight(systemDark)
    val reduceMotion = state.reduceMotion || rememberAnimatorsDisabled()

    val nightFraction by animateFloatAsState(
        targetValue = if (night) 1f else 0f,
        animationSpec = if (reduceMotion) MeadowmarkMotion.instant() else MeadowmarkMotion.sky(),
        label = "meadowmarkNight",
    )
    val accent = state.accent
    // Settled values hit the cache; only an in-flight transition allocates.
    val colors = remember(nightFraction, accent) {
        MeadowmarkColors.lerp(MeadowmarkColors.Day, MeadowmarkColors.Night, nightFraction).withAccent(accent)
    }
    val scheme = remember(colors) { colors.toMaterialScheme() }
    val typography = remember(fonts) { meadowmarkTypography(fonts) }
    val environment = remember(night, state.ambient, reduceMotion, state.reduceTransparency, fonts) {
        MeadowmarkEnvironment(true, night, state.ambient, reduceMotion, state.reduceTransparency, fonts)
    }

    MeadowmarkSystemBars(darkIcons = !colors.isNight)

    CompositionLocalProvider(
        LocalMeadowmarkColors provides colors,
        LocalMeadowmarkEnvironment provides environment,
        LocalMeadowmarkState provides state,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = MeadowmarkShapes.material,
            content = content,
        )
    }
}

/**
 * Maps the palette onto Material 3 roles.
 *
 * The surface-container ladder is chosen so hosts that derive a "page" and a
 * "card" from it (lowest/low) get Meadowmark's page and surface exactly.
 */
public fun MeadowmarkColors.toMaterialScheme(): ColorScheme =
    if (isNight) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = text,
            secondary = ivy,
            onSecondary = onAccent,
            tertiary = warn,
            onTertiary = page,
            tertiaryContainer = warn,
            onTertiaryContainer = warn,
            background = page,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surfaceAlt,
            onSurfaceVariant = textDim,
            surfaceTint = accent,
            outline = ruleStrong,
            outlineVariant = rule,
            error = danger,
            onError = page,
            surfaceContainerLowest = page,
            surfaceContainerLow = surface,
            surfaceContainer = surfaceAlt,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            surfaceBright = surfaceHigh,
            surfaceDim = page,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = text,
            secondary = ivy,
            onSecondary = onAccent,
            tertiary = warn,
            onTertiary = surface,
            tertiaryContainer = warn,
            onTertiaryContainer = warn,
            background = page,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surfaceAlt,
            onSurfaceVariant = textDim,
            surfaceTint = accent,
            outline = ruleStrong,
            outlineVariant = rule,
            error = danger,
            onError = surface,
            surfaceContainerLowest = surface,
            surfaceContainerLow = page,
            surfaceContainer = surfaceAlt,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            surfaceBright = surface,
            surfaceDim = surfaceAlt,
        )
    }

@Composable
private fun rememberAnimatorsDisabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

@Composable
private fun MeadowmarkSystemBars(darkIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = view.context.findActivity()?.window ?: return
    val systemDark = isSystemInDarkTheme()
    SideEffect {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
    DisposableEffect(window, systemDark) {
        onDispose {
            // Hand the bars back in the platform default state for whichever
            // engine renders next.
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !systemDark
            controller.isAppearanceLightNavigationBars = !systemDark
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
