// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors

private data class BirchFiber(
    val path: Path,
    val color: Color,
    val width: Float,
)

/**
 * Continuous, softly lit birch veneer for Settings and companion rooms.
 * The authored fibers are deterministic, fine-grained, and intentionally do
 * not tile into boards, seams, knots, or wallpaper-like repeats.
 */
internal fun Modifier.birchVeneer(colors: MeadowmarkColors, toolroom: Boolean = false): Modifier = drawWithCache {
    val middleMix = if (toolroom) 0.43f else 0.34f
    val lowerMix = if (toolroom) 0.30f else 0.22f
    val middle = androidx.compose.ui.graphics.lerp(colors.birch, colors.birchShade, middleMix)
    val lower = androidx.compose.ui.graphics.lerp(colors.birch, colors.birchShade, lowerMix)
    val base = Brush.verticalGradient(
        0f to colors.birch,
        0.46f to middle,
        1f to lower,
    )
    val light = Brush.horizontalGradient(
        0f to Color.White.copy(alpha = if (colors.isNight) 0.035f else 0.16f),
        0.34f to Color.White.copy(alpha = if (colors.isNight) 0.014f else 0.055f),
        0.78f to Color.Transparent,
        1f to colors.bark.copy(alpha = if (colors.isNight) 0.025f else 0.018f),
    )

    val canvasSize = size
    val fibers = buildList {
        // Coprime modular positions avoid a visible repeating tile while
        // keeping the exact same grain stable across recomposition and frames.
        for (i in 0 until 76) {
            val x = ((i * 137 + 29) % 997) / 997f * canvasSize.width
            val y = ((i * 89 + 67) % 991) / 991f * canvasSize.height
            val length = (13 + (i * 31 % 70)).dp.toPx()
            val lift = (0.35f + (i % 5) * 0.16f).dp.toPx()
            val path = Path().apply {
                moveTo(x, y)
                cubicTo(
                    x + length * 0.28f, y - lift,
                    x + length * 0.68f, y + lift * 0.55f,
                    x + length, y + lift * 0.12f,
                )
            }
            val color = when {
                i % 9 == 0 -> colors.bark.copy(alpha = if (colors.isNight) 0.055f else 0.075f)
                i % 3 == 0 -> Color.White.copy(alpha = if (colors.isNight) 0.022f else 0.045f)
                else -> colors.bark.copy(alpha = if (colors.isNight) 0.022f else 0.034f)
            }
            add(BirchFiber(path, color, if (i % 9 == 0) 0.72f.dp.toPx() else 0.48f.dp.toPx()))
        }
        // A few longer fibers suggest directional wood/paper character without
        // becoming ruled lines. Their positions are not tied to board geometry.
        for (i in 0 until 13) {
            val x = ((i * 211 + 53) % 983) / 983f * canvasSize.width
            val y = ((i * 313 + 101) % 977) / 977f * canvasSize.height
            val length = (52 + (i * 17 % 61)).dp.toPx()
            val path = Path().apply {
                moveTo(x, y)
                cubicTo(x + length * 0.32f, y + 0.35f, x + length * 0.72f, y - 0.45f, x + length, y - 0.1f)
            }
            add(BirchFiber(path, colors.bark.copy(alpha = if (colors.isNight) 0.014f else 0.022f), 0.42f.dp.toPx()))
        }
    }

    onDrawBehind {
        drawRect(base)
        drawRect(light)
        fibers.forEach { fiber ->
            drawPath(fiber.path, fiber.color, style = Stroke(width = fiber.width))
        }
    }
}

/** Continuous birch-veneer room backdrop for Settings and companion surfaces. */
public fun Modifier.birchIvyRoom(colors: MeadowmarkColors): Modifier = birchVeneer(colors)

/** Birch plaque for interactive rows; disabled outside Meadowmark. */
public fun Modifier.birchIvyPlaque(colors: MeadowmarkColors): Modifier = drawBehind {
    val radius = 12.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to colors.birch.copy(alpha = if (colors.isNight) 0.91f else 0.96f),
            1f to colors.birchShade.copy(alpha = if (colors.isNight) 0.86f else 0.91f),
        ),
        cornerRadius = CornerRadius(radius),
    )
    // A fine botanical edge, never a control-state indicator.
    drawRoundRect(
        color = colors.ivy.copy(alpha = if (colors.isNight) 0.26f else 0.20f),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = 0.8.dp.toPx()),
    )
}

/** Subtle inset paper field for calm content or text-entry regions. */
public fun Modifier.birchIvyInset(colors: MeadowmarkColors): Modifier = drawWithCache {
    val radius = 10.dp.toPx()
    val fill = Brush.verticalGradient(
        0f to androidx.compose.ui.graphics.lerp(colors.birch, colors.birchShade, if (colors.isNight) 0.28f else 0.13f),
        1f to androidx.compose.ui.graphics.lerp(colors.birch, colors.birchShade, if (colors.isNight) 0.48f else 0.28f),
    )
    onDrawBehind {
        drawRoundRect(fill, cornerRadius = CornerRadius(radius))
        drawRoundRect(
            colors.bark.copy(alpha = if (colors.isNight) 0.18f else 0.13f),
            cornerRadius = CornerRadius(radius),
            style = Stroke(width = 0.7.dp.toPx()),
        )
    }
}

/** One restrained brass section inlay; callers use this only at hierarchy boundaries. */
public fun Modifier.birchBrassInlay(colors: MeadowmarkColors): Modifier = drawBehind {
    val centerY = size.height / 2f
    val edgeX = 0f
    val endX = size.width
    drawLine(
        color = colors.brass.copy(alpha = if (colors.isNight) 0.40f else 0.34f),
        start = Offset(edgeX, centerY),
        end = Offset(endX, centerY),
        strokeWidth = 0.8.dp.toPx(),
    )
    drawLine(
        color = Color.White.copy(alpha = if (colors.isNight) 0.035f else 0.18f),
        start = Offset(edgeX, centerY + 1.dp.toPx()),
        end = Offset(endX, centerY + 1.dp.toPx()),
        strokeWidth = 0.55.dp.toPx(),
    )
}
