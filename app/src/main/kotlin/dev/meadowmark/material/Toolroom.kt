// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

/** A slightly deeper Birch & Ivy plank room reserved for Toolbox surfaces. */
public fun Modifier.birchIvyToolroom(colors: MeadowmarkColors): Modifier = drawBehind {
    val upper = if (colors.isNight) colors.page else colors.birchShade
    val lower = if (colors.isNight) colors.birchShade else colors.birch
    drawRect(Brush.verticalGradient(0f to upper, 0.52f to lower, 1f to upper))
    val seam = colors.bark.copy(alpha = if (colors.isNight) 0.22f else 0.16f)
    val highlight = colors.brass.copy(alpha = if (colors.isNight) 0.10f else 0.13f)
    val plankHeight = 124.dp.toPx()
    var y = 0f
    var row = 0
    while (y < size.height) {
        drawLine(seam, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        drawLine(highlight, Offset(0f, y + 2.dp.toPx()), Offset(size.width, y + 2.dp.toPx()), 1.dp.toPx())
        val seamX = (size.width * (if (row % 2 == 0) 0.34f else 0.69f))
        drawLine(seam, Offset(seamX, y), Offset(seamX, (y + plankHeight).coerceAtMost(size.height)), 1.dp.toPx())
        y += plankHeight
        row++
    }
}

/** Pressed Ivy plaque outline used for Toolbox tools and lock surfaces. */
public fun Modifier.ivyFrame(colors: MeadowmarkColors): Modifier = drawBehind {
    val radius = 16.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to colors.birchShade.copy(alpha = if (colors.isNight) 0.92f else 0.95f),
            1f to colors.birch.copy(alpha = if (colors.isNight) 0.84f else 0.88f),
        ),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
    )
    drawRoundRect(
        color = colors.ivy.copy(alpha = if (colors.isNight) 0.70f else 0.56f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
        style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round),
    )
    // Fine inset brass keyline, kept inside the rounded frame.
    drawRoundRect(
        color = colors.brass.copy(alpha = if (colors.isNight) 0.30f else 0.38f),
        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
        size = androidx.compose.ui.geometry.Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius((radius - 3.dp.toPx()).coerceAtLeast(0f)),
        style = Stroke(width = 0.7.dp.toPx(), join = StrokeJoin.Round),
    )
}
