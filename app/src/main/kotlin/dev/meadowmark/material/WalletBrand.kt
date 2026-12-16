// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

/** A single quiet brass gleam behind the existing wallet-confirm action. */
public fun Modifier.brassZapShimmer(colors: MeadowmarkColors): Modifier = drawBehind {
    val radius = 10.dp.toPx()
    drawRoundRect(
        brush = Brush.horizontalGradient(
            0f to Color.Transparent,
            0.42f to colors.brass.copy(alpha = if (colors.isNight) 0.10f else 0.08f),
            0.5f to colors.brass.copy(alpha = if (colors.isNight) 0.26f else 0.20f),
            0.58f to colors.brass.copy(alpha = if (colors.isNight) 0.10f else 0.08f),
            1f to Color.Transparent,
        ),
        cornerRadius = CornerRadius(radius),
    )
    drawLine(
        color = colors.brass.copy(alpha = 0.20f),
        start = Offset(radius, size.height - 1.dp.toPx()),
        end = Offset(size.width - radius, size.height - 1.dp.toPx()),
        strokeWidth = 1.dp.toPx(),
    )
}
