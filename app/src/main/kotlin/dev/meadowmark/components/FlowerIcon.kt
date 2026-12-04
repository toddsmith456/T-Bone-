// SPDX-License-Identifier: MIT
package dev.meadowmark.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.Meadowmark
import dev.meadowmark.theme.MeadowmarkMotion

/**
 * A full-colour Jewel Garden glyph with Meadowmark's active/inactive treatment.
 *
 * Inactive flowers keep their colour but rest at reduced saturation and
 * opacity, so a row of them stays calm; the active one opens to full colour
 * with a small spring bloom. The art itself is never recoloured.
 */
@Composable
public fun FlowerIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    active: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val reduce = Meadowmark.environment.reduceMotion
    val spec = if (reduce) MeadowmarkMotion.instant<Float>() else MeadowmarkMotion.gentle()
    val saturation by animateFloatAsState(if (active) 1f else INACTIVE_SATURATION, spec, label = "flowerSat")
    val alpha by animateFloatAsState(if (active) 1f else INACTIVE_ALPHA, spec, label = "flowerAlpha")
    val scale by animateFloatAsState(if (active && !reduce) ACTIVE_SCALE else 1f, spec, label = "flowerScale")
    val filter = remember(saturation) {
        if (saturation >= 0.999f) null
        else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
    }
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        colorFilter = filter,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            },
    )
}

/**
 * A single dew bead — Meadowmark's unread / update indicator. A refracting
 * droplet: deep at the rim, bright toward the light, with a specular point.
 */
@Composable
public fun DewBead(
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
    color: Color = Meadowmark.colors.dew,
) {
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val r = this.size.minDimension / 2f
                val c = Offset(this.size.width / 2f, this.size.height / 2f)
                val deep = Color(
                    red = color.red * 0.55f,
                    green = color.green * 0.6f,
                    blue = color.blue * 0.75f,
                    alpha = 1f,
                )
                val body = Brush.radialGradient(
                    0f to Color.White,
                    0.35f to color,
                    1f to deep,
                    center = Offset(c.x - r * 0.35f, c.y - r * 0.4f),
                    radius = r * 1.5f,
                )
                val shadow = Brush.radialGradient(
                    0f to Color.Black.copy(alpha = 0.22f),
                    1f to Color.Transparent,
                    center = Offset(c.x, c.y + r * 0.35f),
                    radius = r * 1.25f,
                )
                val glint = Size(r * 0.62f, r * 0.42f)
                onDrawBehind {
                    drawCircle(shadow, radius = r * 1.25f, center = Offset(c.x, c.y + r * 0.35f))
                    drawCircle(body, radius = r, center = c)
                    drawCircle(deep.copy(alpha = 0.55f), radius = r, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.14f))
                    drawOval(
                        Color.White.copy(alpha = 0.9f),
                        topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.66f),
                        size = glint,
                    )
                }
            },
    )
}

private const val INACTIVE_SATURATION = 0.55f
private const val INACTIVE_ALPHA = 0.86f
private const val ACTIVE_SCALE = 1.06f
