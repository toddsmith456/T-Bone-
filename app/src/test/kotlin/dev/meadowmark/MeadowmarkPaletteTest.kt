package dev.meadowmark

import androidx.compose.ui.graphics.Color
import dev.meadowmark.theme.MeadowmarkAccent
import dev.meadowmark.theme.MeadowmarkColors
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Contrast floors for both times of day (WCAG 2.x relative luminance).
 * A palette tweak that drops any pairing below its floor fails the build.
 */
class MeadowmarkPaletteTest {

    private fun channel(c: Float): Double =
        if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(c: Color): Double =
        0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun assertContrast(label: String, fg: Color, bg: Color, floor: Double) {
        val ratio = contrast(fg, bg)
        assertTrue("$label contrast ${"%.2f".format(ratio)} < $floor", ratio >= floor)
    }

    private fun checkPalette(name: String, p: MeadowmarkColors) {
        // Note ink never changes as a note crosses the horizon: it must hold on both surfaces.
        assertContrast("$name ink/cloud", p.ink, p.cloud, 7.0)
        assertContrast("$name ink/stone", p.ink, p.stone, 7.0)
        assertContrast("$name inkMute/cloud", p.inkMute, p.cloud, 4.5)
        assertContrast("$name inkMute/stone", p.inkMute, p.stone, 4.5)
        // Legacy screens read one global text colour (BonyColors), so the
        // interface text family must also hold on every note surface, including
        // the darkest point of each surface's gradient.
        val stoneShade = dev.meadowmark.morph.NoteMaterial.stoneShade(p)
        for ((label, bg) in listOf("cloud" to p.cloud, "cloudShade" to p.cloudShade, "stone" to p.stone, "stoneShade" to stoneShade)) {
            assertContrast("$name text/$label", p.text, bg, 7.0)
            assertContrast("$name ink/$label", p.ink, bg, 7.0)
            assertContrast("$name inkDim/$label", p.inkDim, bg, 4.5)
            assertContrast("$name inkMute/$label", p.inkMute, bg, 4.5)
            assertContrast("$name danger/$label", p.danger, bg, 4.5)
            assertContrast("$name warn/$label", p.warn, bg, 4.5)
            MeadowmarkAccent.entries.forEach { swatch ->
                assertContrast("$name ${swatch.name}/$label", p.withAccent(swatch).accent, bg, 4.5)
            }
        }
        // Captions that sit directly on the sky (list header/footer rows).
        assertContrast("$name inkMute/skyHigh", p.inkMute, p.skyHigh, 4.5)
        assertContrast("$name inkMute/skyLow", p.inkMute, p.skyLow, 4.5)
        // The enabled Meadowmark Send action uses a deliberately dark foreground
        // across both palettes and the animated day/night transition.
        assertContrast("$name enabled Send/onBrass", p.onBrass, p.brass, 4.5)
        // Interface text.
        assertContrast("$name text/page", p.text, p.page, 7.0)
        assertContrast("$name text/surface", p.text, p.surface, 7.0)
        assertContrast("$name text/birch", p.text, p.birch, 7.0)
        // Meadowmark Appearance radio-segment boundaries use TextDim so the
        // unselected controls remain discernible over both Birch room tones.
        assertContrast("$name appearance segment/birch", p.textDim, p.birch, 3.0)
        assertContrast("$name appearance segment/birchShade", p.textDim, p.birchShade, 3.0)
        // The short Settings group inlay is a non-text boundary; retain a
        // three-to-one floor against both Birch room tones.
        assertContrast("$name brass inlay/birch", p.brassInlay, p.birch, 3.0)
        assertContrast("$name brass inlay/birchShade", p.brassInlay, p.birchShade, 3.0)
        assertContrast("$name textDim/surface", p.textDim, p.surface, 4.5)
        assertContrast("$name textMute/page", p.textMute, p.page, 4.5)
        assertContrast("$name textMute/surface", p.textMute, p.surface, 4.5)
        assertContrast("$name danger/surface", p.danger, p.surface, 4.5)
        assertContrast("$name warn/surface", p.warn, p.surface, 4.5)
        // Every accent swatch, as it is actually applied for this time of day.
        MeadowmarkAccent.entries.forEach { swatch ->
            val applied = p.withAccent(swatch)
            assertContrast("$name ${swatch.name}/page", applied.accent, p.page, 4.5)
            assertContrast("$name ${swatch.name}/surface", applied.accent, p.surface, 4.5)
        }
    }

    @Test fun dayMeetsContrastFloors() = checkPalette("day", MeadowmarkColors.Day)

    @Test fun nightMeetsContrastFloors() = checkPalette("night", MeadowmarkColors.Night)

    @Test fun lerpEndpointsAreExact() {
        val d = MeadowmarkColors.Day
        val n = MeadowmarkColors.Night
        assertTrue(MeadowmarkColors.lerp(d, n, 0f) === d)
        assertTrue(MeadowmarkColors.lerp(d, n, 1f) === n)
        val mid = MeadowmarkColors.lerp(d, n, 0.5f)
        assertTrue(mid.night == 0.5f)
        for (step in 0..100) {
            val palette = MeadowmarkColors.lerp(d, n, step / 100f)
            assertContrast("Send/onBrass transition $step", palette.onBrass, palette.brass, 4.5)
        }
    }
}
