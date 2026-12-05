// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

/** Leaf-glass backing for notification content; children remain sharp and unmodified. */
public fun Modifier.morningDewCard(colors: MeadowmarkColors): Modifier = drawWithCache {
    val radius = CornerRadius(18.dp.toPx())
    val glass = Brush.verticalGradient(
        0f to colors.surface.copy(alpha = if (colors.isNight) 0.82f else 0.80f),
        0.22f to colors.surface.copy(alpha = if (colors.isNight) 0.94f else 0.91f),
        1f to colors.accentContainer.copy(alpha = if (colors.isNight) 0.36f else 0.34f),
    )
    val border = colors.moss.copy(alpha = 0.24f)
    val glintCenter = Offset(18.dp.toPx(), 12.dp.toPx())
    val glintRadius = 8.dp.toPx()
    onDrawBehind {
        drawRoundRect(brush = glass, cornerRadius = radius)
        drawRoundRect(color = border, cornerRadius = radius, style = Stroke(width = 1.dp.toPx()))
        // A restrained top-left dew glint, not a badge or extra interface text.
        drawCircle(color = colors.dew.copy(alpha = 0.18f), radius = glintRadius, center = glintCenter)
    }
}

/** Frosted chip material used by existing notification filter controls. */
public fun Modifier.morningDewChip(
    colors: MeadowmarkColors,
    selected: Boolean,
): Modifier = drawWithCache {
    val radius = CornerRadius(size.height / 2f)
    val fill = if (selected) colors.accentContainer else colors.surface
    val lower = if (selected) colors.accentContainer else colors.surfaceAlt
    val glass = Brush.verticalGradient(
        0f to fill.copy(alpha = 0.84f),
        1f to lower.copy(alpha = 0.74f),
    )
    val border = (if (selected) colors.accent else colors.ruleStrong)
        .copy(alpha = if (selected) 0.48f else 0.42f)
    onDrawBehind {
        drawRoundRect(brush = glass, cornerRadius = radius)
        drawRoundRect(color = border, cornerRadius = radius, style = Stroke(width = 1.dp.toPx()))
    }
}
