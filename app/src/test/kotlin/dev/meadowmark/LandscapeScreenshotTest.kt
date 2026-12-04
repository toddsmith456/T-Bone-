package dev.meadowmark

import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.meadowmark.morph.NoteMaterial
import dev.meadowmark.morph.NoteSurfacePainter
import dev.meadowmark.morph.MeadowmarkTextureSet
import dev.meadowmark.scene.LandscapePainter
import dev.meadowmark.scene.SceneRandom
import dev.meadowmark.theme.MeadowmarkColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import social.tbone.R

/**
 * Art-gate renders: the feed landscape with a column of notes, in day and
 * night, at three densities. Written to `build/meadowmark-shots/` (CI pushes
 * them to the ci-log branch for review). Uses the brush fallback path for the
 * sky, which is what API 26–32 devices draw; Android 13+ uses the AGSL
 * shader with the same colours plus dithering.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class LandscapeScreenshotTest {

    private data class Screen(val name: String, val density: Float, val wDp: Int, val hDp: Int)

    private val screens = listOf(
        Screen("mdpi", 1f, 360, 600),
        Screen("xhdpi", 2f, 393, 640),
        Screen("xxhdpi", 2.75f, 411, 660),
    )

    // Fixture notes (not app copy): name, body line count, time.
    private val notes = listOf(
        Triple("ada", 2, "4m"),
        Triple("kestrel", 4, "12m"),
        Triple("mira.n", 1, "31m"),
        Triple("oakley", 3, "1h"),
        Triple("tamsin", 2, "2h"),
        Triple("juniper", 5, "3h"),
    )

    private val textures: MeadowmarkTextureSet by lazy {
        val resources = RuntimeEnvironment.getApplication().resources
        MeadowmarkTextureSet(
            cloudGrain = decodeTexture(resources, R.drawable.meadowmark_cloud_grain),
            stoneGrain = decodeTexture(resources, R.drawable.meadowmark_stone_grain),
        )
    }

    private fun decodeTexture(resources: android.content.res.Resources, id: Int): ImageBitmap {
        val bitmap = BitmapFactory.decodeResource(resources, id)
            ?: ImageDecoder.decodeBitmap(ImageDecoder.createSource(resources, id)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        return bitmap.asImageBitmap()
    }

    private val lines = listOf(
        "Relay migration finished overnight and everything",
        "looks stable. Thanks to everyone who tested the",
        "new build over the weekend, it made a difference.",
        "Next up: faster profile loading on slow networks.",
        "Notes and replies should feel instant now.",
    )

    @Test
    fun renderLandscapes() {
        val out = File(System.getProperty("meadowmark.shots") ?: "build/meadowmark-shots").apply { mkdirs() }
        for (night in listOf(false, true)) {
            val colors = if (night) MeadowmarkColors.Night else MeadowmarkColors.Day
            val scene = render(screens[2], colors, scrollDp = 0f, cards = false)
            FileOutputStream(File(out, "scene-${if (night) "night" else "day"}.png")).use {
                scene.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            for (scroll in listOf(0, 1)) {
                for (s in screens) {
                    val colors = if (night) MeadowmarkColors.Night else MeadowmarkColors.Day
                    val bmp = render(s, colors, scrollDp = if (scroll == 0) 0f else 150f)
                    val f = File(out, "landscape-${if (night) "night" else "day"}-${s.name}${if (scroll == 1) "-scrolled" else ""}.png")
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }

    private fun render(s: Screen, colors: MeadowmarkColors, scrollDp: Float, cards: Boolean = true): Bitmap {
        val d = s.density
        val w = s.wDp * d
        val h = s.hDp * d
        val image = ImageBitmap(w.toInt(), h.toInt())
        val canvas = Canvas(image)
        val painter = LandscapePainter(useShader = false)
        val material = NoteMaterial(colors, d, textures)
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, canvas, Size(w, h)) {
            with(painter) {
                drawBackdrop(colors)
                drawFarClouds(colors)
                drawAmbient(colors, t = 9.4f, motes = 12, butterfly = true, birdPeriod = 20f)
            }
            val hz = h * 0.5f
            var y = (12f - scrollDp) * d
            for ((i, note) in notes.withIndex()) {
                val (name, bodyLines, time) = note
                val cardH = (14f + 40f + bodyLines * 22f + 8f + 34f) * d
                val cardW = w - 2 * 18f * d
                val left = 18f * d
                if (cards && y + cardH > -40f * d && y < h + 40f * d) {
                    translate(left, y) {
                        val surface = NoteSurfacePainter()
                        surface.ensure(cardW, cardH, d, SceneRandom.seedOf("note-$i-$name"))
                        with(surface) { drawSurface(material, hz - y) }
                        drawNoteText(colors, name, time, bodyLines, d)
                    }
                }
                y += cardH + 20f * d
            }
        }
        return image.asAndroidBitmap()
    }

    private fun DrawScope.drawNoteText(c: MeadowmarkColors, name: String, time: String, bodyLines: Int, d: Float) {
        val nc = drawContext.canvas.nativeCanvas
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        // Avatar.
        p.color = c.accentContainer.toArgb()
        nc.drawCircle(14f * d + 18f * d, 14f * d + 18f * d, 18f * d, p)
        p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        p.textSize = 15f * d
        p.color = c.ink.toArgb()
        nc.drawText(name, 14f * d + 46f * d, 14f * d + 16f * d, p)
        p.typeface = Typeface.SANS_SERIF
        p.textSize = 12f * d
        p.color = c.inkMute.toArgb()
        nc.drawText("npub1…${name.take(3)} · $time", 14f * d + 46f * d, 14f * d + 33f * d, p)
        p.textSize = 15f * d
        p.color = c.ink.toArgb()
        for (l in 0 until bodyLines) {
            nc.drawText(lines[l % lines.size], 14f * d, (14f + 40f + 17f + l * 22f) * d, p)
        }
        p.textSize = 13f * d
        p.color = c.inkMute.toArgb()
        val rowY = (14f + 40f + bodyLines * 22f + 8f + 20f) * d
        nc.drawText("reply 3    boost 1    quote    like 12", 14f * d, rowY, p)
    }
}
