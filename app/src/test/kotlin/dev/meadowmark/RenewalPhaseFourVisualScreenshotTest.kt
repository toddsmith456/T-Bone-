package dev.meadowmark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import dev.meadowmark.material.birchIvyRoom
import dev.meadowmark.theme.MeadowmarkMode
import dev.meadowmark.theme.MeadowmarkThemeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import social.tbone.ui.components.BottomTab
import social.tbone.ui.meadowmark.MeadowmarkBottomBar
import social.tbone.ui.meadowmark.MeadowmarkHost
import social.tbone.ui.meadowmark.MeadowmarkSettingsDivider
import social.tbone.ui.meadowmark.MeadowmarkFeedViewport
import social.tbone.ui.meadowmark.meadowmarkNoteContainer
import java.io.File
import java.io.FileOutputStream

/** Production-component composition captures for Renewal Phase 4; not complete BonyNavHost routes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class RenewalPhaseFourVisualScreenshotTest {
    private var measuredDockHeightPx = 0
    private var measuredNavigationBarAlpha = 0

    @Test
    fun captureGlassDockAndBrassSettingsBoundaries() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            for (night in listOf(false, true)) {
                val standard = render(activity, night, reduceTransparency = false)
                assertDockHeightIsBounded()
                assertNavigationBarAlpha(expected = 158)
                val opaque = render(activity, night, reduceTransparency = true)
                assertDockHeightIsBounded()
                assertNavigationBarAlpha(expected = 245)
                assertFalse("Reduce transparency must visibly change the dock", standard.sameAs(opaque))
                val palette = if (night) "night" else "day"
                save(standard, File(out, "phase4-dock-landscape-$palette-glass-xhdpi.png"))
                save(opaque, File(out, "phase4-dock-landscape-$palette-opaque-xhdpi.png"))
                save(
                    render(activity, night, reduceTransparency = false) { SettingsBoundaryEvidence() },
                    File(out, "phase4-settings-brass-boundary-$palette-xhdpi.png"),
                )
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    /** Android 11 verifies the no-platform-blur translucent dock fallback. */
    @Test
    @Config(sdk = [30])
    fun captureLegacyBackdropFallback() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            val bitmap = render(activity, night = false, reduceTransparency = false)
            assertDockHeightIsBounded()
            assertFalse("Legacy fallback capture must render the landscape", bitmap.getPixel(20, 100) == android.graphics.Color.BLACK)
            save(bitmap, File(out, "phase4-dock-landscape-api30-fallback-xhdpi.png"))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun render(
        activity: ComponentActivity,
        night: Boolean,
        reduceTransparency: Boolean,
        evidence: @Composable () -> Unit = { EvidenceComposition() },
    ): Bitmap {
        val density = 2f
        val widthPx = (393 * density).toInt()
        val heightPx = (800 * density).toInt()
        val state = MeadowmarkThemeState(activity).apply {
            updateMode(if (night) MeadowmarkMode.NIGHT else MeadowmarkMode.DAY)
            updateReduceTransparency(reduceTransparency)
        }
        val compose = ComposeView(activity)
        activity.setContentView(compose)
        try {
            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                    MeadowmarkHost(state = state) { evidence() }
                }
            }
            compose.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            compose.layout(0, 0, widthPx, heightPx)
            return Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).also {
                compose.draw(Canvas(it))
                measuredNavigationBarAlpha = android.graphics.Color.alpha(activity.window.navigationBarColor)
            }
        } finally {
            compose.disposeComposition()
        }
    }

    @Composable
    private fun SettingsBoundaryEvidence() {
        val colors = dev.meadowmark.theme.Meadowmark.colors
        Column(
            Modifier.fillMaxSize()
                .birchIvyRoom(colors)
                .padding(horizontal = 18.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("SETTINGS", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            MeadowmarkSettingsDivider(fallbackColor = colors.rule)
            Text("account", color = colors.text, fontSize = 16.sp)
            MeadowmarkSettingsDivider(fallbackColor = colors.rule)
            Text("appearance", color = colors.text, fontSize = 16.sp)
        }
    }

    @Composable
    private fun EvidenceComposition() {
        val colors = dev.meadowmark.theme.Meadowmark.colors
        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize().background(colors.page)) {
            MeadowmarkFeedViewport(Modifier.fillMaxSize(), listState) { viewportModifier ->
                LazyColumn(
                    state = listState,
                    modifier = viewportModifier,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 104.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("home", color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("field notes across the landscape", color = colors.textMute, fontSize = 12.sp)
                        }
                    }
                    items((0 until 7).toList(), key = { "phase4-dock-note-$it" }) { index ->
                        Column(
                            modifier = (meadowmarkNoteContainer("phase4-dock-note-$index") ?: Modifier)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("field note ${index + 1}", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Birch shade, a soft horizon, and a quiet place to pause.", color = colors.text, fontSize = 13.sp)
                        }
                    }
                }
            }
            MeadowmarkBottomBar(
                selected = BottomTab.HOME,
                onSelect = {},
                hasNotifications = true,
                hasUpdate = false,
                compact = false,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { measuredDockHeightPx = it.height },
            )
        }
    }

    private fun assertNavigationBarAlpha(expected: Int) {
        assertEquals(
            "Three-button navigation surface should follow the reduce-transparency choice",
            expected,
            measuredNavigationBarAlpha,
        )
    }

    private fun assertDockHeightIsBounded() {
        // At xhdpi, 120 dp = 240 px. A taller surface is almost certainly
        // caused by a decorative fillMaxSize child expanding the dock parent.
        assertTrue(
            "Frosted dock should remain content-height, measured ${measuredDockHeightPx}px",
            measuredDockHeightPx in 1..240,
        )
    }

    private fun save(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
