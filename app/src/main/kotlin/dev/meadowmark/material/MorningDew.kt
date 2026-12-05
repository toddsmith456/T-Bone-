// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

/** Leaf-glass backing for notification content; children remain sharp and unmodified. */
public fun Modifier.morningDewCard(colors: MeadowmarkColors): Modifier = drawBehind {
    val radius = CornerRadius(18.dp.toPx())
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to colors.surface.copy(alpha = if (colors.isNight) 0.82f else 0.80f),
            0.22f to colors.surface.copy(alpha = if (colors.isNight) 0.94f else 0.91f),
            1f to colors.accentContainer.copy(alpha = if (colors.isNight) 0.36f else 0.34f),
        ),
        cornerRadius = radius,
    )
    drawRoundRect(
        color = colors.moss.copy(alpha = 0.24f),
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
    )
    // A restrained top-left dew glint, not a badge or extra interface text.
    drawCircle(
        color = colors.dew.copy(alpha = 0.18f),
        radius = 8.dp.toPx(),
        center = androidx.compose.ui.geometry.Offset(18.dp.toPx(), 12.dp.toPx()),
    )
}

/** Frosted chip material used by existing notification filter controls. */
public fun Modifier.morningDewChip(
    colors: MeadowmarkColors,
    selected: Boolean,
): Modifier = drawBehind {
    val radius = CornerRadius(size.height / 2f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to (if (selected) colors.accentContainer else colors.surface).copy(alpha = 0.84f),
            1f to (if (selected) colors.accentContainer else colors.surfaceAlt).copy(alpha = 0.74f),
        ),
        cornerRadius = radius,
    )
    drawRoundRect(
        color = (if (selected) colors.accent else colors.ruleStrong).copy(alpha = if (selected) 0.48f else 0.42f),
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
    )
}
