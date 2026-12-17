// SPDX-License-Identifier: MIT
package dev.meadowmark.scene

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import dev.meadowmark.theme.LocalMeadowmarkState
import dev.meadowmark.theme.Meadowmark
import dev.meadowmark.theme.MeadowmarkAmbient
import dev.meadowmark.theme.MeadowmarkSceneLevel
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The living landscape behind a feed: sky on the top half, meadow on the
 * bottom half, the horizon exactly at the centre of this box.
 *
 * Children are laid out on top of the scene and can read the horizon through
 * [LocalMeadowmarkHorizon] (note surfaces use it to become clouds or stones).
 *
 * Cost model:
 *  - the backdrop is recorded once and kept on an offscreen layer, so while
 *    the feed scrolls it is composited, not re-drawn;
 *  - the far clouds drift by moving their layer (no re-recording);
 *  - only the ambient pass draws per frame — a few dozen shapes — and it does
 *    not run at all when ambient is Off, motion is reduced, or the governor
 *    has stepped the scene down to still.
 */
@Composable
public fun MeadowmarkLandscape(
    modifier: Modifier = Modifier,
    motionSource: () -> Pair<Int, Int> = { 0 to 0 },
    itemPositionSource: (String) -> Int? = { null },
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Meadowmark.colors
    val env = Meadowmark.environment
    val themeState = LocalMeadowmarkState.current
    val level = themeState?.sceneLevel ?: MeadowmarkSceneLevel.FULL

    val painter = remember { LandscapePainter() }
    val horizon = remember { MeadowmarkHorizon() }
    // Keep the latest callbacks without reading list scroll state in this
    // composition. Reading motionSource() here made every scroll frame re-enter
    // the whole scene host; snapshotFlow publishes only the new motion epoch.
    val currentMotionSource = rememberUpdatedState(motionSource)
    horizon.motionSource = motionSource
    horizon.itemPositionSource = itemPositionSource
    LaunchedEffect(horizon) {
        snapshotFlow { currentMotionSource.value() }
            .distinctUntilChanged()
            .collect(horizon::publishMotion)
    }
    val clock = remember { SceneClock() }

    val animate = env.ambient != MeadowmarkAmbient.OFF && !env.reduceMotion && level != MeadowmarkSceneLevel.STILL
    val baseMotes = when (env.ambient) {
        MeadowmarkAmbient.OFF -> 0
        MeadowmarkAmbient.SPARSE -> 6
        MeadowmarkAmbient.BALANCED -> 12
        MeadowmarkAmbient.LUSH -> LandscapePainter.MOTES
    }
    val motes = if (level == MeadowmarkSceneLevel.LIGHT) baseMotes / 2 else baseMotes
    val butterfly = level == MeadowmarkSceneLevel.FULL && env.ambient >= MeadowmarkAmbient.BALANCED
    val birdPeriod = when (env.ambient) {
        MeadowmarkAmbient.OFF -> 0f
        MeadowmarkAmbient.SPARSE -> 40f
        MeadowmarkAmbient.BALANCED -> 20f
        MeadowmarkAmbient.LUSH -> 12f
    }

    if (animate) {
        LaunchedEffect(themeState) {
            val governor = SceneGovernor()
            var start = -1L
            while (true) {
                withFrameNanos { now ->
                    if (start < 0L) start = now - (clock.seconds * 1e9).toLong()
                    clock.seconds = (((now - start) / 1e9) % CLOCK_WRAP_S).toFloat()
                    if (governor.onFrame(now)) themeState?.stepDownScene()
                }
            }
        }
    }

    Box(
        modifier
            .clipToBounds()
            .onGloballyPositioned { c ->
                horizon.update(c.positionInRoot().y + c.size.height * MeadowmarkHorizon.FRACTION)
            },
    ) {
        Spacer(
            Modifier
                .matchParentSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawBehind { with(painter) { drawBackdrop(colors) } },
        )
        Spacer(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = if (animate) -painter.farCloudDrift(clock.seconds, size.width, density) else 0f
                }
                .drawBehind { with(painter) { drawFarClouds(colors) } },
        )
        if (animate) {
            Spacer(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        with(painter) { drawAmbient(colors, clock.seconds, motes, butterfly, birdPeriod) }
                    },
            )
        }
        CompositionLocalProvider(LocalMeadowmarkHorizon provides horizon) {
            content()
        }
    }
}

private const val CLOCK_WRAP_S = 7200.0

/** Scene time in seconds; the only state written per frame. */
private class SceneClock {
    var seconds by mutableFloatStateOf(0f)
}

/**
 * The automatic degrade ladder.
 *
 * Watches the frame interval while the scene animates. The "typical" interval
 * follows the display's actual rate (so a phone dropping from 120 Hz to 60 Hz
 * is not mistaken for jank); a frame counts as janky when it takes more than
 * 1.9× that. One 5-second window with more than a quarter of frames janky
 * steps the scene down one level. Pauses (backgrounding, a frozen
 * main thread for other reasons) are ignored rather than counted.
 */
internal class SceneGovernor {
    private var last = 0L
    private var typical = 0f
    private var windowStart = 0L
    private var frames = 0
    private var janky = 0
    private var badWindows = 0
    private var cooldownUntil = 0L

    /** Returns true when the scene should step down one level. */
    fun onFrame(now: Long): Boolean {
        if (last == 0L) {
            last = now
            windowStart = now
            return false
        }
        val dt = (now - last).toFloat()
        last = now
        if (dt > PAUSE_NS) {
            windowStart = now
            frames = 0
            janky = 0
            return false
        }
        typical = if (typical == 0f) dt else typical * 0.95f + minOf(dt, typical * 1.3f) * 0.05f
        frames++
        if (dt > typical * 1.9f) janky++
        if (now - windowStart < WINDOW_NS) return false
        val bad = frames >= 30 && janky * 4 > frames
        windowStart = now
        frames = 0
        janky = 0
        badWindows = if (bad) badWindows + 1 else 0
        if (badWindows >= 1 && now >= cooldownUntil) {
            badWindows = 0
            cooldownUntil = now + COOLDOWN_NS
            return true
        }
        return false
    }

    private companion object {
        const val PAUSE_NS = 250_000_000f
        const val WINDOW_NS = 5_000_000_000L
        const val COOLDOWN_NS = 30_000_000_000L
    }
}
