// SPDX-License-Identifier: MIT
package dev.meadowmark.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The two typefaces Meadowmark uses. The host app supplies them (fonts are app
 * resources), which keeps the engine free of any app dependency.
 *
 * @param content humanist sans for reading: names, notes, labels.
 * @param technical monospace for technical strings: keys, hashes, relay counts, the wordmark.
 */
@Immutable
public class MeadowmarkFonts(
    public val content: FontFamily,
    public val technical: FontFamily,
) {
    public companion object {
        public val Default: MeadowmarkFonts = MeadowmarkFonts(FontFamily.SansSerif, FontFamily.Monospace)
    }
}

/** Material typography built on the content face. Sizes favour calm, roomy reading. */
public fun meadowmarkTypography(fonts: MeadowmarkFonts): Typography {
    val f = fonts.content
    fun s(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
        fontFamily = f,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = tracking.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    return Typography(
        displayLarge = s(52, 60, FontWeight.Normal, -0.5f),
        displayMedium = s(42, 50, FontWeight.Normal, -0.25f),
        displaySmall = s(34, 42, FontWeight.Normal),
        headlineLarge = s(30, 38, FontWeight.SemiBold, -0.2f),
        headlineMedium = s(26, 34, FontWeight.SemiBold, -0.1f),
        headlineSmall = s(22, 30, FontWeight.SemiBold),
        titleLarge = s(20, 28, FontWeight.SemiBold),
        titleMedium = s(16, 24, FontWeight.SemiBold, 0.1f),
        titleSmall = s(14, 20, FontWeight.SemiBold, 0.1f),
        bodyLarge = s(16, 25, FontWeight.Normal, 0.15f),
        bodyMedium = s(15, 23, FontWeight.Normal, 0.15f),
        bodySmall = s(13, 19, FontWeight.Normal, 0.2f),
        labelLarge = s(14, 20, FontWeight.SemiBold, 0.2f),
        labelMedium = s(12, 16, FontWeight.SemiBold, 0.4f),
        labelSmall = s(11, 16, FontWeight.SemiBold, 0.5f),
    )
}

/**
 * Organic corner radii. Nothing in a meadow is square, but nothing is a pill
 * either: radii grow with the size of the surface they round.
 */
public object MeadowmarkShapes {
    public val chip: Dp = 10.dp
    public val control: Dp = 14.dp
    public val card: Dp = 22.dp
    public val sheet: Dp = 28.dp

    public val material: Shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(chip),
        medium = RoundedCornerShape(control),
        large = RoundedCornerShape(card),
        extraLarge = RoundedCornerShape(sheet),
    )
}

/**
 * Motion tokens. Every Meadowmark animation is a spring — interruptible and
 * velocity-preserving — so nothing ever snaps or restarts from zero.
 */
public object MeadowmarkMotion {
    /** Small state changes: icon bloom, toggles, tints. */
    public fun <T> gentle(): AnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 520f)

    /** Settling into place (no visible bounce). */
    public fun <T> settle(): AnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /** Large, slow changes: the sky turning from day to night. */
    public fun <T> sky(): AnimationSpec<T> = tween(durationMillis = 900)

    /** Layout/offset movement. */
    public val offset: AnimationSpec<IntOffset> = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)

    /** The instant variant used when motion is reduced. */
    public fun <T> instant(): AnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 10_000f)
}
