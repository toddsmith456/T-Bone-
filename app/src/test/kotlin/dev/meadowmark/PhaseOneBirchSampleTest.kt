package dev.meadowmark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import dev.meadowmark.material.birchBrassInlay
import dev.meadowmark.material.birchIvyInset
import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchIvyRoom
import dev.meadowmark.material.birchIvyToolroom
import dev.meadowmark.material.ivyFrame
import dev.meadowmark.theme.MeadowmarkColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Material art gate: Settings and Toolbox Birch samples, both palettes and three densities. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class PhaseOneBirchSampleTest {
    private data class Screen(val density: Float, val widthDp: Int, val heightDp: Int, val label: String)

    private val screens = listOf(
        Screen(1f, 360, 600, "mdpi"),
        Screen(2f, 393, 640, "xhdpi"),
        Screen(2.75f, 411, 660, "xxhdpi"),
    )

    @Test
    fun renderBirchSettingsAndToolboxSamples() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            for (night in listOf(false, true)) {
                val colors = if (night) MeadowmarkColors.Night else MeadowmarkColors.Day
                for (screen in screens) {
                    save(render(activity, screen, colors, toolbox = false), File(out, "phase1-birch-settings-${mode(night)}-${screen.label}.png"))
                    save(render(activity, screen, colors, toolbox = true), File(out, "phase1-birch-toolbox-${mode(night)}-${screen.label}.png"))
                }
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun render(activity: ComponentActivity, screen: Screen, colors: MeadowmarkColors, toolbox: Boolean): Bitmap {
        val widthPx = (screen.widthDp * screen.density).toInt()
        val heightPx = (screen.heightDp * screen.density).toInt()
        val compose = ComposeView(activity)
        activity.setContentView(compose)
        try {
            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(screen.density)) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .then(if (toolbox) Modifier.birchIvyToolroom(colors) else Modifier.birchIvyRoom(colors))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BasicText(
                            text = if (toolbox) "Toolbox" else "Settings",
                            style = TextStyle(color = colors.text, fontSize = 22.sp),
                        )
                        BasicText(
                            text = if (toolbox) "Your tools" else "Appearance",
                            style = TextStyle(color = colors.textDim, fontSize = 13.sp),
                        )
                        if (toolbox) {
                            repeat(3) { index ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(64.dp).ivyFrame(colors).padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(Modifier.size(34.dp).clip(CircleShape).background(colors.moss.copy(alpha = 0.38f)))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Bar(colors.text, 0.46f + index * 0.04f, 6.dp)
                                        Bar(colors.textMute.copy(alpha = 0.6f), 0.78f, 4.dp)
                                    }
                                }
                            }
                        } else {
                            repeat(2) { index ->
                                Column(
                                    modifier = Modifier.fillMaxWidth().birchIvyPlaque(colors).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Bar(colors.text, if (index == 0) 0.42f else 0.56f, 6.dp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Bar(colors.textMute.copy(alpha = 0.56f), 0.70f, 4.dp)
                                        Spacer(Modifier.weight(1f))
                                        Box(Modifier.size(width = 35.dp, height = 20.dp).clip(CircleShape).background(colors.ivy.copy(alpha = 0.72f)))
                                    }
                                }
                                if (index == 0) Box(Modifier.fillMaxWidth().height(2.dp).birchBrassInlay(colors))
                            }
                            Box(Modifier.fillMaxWidth().height(64.dp).birchIvyInset(colors).padding(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Bar(colors.textDim, 0.33f, 5.dp)
                                    Bar(colors.textMute.copy(alpha = 0.52f), 0.64f, 4.dp)
                                }
                            }
                        }
                    }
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

    @androidx.compose.runtime.Composable
    private fun Bar(color: Color, fraction: Float, height: androidx.compose.ui.unit.Dp) {
        Box(Modifier.fillMaxWidth(fraction).height(height).background(color))
    }

    private fun save(bitmap: Bitmap, destination: File) {
        FileOutputStream(destination).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun mode(night: Boolean): String = if (night) "night" else "day"
}
