// SPDX-License-Identifier: MIT
package dev.meadowmark.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkColors
import kotlin.math.PI
import kotlin.math.sin

/** Frosted, low-contrast glass used by audio and voice surfaces over birch. */
public fun Modifier.meadowmarkMediaGlass(colors: MeadowmarkColors): Modifier = drawBehind {
    val radius = 16.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to colors.surface.copy(alpha = if (colors.isNight) 0.86f else 0.88f),
            1f to colors.cloudShade.copy(alpha = if (colors.isNight) 0.82f else 0.78f),
        ),
        cornerRadius = CornerRadius(radius),
    )
    drawRoundRect(
        color = colors.ivy.copy(alpha = if (colors.isNight) 0.42f else 0.30f),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = 1.dp.toPx()),
    )
    drawLine(
        color = colors.cloud.copy(alpha = if (colors.isNight) 0.07f else 0.32f),
        start = Offset(radius, 1.dp.toPx()),
        end = Offset(size.width - radius, 1.dp.toPx()),
        strokeWidth = 1.dp.toPx(),
    )
}

/** Quiet geohash terrain: layered moss/stone with sparse topographic contours. */
public fun Modifier.geohashTerrain(colors: MeadowmarkColors): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(colors.stoneDeep, colors.stoneMid, colors.moss.copy(alpha = 0.76f))))
    val contour = colors.lichen.copy(alpha = if (colors.isNight) 0.10f else 0.14f)
    val spacing = 78.dp.toPx()
    var row = 0
    var y = spacing * 0.42f
    while (y < size.height + spacing) {
        var col = 0
        var x = spacing * 0.34f + (row % 2) * spacing * 0.48f
        while (x < size.width + spacing) {
            val width = spacing * (0.38f + ((row + col) % 3) * 0.08f)
            val height = spacing * 0.20f
            drawOval(
                color = contour,
                topLeft = Offset(x, y),
                size = Size(width, height),
                style = Stroke(width = 0.7.dp.toPx()),
            )
            x += spacing * 1.36f
            col++
        }
        y += spacing * 1.12f
        row++
    }
}

/** Rounded river-stone chat bubble. */
public fun Modifier.geohashStone(colors: MeadowmarkColors, own: Boolean): Modifier = drawBehind {
    val radius = 15.dp.toPx()
    val base = if (own) colors.stoneMid else colors.stone
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to base.copy(alpha = if (colors.isNight) 0.92f else 0.96f),
            1f to colors.stoneDeep.copy(alpha = if (own) 0.90f else 0.76f),
        ),
        cornerRadius = CornerRadius(radius),
    )
    drawRoundRect(
        color = (if (own) colors.brass else colors.lichen).copy(alpha = if (colors.isNight) 0.32f else 0.42f),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/** Birch calendar squares with a pressed-bloom marker for days containing events. */
public fun Modifier.birchCalendarCell(
    colors: MeadowmarkColors,
    hasEvents: Boolean,
    selected: Boolean,
): Modifier = drawBehind {
    if (size.width <= 0f || size.height <= 0f) return@drawBehind
    val inset = 0.5.dp.toPx()
    val radius = 3.dp.toPx()
    drawRoundRect(
        color = colors.birch.copy(alpha = if (colors.isNight) 0.54f else 0.62f),
        topLeft = Offset(inset, inset),
        size = Size((size.width - inset * 2).coerceAtLeast(0f), (size.height - inset * 2).coerceAtLeast(0f)),
        cornerRadius = CornerRadius(radius),
    )
    drawRoundRect(
        color = (if (selected) colors.brass else colors.bark).copy(alpha = if (selected) 0.58f else 0.14f),
        topLeft = Offset(inset, inset),
        size = Size((size.width - inset * 2).coerceAtLeast(0f), (size.height - inset * 2).coerceAtLeast(0f)),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = if (selected) 1.2.dp.toPx() else 0.55.dp.toPx()),
    )
    if (hasEvents) {
        val cx = size.width - 8.dp.toPx()
        val cy = 9.dp.toPx()
        val petal = 1.45.dp.toPx()
        val orbit = 2.3.dp.toPx()
        val petalColor = colors.accent.copy(alpha = 0.78f)
        repeat(5) { i ->
            val angle = (i * 72.0 - 90.0) * PI / 180.0
            val px = cx + sin(angle).toFloat() * orbit
            val py = cy - kotlin.math.cos(angle).toFloat() * orbit
            drawCircle(petalColor, petal, Offset(px, py))
        }
        drawCircle(colors.brass.copy(alpha = 0.92f), 1.0.dp.toPx(), Offset(cx, cy))
    }
}

/** Fine grass-like audio trace; decorative only and never driven by recording data. */
public fun Modifier.meadowmarkGrassTrace(colors: MeadowmarkColors): Modifier = drawBehind {
    if (size.width <= 0f || size.height <= 0f) return@drawBehind
    val baseline = size.height * 0.78f
    val step = 4.dp.toPx().coerceAtLeast(1f)
    var x = 2.dp.toPx()
    var blade = 0
    while (x < size.width) {
        val envelope = 0.22f + 0.72f * kotlin.math.abs(sin(blade * 0.37f))
        val height = (size.height * 0.72f * envelope).coerceAtMost(size.height * 0.78f)
        val lean = ((blade % 5) - 2) * 0.42.dp.toPx()
        drawLine(
            color = (if (blade % 4 == 0) colors.brass else colors.ivy).copy(alpha = if (colors.isNight) 0.62f else 0.50f),
            start = Offset(x, baseline),
            end = Offset(x + lean, baseline - height),
            strokeWidth = if (blade % 3 == 0) 1.1.dp.toPx() else 0.7.dp.toPx(),
            cap = StrokeCap.Round,
        )
        x += step
        blade++
    }
}
