// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

/** A slightly deeper, continuous birch veneer for Toolbox surfaces. */
public fun Modifier.birchIvyToolroom(colors: MeadowmarkColors): Modifier = birchVeneer(colors, toolroom = true)

/** Quiet botanical plaque for Toolbox cards; no repeating frame or wood seams. */
public fun Modifier.ivyFrame(colors: MeadowmarkColors): Modifier = drawBehind {
    val radius = 16.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to colors.birchShade.copy(alpha = if (colors.isNight) 0.92f else 0.97f),
            1f to colors.birch.copy(alpha = if (colors.isNight) 0.90f else 0.95f),
        ),
        cornerRadius = CornerRadius(radius),
    )
    drawRoundRect(
        color = colors.ivy.copy(alpha = if (colors.isNight) 0.34f else 0.28f),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = 0.9.dp.toPx(), join = StrokeJoin.Round),
    )
    // A single, very quiet inset keyline is retained on this framed card;
    // section-wide brass belongs to the dedicated inlay token, not each row.
    drawRoundRect(
        color = colors.brass.copy(alpha = if (colors.isNight) 0.18f else 0.15f),
        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
        size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
        cornerRadius = CornerRadius((radius - 3.dp.toPx()).coerceAtLeast(0f)),
        style = Stroke(width = 0.55.dp.toPx(), join = StrokeJoin.Round),
    )
}
