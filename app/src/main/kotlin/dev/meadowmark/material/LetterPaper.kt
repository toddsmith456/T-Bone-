// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import dev.meadowmark.theme.MeadowmarkColors
import kotlin.math.sin

/**
 * Authored Birch Bark Letter backing. A quiet, warm paper gradient is laid
 * beneath a finely deckled silhouette; sparse deterministic grain keeps the
 * surface tactile without introducing per-frame allocations or layout shifts.
 */
public fun Modifier.birchLetter(colors: MeadowmarkColors): Modifier = drawWithCache {
    val edge = Path().apply {
        val w = size.width
        val h = size.height
        val step = 22f
        moveTo(0f, 0f)
        var x = 0f
        while (x < w) {
            val nx = (x + step).coerceAtMost(w)
            val wobble = sin(x * 0.043f) * 1.7f + sin(x * 0.017f) * 1.1f
            lineTo(nx, wobble)
            x = nx
        }
        x = w
        var y = 0f
        while (y < h) {
            val ny = (y + step).coerceAtMost(h)
            val wobble = sin(y * 0.039f + 1.2f) * 1.5f + sin(y * 0.021f) * 0.8f
            lineTo(w - wobble, ny)
            y = ny
        }
        y = h
        x = w
        while (x > 0f) {
            val nx = (x - step).coerceAtLeast(0f)
            val wobble = sin(x * 0.031f + 2.4f) * 1.4f + sin(x * 0.019f) * 0.9f
            lineTo(nx, h - wobble)
            x = nx
        }
        y = h
        while (y > 0f) {
            val ny = (y - step).coerceAtLeast(0f)
            val wobble = sin(y * 0.027f + 3.6f) * 1.2f + sin(y * 0.016f) * 0.7f
            lineTo(wobble, ny)
            y = ny
        }
        close()
    }
    val paperWidth = size.width
    val paperHeight = size.height
    val paper = Brush.verticalGradient(
        0f to colors.birch.copy(alpha = 0.99f),
        0.52f to colors.birch,
        1f to colors.birchShade.copy(alpha = 0.96f),
    )
    val grain = buildList {
        // Precompute a subtle, repeatable set of lenticel-like fine fibers.
        for (i in 0 until 34) {
            val x = ((i * 73 + 19) % 997) / 997f * paperWidth
            val y = ((i * 137 + 41) % 991) / 991f * paperHeight
            val length = 5f + (i % 7) * 2.3f
            add(Triple(Offset(x, y), Offset(x + length, y + (i % 3 - 1) * 1.6f), i % 4 == 0))
        }
    }
    onDrawBehind {
        // Fine outside shadow + restrained brass/bark edge gives the sheet a
        // soft curled perimeter without changing any child bounds.
        drawPath(edge, paper)
        drawPath(edge, colors.bark.copy(alpha = if (colors.isNight) 0.13f else 0.10f), style = Stroke(width = 1.6f))
        grain.forEach { (start, end, stronger) ->
            drawLine(
                color = colors.bark.copy(alpha = if (stronger) 0.075f else 0.038f),
                start = start,
                end = end,
                strokeWidth = if (stronger) 1.1f else 0.7f,
            )
        }
        // Soft corner curl highlights, all static and contrast-safe.
        val highlight = Color.White.copy(alpha = if (colors.isNight) 0.045f else 0.28f)
        drawLine(highlight, Offset(7f, 8f), Offset(34f, 8f), 1f)
        drawLine(highlight, Offset(8f, 7f), Offset(8f, 31f), 1f)
        drawLine(highlight, Offset(size.width - 34f, size.height - 8f), Offset(size.width - 7f, size.height - 8f), 1f)
    }
}
