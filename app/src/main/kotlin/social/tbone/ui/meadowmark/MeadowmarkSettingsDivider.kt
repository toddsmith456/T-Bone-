package social.tbone.ui.meadowmark

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.Meadowmark

/**
 * Settings group boundary: a warm birch/bark rule with a centered brass inlay
 * when Meadowmark is active. The base is intentionally warm (not the blue-gray
 * interface rule) so it reads as part of the Birch room; the brass is reserved
 * for hierarchy boundaries only. Dense row separators use
 * [MeadowmarkSettingsRowRule] (warm neutral, no brass). Non-Meadowmark themes
 * keep the supplied fallback color exactly.
 */
@Composable
fun MeadowmarkSettingsDivider(
    fallbackColor: Color,
    modifier: Modifier = Modifier,
) {
    val active = Meadowmark.active
    val colors = Meadowmark.colors
    if (!active) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(fallbackColor),
        )
        return
    }
    // Warm base: bark at low alpha over birch. Visible as a nature-tinted
    // hairline without turning the boundary metallic.
    val baseColor = colors.bark.copy(alpha = if (colors.isNight) 0.28f else 0.22f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Full-width warm hairline (1 dp, centered in the 2 dp box).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(baseColor),
        )
        // Centered brass inlay: 72 dp, 2 dp tall, fading to transparent at the
        // edges so it reads as a polished inlay, not a gold stripe. The center
        // uses the contrast-tested brassInlay token (≥3:1 vs both Birch tones).
        Box(
            modifier = Modifier
                .width(72.dp)
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            colors.brassInlay.copy(alpha = 0.55f),
                            colors.brassInlay,
                            colors.brassInlay.copy(alpha = 0.55f),
                            Color.Transparent,
                        ),
                    ),
                    RoundedCornerShape(1.dp),
                ),
        )
        // Fine white highlight below the inlay (like birchBrassInlay).
        Box(
            modifier = Modifier
                .width(72.dp)
                .height(0.7.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (colors.isNight) 0.10f else 0.35f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}

/**
 * Dense in-section row separator: warm neutral hairline on Birch, no brass.
 * Keeps hierarchy clear (brass = group boundary, warm = row) without
 * over-metallicizing every row. Non-Meadowmark keeps the fallback exactly.
 */
@Composable
fun MeadowmarkSettingsRowRule(
    fallbackColor: Color,
    modifier: Modifier = Modifier,
) {
    val active = Meadowmark.active
    val colors = Meadowmark.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                if (active) colors.bark.copy(alpha = if (colors.isNight) 0.16f else 0.13f)
                else fallbackColor,
            ),
    )
}
