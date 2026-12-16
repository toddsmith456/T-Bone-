// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors
import kotlin.math.sin

private data class PaperFiber(
    val start: Offset,
    val end: Offset,
    val color: Color,
    val width: Float,
)

/**
 * Authored Birch Bark Letter backing. A quiet, warm paper gradient is laid
 * beneath a finely deckled silhouette; softly varied fibers and edge tone keep
 * the sheet tactile without introducing per-frame allocations or layout shifts.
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
        0.42f to colors.birch,
        1f to colors.birchShade.copy(alpha = 0.96f),
    )
    val edgeTone = Brush.horizontalGradient(
        0f to colors.bark.copy(alpha = if (colors.isNight) 0.060f else 0.045f),
        0.055f to Color.Transparent,
        0.93f to Color.Transparent,
        1f to colors.bark.copy(alpha = if (colors.isNight) 0.060f else 0.045f),
    )
    val endTone = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (colors.isNight) 0.035f else 0.13f),
        0.12f to Color.Transparent,
        0.86f to Color.Transparent,
        1f to colors.bark.copy(alpha = if (colors.isNight) 0.040f else 0.028f),
    )
    val fiberCount = 142
    val fiberBasePx = 2.2f.dp.toPx()
    val fiberStepPx = 0.72f.dp.toPx()
    val longFiberBasePx = 14f.dp.toPx()
    val longFiberStepPx = 4f.dp.toPx()
    val edgeLiftPx = 1.6f.dp.toPx()
    val fibers = buildList {
        // Prime-step spacing gives a quiet, non-repeating distribution without
        // a random source or work during drawing.
        for (i in 0 until fiberCount) {
            val x = ((i * 73 + 19) % 997) / 997f * paperWidth
            val y = ((i * 137 + 41) % 991) / 991f * paperHeight
            val length = fiberBasePx + (i * 7 % 11) * fiberStepPx
            val rise = ((i * 5 % 9) - 4) * 0.22f
            val stronger = i % 9 == 0
            val color = if (i % 4 == 0) {
                Color.White.copy(alpha = if (stronger) 0.16f else 0.075f)
            } else {
                colors.bark.copy(alpha = if (stronger) 0.095f else 0.042f)
            }
            add(PaperFiber(Offset(x, y), Offset(x + length, y + rise), color, if (stronger) 0.9f else 0.58f))
        }
        // A few longer, near-transparent fibers make the grain feel organic
        // at phone scale without reading as ruled lines.
        for (i in 0 until 20) {
            val x = ((i * 191 + 67) % 983) / 983f * paperWidth
            val y = ((i * 313 + 83) % 977) / 977f * paperHeight
            val length = longFiberBasePx + (i % 5) * longFiberStepPx
            val rise = ((i % 7) - 3) * 0.38f
            add(PaperFiber(Offset(x, y), Offset(x + length, y + rise), colors.bark.copy(alpha = 0.025f), 0.55f))
        }
    }
    onDrawBehind {
        // A slight lifted edge is visible only at the sheet's perimeter.
        withTransform({ translate(top = edgeLiftPx) }) {
            drawPath(edge, colors.bark.copy(alpha = if (colors.isNight) 0.17f else 0.12f))
        }
        drawPath(edge, paper)
        clipPath(edge) {
            drawRect(brush = edgeTone)
            drawRect(brush = endTone)
            fibers.forEach { fiber ->
                drawLine(color = fiber.color, start = fiber.start, end = fiber.end, strokeWidth = fiber.width)
            }
        }
        drawPath(
            edge,
            colors.bark.copy(alpha = if (colors.isNight) 0.18f else 0.12f),
            style = Stroke(width = 0.9.dp.toPx()),
        )
        // Restrained pale edge catches light without a drawn-on corner ornament.
        drawLine(
            Color.White.copy(alpha = if (colors.isNight) 0.04f else 0.24f),
            Offset(7f, 7f), Offset(34f, 7f), 0.8f,
        )
    }
}
