package dev.meadowmark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import org.junit.Assert.assertFalse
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
import java.io.File
import java.io.FileOutputStream

/** Component captures for Renewal Phase 4; these are not complete Settings or BonyNavHost routes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class RenewalPhaseFourVisualScreenshotTest {
    @Test
    fun captureGlassDockAndBrassSettingsBoundaries() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            for (night in listOf(false, true)) {
                val standard = render(activity, night, reduceTransparency = false)
                val opaque = render(activity, night, reduceTransparency = true)
                assertFalse("Reduce transparency must visibly change the dock", standard.sameAs(opaque))
                val palette = if (night) "night" else "day"
                save(standard, File(out, "phase4-dock-and-settings-divider-$palette-glass-xhdpi.png"))
                save(opaque, File(out, "phase4-dock-and-settings-divider-$palette-opaque-xhdpi.png"))
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun render(activity: ComponentActivity, night: Boolean, reduceTransparency: Boolean): Bitmap {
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
                    MeadowmarkHost(state = state) { EvidenceComposition() }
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
    private fun EvidenceComposition() {
        val colors = dev.meadowmark.theme.Meadowmark.colors
        Column(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .birchIvyRoom(colors)
                    .padding(horizontal = 18.dp, vertical = 24.dp),
            ) {
                Text("ACCOUNT", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                MeadowmarkSettingsDivider(fallbackColor = colors.rule)
                Text("manage relays", Modifier.padding(vertical = 16.dp), color = colors.text, fontSize = 16.sp)
                MeadowmarkSettingsDivider(fallbackColor = colors.rule)
                Text("appearance", Modifier.padding(vertical = 16.dp), color = colors.text, fontSize = 16.sp)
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

    private fun save(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
