// SPDX-License-Identifier: MIT
package dev.meadowmark.scene

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Where the landscape's horizon is on screen.
 *
 * Published by [MeadowmarkLandscape] and read by every note surface inside it:
 * a surface compares its own position with [yInRoot] to decide, point by
 * point, how much of it is cloud (above) and how much is stone (below).
 */
@Stable
public class MeadowmarkHorizon {
    /** Horizon line in root coordinates (px). NaN until the landscape is laid out. */
    public var yInRoot: Float by mutableFloatStateOf(Float.NaN)
        internal set

    internal fun update(y: Float) {
        if (y != yInRoot) yInRoot = y
    }

    public companion object {
        /** The horizon sits exactly halfway down the feed viewport. */
        public const val FRACTION: Float = 0.5f

        /** Half-height of the soft cloud→stone seam, in dp. */
        public const val SEAM_HALF_DP: Float = 60f
    }
}

/** Non-null only inside a [MeadowmarkLandscape]. */
public val LocalMeadowmarkHorizon: ProvidableCompositionLocal<MeadowmarkHorizon?> =
    staticCompositionLocalOf { null }
