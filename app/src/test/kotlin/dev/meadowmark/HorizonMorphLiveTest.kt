// SPDX-License-Identifier: MIT
package dev.meadowmark

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import dev.meadowmark.morph.NoteSurfaceDebug
import dev.meadowmark.morph.NoteSurfaceDrawSpy
import dev.meadowmark.morph.meadowmarkNoteSurface
import dev.meadowmark.scene.LocalMeadowmarkHorizon
import dev.meadowmark.scene.MeadowmarkHorizon
import dev.meadowmark.scene.MeadowmarkLandscape
import dev.meadowmark.scene.SceneRandom
import dev.meadowmark.theme.MeadowmarkAmbient
import dev.meadowmark.theme.MeadowmarkThemeState
import dev.meadowmark.theme.MeadowmarkTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.time.Duration

/**
 * The cloud→stone morph must follow the content at every frame of travel.
 *
 * Composes a real landscape around a real LazyColumn of note surfaces, moves
 * it in small measured increments with scroll-to-item jumps, and checks
 * that every visible surface was drawn against the horizon at its *current*
 * position — not at a position cached from an earlier layout.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [33], manifest = Config.NONE)
class HorizonMorphLiveTest {

    private data class SurfaceDraw(
        val localHorizon: Float,
        val rootY: Float,
        val itemOffset: Int?,
        val motionEpoch: Int,
        val motion: Pair<Int, Int>,
        val anchorMotion: Pair<Int, Int>,
    )

    /** Last surface state (by seed) observed by the hardware draw spy. */
    private val drawn = HashMap<Long, SurfaceDraw>()

    @After
    fun tearDown() {
        NoteSurfaceDebug.spy = null
    }

    @Test
    fun surfacesTrackTheHorizonEveryFrameWhileScrolling() {
        NoteSurfaceDebug.observedReadsChanged = 0
        NoteSurfaceDebug.spy = NoteSurfaceDrawSpy { seed, hzLocal, rootY, itemOffset, motionEpoch, motion, anchorMotion ->
            drawn[seed] = SurfaceDraw(hzLocal, rootY, itemOffset, motionEpoch, motion, anchorMotion)
        }
        val list = LazyListState()
        var listRootY = Float.NaN
        var horizon: MeadowmarkHorizon? = null
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        this.activity = activity
        val state = MeadowmarkThemeState(activity)
        // Still scene: no ambient frame loop, so every frame here is caused by the scroll.
        state.updateAmbient(MeadowmarkAmbient.OFF)
        window = activity.window.decorView
        activity.setContent {
            MeadowmarkTheme(state = state) {
                MeadowmarkLandscape(
                    Modifier.fillMaxSize(),
                    motionSource = {
                        val firstVisible = list.layoutInfo.visibleItemsInfo.firstOrNull()
                        list.firstVisibleItemIndex to (firstVisible?.offset?.let { -it } ?: list.firstVisibleItemScrollOffset)
                    },
                    itemPositionSource = { key ->
                        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
                    },
                ) {
                    horizon = LocalMeadowmarkHorizon.current
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                            listRootY = coordinates.positionInRoot().y
                        },
                    ) {
                        items(ROWS, key = { "n$it" }) { i ->
                            Box(Modifier.fillMaxWidth().height(ROW_DP.dp).meadowmarkNoteSurface("n$i"))
                        }
                    }
                }
            }
        }
        frame()
        val hz = horizon?.yInRoot ?: Float.NaN
        assertTrue("horizon is published", !hz.isNaN() && hz > 0f)
        assertTrue("list root position is published", !listRootY.isNaN())

        var checked = 0
        var crossings = 0
        // ~3 screens of travel in uneven steps, then back up again.
        val steps = List(60) { 13f + (it * 7) % 23 } + List(60) { -(11f + (it * 5) % 19) }
        val density = activity.resources.displayMetrics.density
        val seam = MeadowmarkHorizon.SEAM_HALF_DP * density
        val rowPx = ROW_DP * density
        // Programmatic jumps (scroll-to-top, open-at-note), each followed by a small scroll.
        val jumps = mapOf(40 to 25, 80 to 3, 100 to 0)
        var scrollPositionPx = 0f
        var observerCallbacksThisStep = 0
        for ((step, delta) in steps.withIndex()) {
            val jump = jumps[step]
            if (jump != null) {
                scrollPositionPx = jump * rowPx + 37f
                list.requestScrollToItem(jump, scrollOffset = 37)
                frame()
            }
            val callbacksBeforeScroll = NoteSurfaceDebug.observedReadsChanged
            scrollPositionPx = (scrollPositionPx + delta).coerceAtLeast(0f)
            val targetIndex = (scrollPositionPx / rowPx).toInt()
            val targetOffset = (scrollPositionPx - targetIndex * rowPx).toInt()
            list.requestScrollToItem(targetIndex, scrollOffset = targetOffset)
            // First frame commits the request; second records surfaces against
            // the now-measured LazyList viewport before checking the draw spy.
            frame()
            frame()
            observerCallbacksThisStep = NoteSurfaceDebug.observedReadsChanged - callbacksBeforeScroll
            val visible = list.layoutInfo.visibleItemsInfo
            assertTrue("rows are visible", visible.isNotEmpty())
            for (item in visible) {
                val seed = SceneRandom.seedOf("n${item.index}")
                // LazyListItemInfo.offset is viewport-local; add the list viewport's
                // root-space origin before comparing it with the root-space horizon.
                val itemRootY = listRootY + item.offset
                val expected = hz - itemRootY
                val draw = drawn[seed]
                    ?: throw AssertionError("row ${item.index} at y=${item.offset} was never drawn")
                val got = draw.localHorizon
                // What is on screen must match where the row is now: whenever any
                // part of the row is inside the seam, the exact position matters.
                val inSeam = expected > -seam && expected - item.size < seam
                if (inSeam) {
                    assertEquals(
                        "step $step: row ${item.index} drawn for wrong position " +
                            "(expected local=$expected, got=$got, rootY=${draw.rootY}, " +
                            "sourceOffset=${draw.itemOffset}, listRootY=$listRootY, " +
                            "listOffset=${item.offset}, drawEpoch=${draw.motionEpoch}, " +
                            "currentEpoch=${horizon?.motionEpoch}, " +
                            "motion=${draw.motion}, anchorMotion=${draw.anchorMotion}, " +
                            "observerCallbacks=${NoteSurfaceDebug.observedReadsChanged}, " +
                            "callbacksThisStep=$observerCallbacksThisStep)",
                        expected,
                        got,
                        0.5f,
                    )
                    crossings++
                } else {
                    val gotSide = if (got <= 0f) "stone" else if (got >= item.size) "cloud" else "seam"
                    val expSide = if (expected <= 0f) "stone" else "cloud"
                    assertEquals("step $step: row ${item.index} shows the wrong material", expSide, gotSide)
                }
                checked++
            }
        }
        assertTrue("exercised many rows ($checked)", checked > 300)
        assertTrue("exercised rows inside the seam ($crossings)", crossings > 60)
        controller.pause().stop().destroy()
    }

    private var window: View? = null
    private var bitmap: Bitmap? = null

    /** Runs one frame: Compose's frame clock, then layout and a draw of the window. */
    private fun frame() {
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(17))
        looper.idle()
        val v = window ?: return
        val bmp = bitmap ?: Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { bitmap = it }
        v.invalidate()
        looper.idle()
        // Hardware rendering, as on a phone: draw commands are recorded into
        // render nodes and replayed until something invalidates them.
        var done = false
        PixelCopy.request(activity!!.window, bmp, { done = true }, Handler(Looper.getMainLooper()))
        looper.idle()
        assertTrue("frame was rendered", done)
    }

    private var activity: ComponentActivity? = null

    init {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
    }

    private companion object {
        const val ROWS = 60
        const val ROW_DP = 140
    }
}
