// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Quiet birch-plank room backdrop for Settings and its companion surfaces. */
public fun Modifier.birchIvyRoom(colors: dev.meadowmark.theme.MeadowmarkColors): Modifier = drawBehind {
    val plank = colors.birch
    drawRect(
        Brush.verticalGradient(
            0f to plank,
            0.50f to colors.birchShade,
            1f to plank,
        ),
    )
    val gap = colors.bark.copy(alpha = if (colors.isNight) 0.18f else 0.12f)
    val sheen = Color.White.copy(alpha = if (colors.isNight) 0.025f else 0.11f)
    val boardHeight = 116.dp.toPx()
    var y = 0f
    var row = 0
    while (y < size.height) {
        val stagger = if (row % 2 == 0) 0f else size.width * 0.23f
        drawLine(gap, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        drawLine(sheen, Offset(0f, y + 2.dp.toPx()), Offset(size.width, y + 2.dp.toPx()), 1.dp.toPx())
        val seamX = (size.width * 0.58f + stagger) % size.width.coerceAtLeast(1f)
        drawLine(gap, Offset(seamX, y), Offset(seamX, (y + boardHeight).coerceAtMost(size.height)), 1.dp.toPx())
        // Small, low-contrast lenticels, placed deterministically and kept clear of controls by their subtlety.
        val knotX = size.width * (0.14f + (row % 3) * 0.31f)
        val knotY = y + boardHeight * 0.48f
        drawOval(
            color = colors.bark.copy(alpha = if (colors.isNight) 0.10f else 0.075f),
            topLeft = Offset(knotX, knotY),
            size = androidx.compose.ui.geometry.Size(8.dp.toPx(), 2.dp.toPx()),
            style = Stroke(width = 0.6.dp.toPx()),
        )
        y += boardHeight
        row++
    }
}

/** Birch plaque for interactive rows; disabled outside Meadowmark. */
public fun Modifier.birchIvyPlaque(colors: dev.meadowmark.theme.MeadowmarkColors): Modifier = drawBehind {
    val radius = 12.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to colors.birch.copy(alpha = if (colors.isNight) 0.88f else 0.92f),
            1f to colors.birchShade.copy(alpha = if (colors.isNight) 0.74f else 0.80f),
        ),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
    )
    drawRoundRect(
        color = colors.ivy.copy(alpha = if (colors.isNight) 0.42f else 0.30f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
        style = Stroke(width = 1.dp.toPx()),
    )
}
