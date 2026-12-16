// SPDX-License-Identifier: MIT
package dev.meadowmark.scene

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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

    /** Scroll revision observed by surface draw nodes to bypass parent-layer replay. */
    internal var motionEpoch: Int by mutableIntStateOf(0)
        private set
    private var publishedMotion: Pair<Int, Int>? = null

    internal fun signalMotion() {
        motionEpoch++
    }

    internal fun publishMotion(position: Pair<Int, Int>) {
        if (position != publishedMotion) {
            publishedMotion = position
            motionEpoch++
        }
    }

    internal fun update(y: Float) {
        if (y != yInRoot) yInRoot = y
    }

    /**
     * Reads scroll-position snapshot state (typically the list state's first
     * visible index and pixel offset). Surface modifier nodes observe these
     * reads explicitly and invalidate drawing when the scroll state changes.
     */
    internal var motionSource: () -> Pair<Int, Int> = NoMotion
    internal var itemPositionSource: (String) -> Int? = NoItemPosition

    /** Reads the current lazy-list item offset for a stable surface key, if visible. */
    public fun itemOffsetFor(key: String): Int? = itemPositionSource(key)

    /**
     * Called by note surfaces while they draw. The motion source observes scroll
     * snapshots; the keyed item offset accounts for list-layer translations that
     * are not reflected by a surface's cached root coordinates.
     */
    public fun observeMotion() {
        motionSource()
    }

    /** Current first-visible list index and pixel offset, read from snapshot state. */
    internal fun motionPosition(): Pair<Int, Int> = motionSource()

    public companion object {
        /** The horizon sits exactly halfway down the feed viewport. */
        public const val FRACTION: Float = 0.5f

        /** Half-height of the soft cloud→stone seam, in dp. */
        public const val SEAM_HALF_DP: Float = 60f
    }
}

private val NoMotion: () -> Pair<Int, Int> = { 0 to 0 }
private val NoItemPosition: (String) -> Int? = { null }

/** Non-null only inside a [MeadowmarkLandscape]. */
public val LocalMeadowmarkHorizon: ProvidableCompositionLocal<MeadowmarkHorizon?> =
    staticCompositionLocalOf { null }
