package dev.meadowmark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import dev.meadowmark.material.birchIvyRoom
import dev.meadowmark.theme.MeadowmarkAmbient
import dev.meadowmark.theme.MeadowmarkMode
import dev.meadowmark.theme.MeadowmarkThemeState
import social.tbone.ui.components.BottomTab
import social.tbone.ui.meadowmark.MeadowmarkBottomBar
import social.tbone.ui.meadowmark.MeadowmarkFeedLoadingSkeleton
import social.tbone.ui.meadowmark.MeadowmarkFeedViewport
import social.tbone.ui.meadowmark.MeadowmarkAppearanceControls
import social.tbone.ui.meadowmark.MeadowmarkHost
import social.tbone.ui.meadowmark.meadowmarkNoteContainer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Phase 2 visual evidence for production Meadowmark route components.
 * These are full viewport compositions of the actual feed landscape, bottom
 * bar, feed loading skeleton, and Appearance controls; fixture feed rows are
 * deliberately synthetic and never contain account or event data. They are
 * NOT substitutes for full BonyNavHost route captures (tracked in the audit).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class PhaseTwoRouteEvidenceScreenshotTest {
    private data class Viewport(val density: Float, val widthDp: Int, val heightDp: Int, val label: String)
    private val viewports = listOf(
        Viewport(1f, 360, 720, "mdpi"),
        Viewport(2f, 393, 800, "xhdpi"),
        Viewport(2.75f, 411, 840, "xxhdpi"),
    )

    @Test
    fun captureFeedAndAppearanceEvidenceAcrossPalettesStatesAndViewports() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            for (night in listOf(false, true)) {
                for (viewport in viewports) {
                    val feed = render(activity, viewport, night, fontScale = 1f, reduceMotion = false) { _ ->
                        FeedEvidence(scrolled = false)
                    }
                    save(feed, File(out, "phase2-feed-loaded-${mode(night)}-${viewport.label}.png"))

                    val settings = render(activity, viewport, night, fontScale = 1f, reduceMotion = false) { state ->
                        SettingsEvidence(state)
                    }
                    save(settings, File(out, "phase2-settings-appearance-${mode(night)}-${viewport.label}.png"))
                }

                // Route states not represented by the standard viewport set:
                // a scrolled feed, loading with reduced motion, and large text.
                val mid = viewports[1]
                save(
                    render(activity, mid, night, fontScale = 1f, reduceMotion = false) { _ -> FeedEvidence(scrolled = true) },
                    File(out, "phase2-feed-scrolled-${mode(night)}-${mid.label}.png"),
                )
                save(
                    render(activity, mid, night, fontScale = 1f, reduceMotion = true) { _ -> LoadingEvidence() },
                    File(out, "phase2-feed-loading-reduced-motion-${mode(night)}-${mid.label}.png"),
                )
                save(
                    render(activity, mid, night, fontScale = 1.3f, reduceMotion = true) { state -> SettingsEvidence(state) },
                    File(out, "phase2-settings-large-text-reduced-motion-${mode(night)}-${mid.label}.png"),
                )
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun render(
        activity: ComponentActivity,
        viewport: Viewport,
        night: Boolean,
        fontScale: Float,
        reduceMotion: Boolean,
        content: @Composable (MeadowmarkThemeState) -> Unit,
    ): Bitmap {
        val widthPx = (viewport.widthDp * viewport.density).toInt()
        val heightPx = (viewport.heightDp * viewport.density).toInt()
        val state = MeadowmarkThemeState(activity).apply {
            updateMode(if (night) MeadowmarkMode.NIGHT else MeadowmarkMode.DAY)
            updateAmbient(if (reduceMotion) MeadowmarkAmbient.OFF else MeadowmarkAmbient.BALANCED)
            updateReduceMotion(reduceMotion)
            updateReduceTransparency(false)
        }
        val compose = ComposeView(activity)
        activity.setContentView(compose)
        try {
            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(viewport.density, fontScale)) {
                    MeadowmarkHost(state = state) { content(state) }
                }
            }
            compose.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            compose.layout(0, 0, widthPx, heightPx)
            return Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).also { compose.draw(Canvas(it)) }
        } finally {
            compose.disposeComposition()
        }
    }

    @Composable
    private fun FeedEvidence(scrolled: Boolean) {
        val listState = androidx.compose.runtime.remember {
            LazyListState(firstVisibleItemIndex = if (scrolled) 3 else 0)
        }
        Column(Modifier.fillMaxSize().background(dev.meadowmark.theme.Meadowmark.colors.page)) {
            MeadowmarkFeedViewport(Modifier.weight(1f), listState) { viewportModifier ->
                LazyColumn(state = listState, modifier = viewportModifier) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                            Text("T-bone", color = dev.meadowmark.theme.Meadowmark.colors.text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("Follows   Recent   Suggested", color = dev.meadowmark.theme.Meadowmark.colors.textMute, fontSize = 12.sp)
                        }
                    }
                    items((0 until 10).toList(), key = { "audit-note-$it" }) { index ->
                        Column(
                            modifier = (meadowmarkNoteContainer("phase2-audit-note-$index") ?: Modifier)
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Field note ${index + 1}", color = dev.meadowmark.theme.Meadowmark.colors.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "A deterministic sample row for checking landscape contrast and content rhythm.",
                                color = dev.meadowmark.theme.Meadowmark.colors.text,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("reply   repost   like", color = dev.meadowmark.theme.Meadowmark.colors.textMute, fontSize = 11.sp)
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.size(6.dp))
                            }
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
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    private fun SettingsEvidence(state: MeadowmarkThemeState) {
        Column(
            modifier = Modifier.fillMaxSize().birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors)
                .verticalScroll(rememberScrollState())
                .padding(top = 24.dp, bottom = 12.dp),
        ) {
            Text("Settings", Modifier.padding(horizontal = 16.dp), color = dev.meadowmark.theme.Meadowmark.colors.text, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(8.dp))
            MeadowmarkAppearanceControls(state)
        }
    }

    @Composable
    private fun LoadingEvidence() {
        val listState = rememberLazyListState()
        Column(Modifier.fillMaxSize().background(dev.meadowmark.theme.Meadowmark.colors.page)) {
            Box(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    "T-bone  ·  Loading",
                    color = dev.meadowmark.theme.Meadowmark.colors.text,
                    fontSize = 13.sp,
                )
            }
            MeadowmarkFeedViewport(Modifier.weight(1f), listState) { viewportModifier ->
                Box(viewportModifier) { MeadowmarkFeedLoadingSkeleton() }
            }
            MeadowmarkBottomBar(
                selected = BottomTab.HOME,
                onSelect = {},
                hasNotifications = false,
                hasUpdate = false,
                compact = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    private fun save(bitmap: Bitmap, destination: File) {
        FileOutputStream(destination).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun mode(night: Boolean): String = if (night) "night" else "day"
}
