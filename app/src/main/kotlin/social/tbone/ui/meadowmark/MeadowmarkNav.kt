package social.tbone.ui.meadowmark

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.meadowmark.components.DewBead
import dev.meadowmark.components.FlowerIcon
import dev.meadowmark.icons.JewelGarden
import dev.meadowmark.morph.LocalMeadowmarkTextures
import dev.meadowmark.theme.Meadowmark
import dev.meadowmark.theme.MeadowmarkMotion
import social.tbone.home.FeedSource
import social.tbone.ui.components.BottomTab

/** Optional per-route backdrop capture supplied only while Meadowmark is active. */
val LocalMeadowmarkDockHazeState = staticCompositionLocalOf<HazeState?> { null }

/** The flower that stands for each bottom-bar tab. */
fun meadowmarkFlower(tab: BottomTab): ImageVector = when (tab) {
    BottomTab.HOME -> JewelGarden.daisy
    BottomTab.COMPOSE -> JewelGarden.buttercup
    BottomTab.NOTIF -> JewelGarden.bellflower
    BottomTab.TOOLS -> JewelGarden.sunflower
    BottomTab.CONF -> JewelGarden.hop
}

/** The flower for any feed source — one per source kind, like the stroke glyphs it replaces. */
fun meadowmarkFlower(source: FeedSource): ImageVector = when (source) {
    is FeedSource.Follows -> JewelGarden.forgetMeNot
    is FeedSource.Clock -> JewelGarden.morningGlory
    is FeedSource.Suggested -> JewelGarden.beeBalm
    is FeedSource.Global -> JewelGarden.dandelion
    is FeedSource.People -> JewelGarden.lilyOfTheValley
    is FeedSource.Relay -> JewelGarden.lavender
    is FeedSource.Hashtag -> JewelGarden.clover
    is FeedSource.Polls -> JewelGarden.pansy
    is FeedSource.Unsupported -> JewelGarden.fiddlehead
}

/**
 * Meadowmark's bottom bar: a floating, softly shadowed shelf carrying the five
 * Jewel Garden flowers. Labels and behaviour are identical to the default bar.
 *
 * The active tab sits on a quiet accent-tinted pill; switching tabs moves the
 * colour and the bloom with springs, so the bar never flickers.
 */
