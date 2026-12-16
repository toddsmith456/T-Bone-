// SPDX-License-Identifier: MIT
package social.tbone.ui.meadowmark

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.meadowmark.components.DewBead
import dev.meadowmark.components.FlowerIcon
import dev.meadowmark.components.MeadowmarkPillButton
import dev.meadowmark.icons.JewelGarden
import dev.meadowmark.theme.Meadowmark

/**
 * Rain & Rainbow indicator. The standard Material pull gesture and threshold are
 * retained; only the indicator art changes. Rain tracks pull distance, and the
 * rainbow resolves into view when a refresh is underway.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.MeadowmarkRainRainbowIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
) {
    val colors = Meadowmark.colors
    val rainbow = listOf(
        Color(0xFFE97868), Color(0xFFF2B85D), Color(0xFFE7D56F),
        Color(0xFF84BB79), Color(0xFF75AEE2), Color(0xFFAA8BD0),
    )
    val progress = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
    if (progress <= 0f && !isRefreshing) return
    val indicatorSize = 44.dp
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(y = (progress * PullToRefreshDefaults.PositionalThreshold.value - indicatorSize.value / 2f).dp)
            .size(indicatorSize)
            .shadow(5.dp, CircleShape)
            .clip(CircleShape)
            .background(colors.surface.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(32.dp)) {
            val stroke = 2.4.dp.toPx()
            val arcSize = Size(size.width * 0.84f, size.height * 0.84f)
            val arcTop = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
            // Rainbow arc is a set of slim nested bands, not a spinner; it fades
            // in at the threshold and is fully visible while new notes arrive.
            val visible = ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f)
            rainbow.forEachIndexed { index, color ->
                val inset = index * stroke * 0.68f
                drawArc(
                    color = color.copy(alpha = 0.82f * visible),
                    startAngle = 202f,
                    sweepAngle = 136f,
                    useCenter = false,
                    topLeft = Offset(arcTop.x + inset, arcTop.y + inset),
                    size = Size(arcSize.width - inset * 2f, arcSize.height - inset * 2f),
                    style = Stroke(width = stroke * 0.72f, cap = StrokeCap.Round),
                )
            }
            // A faint horizon ripple appears beneath the rain as the pull builds.
            val rippleAlpha = 0.24f * progress
            for (ring in 0..1) {
                val inset = ring * 2.5.dp.toPx()
                drawArc(
                    color = colors.dew.copy(alpha = rippleAlpha * (1f - ring * 0.32f)),
                    startAngle = 18f,
                    sweepAngle = 144f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.27f + inset, size.height * 0.44f + inset * 0.25f),
                    size = Size(size.width * 0.46f - inset * 2f, size.height * 0.42f - inset * 0.5f),
                    style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            // Fine rain slants, brighter while the user is still pulling.
            val rainAlpha = if (isRefreshing) 0.45f else (progress * 0.58f)
            val baseY = size.height * 0.57f
            for (i in 0..2) {
                val x = size.width * (0.29f + i * 0.21f)
                drawLine(
                    color = colors.dew.copy(alpha = rainAlpha),
                    start = Offset(x, baseY),
                    end = Offset(x - 1.6.dp.toPx(), baseY + 5.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** Small, accessible count pill anchored over the feed when newer notes are buffered. */
@Composable
fun MeadowmarkNewNotesPill(
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (count <= 0) return
    val colors = Meadowmark.colors
    MeadowmarkPillButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        FlowerIcon(
            imageVector = JewelGarden.morningGlory,
            contentDescription = null,
            active = true,
            size = 17.dp,
        )
        Spacer(Modifier.width(7.dp))
        androidx.compose.material3.Text(
            text = "$count new",
            color = colors.text,
            fontFamily = social.tbone.ui.meadowmark.MeadowmarkContentFont,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
        )
        Spacer(Modifier.width(5.dp))
        DewBead(size = 7.dp)
    }
}

/**
 * Meadowmark's loading shimmer: ghost rows use the same note gutter and surface
 * geometry as loaded cards, with a low-contrast moving highlight and no copy.
 */
@Composable
fun MeadowmarkFeedLoadingSkeleton() {
    val colors = Meadowmark.colors
    val reduce = Meadowmark.environment.reduceMotion
    val sweep = if (reduce) 0.45f else run {
        val transition = rememberInfiniteTransition(label = "meadowmarkFeedShimmer")
        val value by transition.animateFloat(
            initialValue = -0.7f,
            targetValue = 1.7f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1650, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerSweep",
        )
        value
    }
    val shimmer = Brush.linearGradient(
        colors = listOf(
            colors.surfaceAlt.copy(alpha = 0.48f),
            colors.surfaceHigh.copy(alpha = 0.76f),
            colors.surfaceAlt.copy(alpha = 0.48f),
        ),
        start = Offset(sweep * 320f, 0f),
        end = Offset(sweep * 320f + 220f, 120f),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 2.dp)
            .clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        repeat(4) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (index == 1) 192.dp else 146.dp)
                    .then(meadowmarkNoteContainer("meadowmark-loading-$index") ?: Modifier.clip(RoundedCornerShape(22.dp))),
            ) {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(shimmer))
                        Column(Modifier.padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.width(112.dp).height(8.dp).clip(CircleShape).background(shimmer))
                            Box(Modifier.width(76.dp).height(6.dp).clip(CircleShape).background(shimmer))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth(0.92f).height(8.dp).clip(CircleShape).background(shimmer))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.68f).height(8.dp).clip(CircleShape).background(shimmer))
                    if (index == 1) {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp)).background(shimmer))
                    }
                }
            }
        }
    }
}
