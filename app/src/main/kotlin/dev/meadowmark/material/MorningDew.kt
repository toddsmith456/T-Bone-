// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

/** Leaf-glass backing for notification content; children remain sharp and unmodified. */
public fun Modifier.morningDewCard(colors: MeadowmarkColors): Modifier = drawWithCache {
    val radius = CornerRadius(18.dp.toPx())
    val glass = Brush.verticalGradient(
        0f to colors.surface.copy(alpha = if (colors.isNight) 0.76f else 0.72f),
        0.18f to colors.surface.copy(alpha = if (colors.isNight) 0.90f else 0.88f),
        0.72f to colors.accentContainer.copy(alpha = if (colors.isNight) 0.36f else 0.28f),
        1f to colors.moss.copy(alpha = if (colors.isNight) 0.12f else 0.10f),
    )
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (colors.isNight) 0.10f else 0.25f),
        0.22f to Color.White.copy(alpha = if (colors.isNight) 0.035f else 0.08f),
        0.58f to Color.Transparent,
    )
    val border = colors.moss.copy(alpha = if (colors.isNight) 0.28f else 0.22f)
    onDrawBehind {
        drawRoundRect(brush = glass, cornerRadius = radius)
        drawRoundRect(brush = sheen, cornerRadius = radius)
        // A fine inner rim makes the glass read as a softly lit surface, not a flat outline.
        drawRoundRect(
            color = Color.White.copy(alpha = if (colors.isNight) 0.09f else 0.30f),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            cornerRadius = CornerRadius((18.dp - 1.dp).toPx()),
            style = Stroke(width = 0.7.dp.toPx()),
        )
        drawRoundRect(color = border, cornerRadius = radius, style = Stroke(width = 1.dp.toPx()))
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
        0f to fill.copy(alpha = if (selected) 0.83f else 0.70f),
        0.42f to fill.copy(alpha = if (selected) 0.78f else 0.62f),
        1f to lower.copy(alpha = if (selected) 0.66f else 0.58f),
    )
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (selected) 0.22f else 0.28f),
        0.48f to Color.White.copy(alpha = 0.04f),
        1f to Color.Transparent,
    )
    val border = (if (selected) colors.accent else colors.ruleStrong)
        .copy(alpha = if (selected) 0.42f else 0.34f)
    onDrawBehind {
        drawRoundRect(brush = glass, cornerRadius = radius)
        drawRoundRect(brush = sheen, cornerRadius = radius)
        drawRoundRect(color = border, cornerRadius = radius, style = Stroke(width = 1.dp.toPx()))
    }
}