@Composable
fun MeadowmarkBottomBar(
    selected: BottomTab?,
    onSelect: (BottomTab) -> Unit,
    hasNotifications: Boolean,
    hasUpdate: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Meadowmark.colors
    val shape = RoundedCornerShape(26.dp)
    MeadowmarkDockGlassSurface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = colors.ink.copy(alpha = 0.18f),
                spotColor = colors.ink.copy(alpha = 0.22f),
            ),
        shape = shape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = if (compact) 4.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BottomTab.entries.forEach { tab ->
                val active = tab == selected
                val badge = (hasNotifications && tab == BottomTab.NOTIF) || (hasUpdate && tab == BottomTab.TOOLS)
                MeadowmarkBarItem(
                    tab = tab,
                    active = active,
                    badge = badge,
                    compact = compact,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** A dock-only translucent surface so the broader glass kit stays unchanged.
 *
 * The dock floats over the feed landscape (see FeedScreen / WithBottomBar overlay),
 * so this frosted gradient, top sheen, inner rim and fine grain read as smooth
 * glass over sky/meadow and scrolling notes — not as a flat card over page.
 * Haze captures the route content behind the dock and applies GPU blur (native
 * RenderEffect where available, source-render fallback on API 26–30). A light
 * tint, grain, reflection and rim keep the result legible and recognizably glass.
 */
@Composable
private fun MeadowmarkDockGlassSurface(
    modifier: Modifier,
    shape: RoundedCornerShape,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Meadowmark.colors
    val night = colors.isNight
    val solid = Meadowmark.environment.reduceTransparency
    // Frosted but legible over bright landscape: enough surface tint for
    // flower/label contrast, enough translucency for sky/meadow to show through.
    val surfaceAlphas = when {
        solid && night -> listOf(0.92f, 0.97f, 0.94f)
        solid -> listOf(0.94f, 0.98f, 0.96f)
        night -> listOf(0.56f, 0.72f, 0.62f)
        else -> listOf(0.52f, 0.68f, 0.58f)
    }
    val textures = LocalMeadowmarkTextures.current
    val hazeState = LocalMeadowmarkDockHazeState.current
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                hazeState?.let { state ->
                    Modifier.hazeEffect(state = state) {
                        blurEnabled = !solid
                        blurRadius = 20.dp
                        backgroundColor = Color.Transparent
                        tints = listOf(HazeTint(colors.surface.copy(alpha = 0.18f)))
                        fallbackTint = HazeTint(colors.surface.copy(alpha = surfaceAlphas[1]))
                        noiseFactor = if (solid) 0f else 0.10f
                    }
                } ?: Modifier,
            )
            .background(
                Brush.verticalGradient(
                    0f to colors.surface.copy(alpha = surfaceAlphas[0]),
                    0.16f to colors.surface.copy(alpha = surfaceAlphas[1]),
                    1f to colors.surface.copy(alpha = surfaceAlphas[2]),
                ),
                shape,
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (night) 0.45f else 0.85f),
                        colors.rule.copy(alpha = if (solid) 0.85f else 0.60f),
                    ),
                ),
                shape = shape,
            ),
        content = {
            // Fine frost grain behind the tabs (never over text/icons).
            if (textures != null && !solid) {
                Image(
                    bitmap = textures.cloudGrain,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (night) 0.08f else 0.06f },
                    contentScale = ContentScale.FillBounds,
                )
            }
            // Soft top reflection.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (night) 0.10f else 0.22f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            // Crisp top sheen line.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (night) 0.25f else 0.65f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            // Inner rim for a softly lit edge (like MorningDew, quieter).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.dp)
                    .border(
                        width = 0.7.dp,
                        color = Color.White.copy(alpha = if (night) 0.12f else 0.35f),
                        shape = RoundedCornerShape(25.dp),
                    ),
            )
            // Gentle bottom shade to ground the shelf.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                colors.ink.copy(alpha = if (night) 0.18f else 0.08f),
                            ),
                        ),
                    ),
            )
            content()
        },
    )
}

@Composable
private fun MeadowmarkBarItem(
    tab: BottomTab,
    active: Boolean,
    badge: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Meadowmark.colors
    val reduce = Meadowmark.environment.reduceMotion
    val pill by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (reduce) MeadowmarkMotion.instant() else MeadowmarkMotion.gentle(),
        label = "barPill",
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) colors.accent else colors.textMute,
        animationSpec = if (reduce) MeadowmarkMotion.instant() else MeadowmarkMotion.gentle(),
        label = "barLabel",
    )
    val itemShape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clip(itemShape)
            .selectable(
                selected = active,
                interactionSource = interaction,
                indication = ripple(color = colors.accent),
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = if (compact) 4.dp else 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 1.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Active pill behind the flower.
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .height(32.dp)
                    .graphicsLayer {
                        alpha = pill
                        scaleX = 0.72f + 0.28f * pill
                    }
                    .background(
                        Brush.verticalGradient(
                            listOf(colors.accentContainer.copy(alpha = 0.52f), colors.accentContainer.copy(alpha = 0.28f)),
                        ),
                        RoundedCornerShape(16.dp),
                    ),
            )
            FlowerIcon(
                imageVector = meadowmarkFlower(tab),
                contentDescription = if (compact) tab.label else null,
                active = active,
                size = 26.dp,
            )
            if (badge) {
                DewBead(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-8).dp, y = 2.dp),
                    size = 9.dp,
                )
            }
        }
        if (!compact) {
            Text(
                text = tab.label,
                style = TextStyle(
                    fontFamily = MeadowmarkContentFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.6.sp,
                    color = labelColor,
                ),
            )
        }
    }
}
