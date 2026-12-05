@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package social.tbone.ui.meadowmark

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.meadowmark.scene.MeadowmarkLandscape
import dev.meadowmark.theme.Meadowmark

/** Navigation transition scopes are supplied only for the feed and thread routes. */
val LocalMeadowmarkSharedTransitionScope: ProvidableCompositionLocal<SharedTransitionScope?> =
    staticCompositionLocalOf { null }
val LocalMeadowmarkAnimatedVisibilityScope: ProvidableCompositionLocal<AnimatedVisibilityScope?> =
    staticCompositionLocalOf { null }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MeadowmarkSharedTransitionHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (Meadowmark.active) {
        SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalMeadowmarkSharedTransitionScope provides this) {
                content()
            }
        }
    } else {
        content()
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.meadowmarkSharedNote(key: String): Modifier {
    if (!Meadowmark.active) return this
    val sharedScope = LocalMeadowmarkSharedTransitionScope.current ?: return this
    val visibilityScope = LocalMeadowmarkAnimatedVisibilityScope.current ?: return this
    return with(sharedScope) {
        this@meadowmarkSharedNote.sharedElement(
            state = rememberSharedContentState("meadowmark-note:$key"),
            animatedVisibilityScope = visibilityScope,
        )
    }
}

/**
 * Scene host for Phase 5 social surfaces. When Meadowmark is off, the wrapper
 * calls its content directly; it adds no scene or app-specific
 * state. When on, note rows inherit the live horizon like feed rows do.
 */
@Composable
fun MeadowmarkSocialViewport(
    modifier: Modifier = Modifier,
    motionSource: () -> Pair<Int, Int> = { 0 to 0 },
    itemPositionSource: (String) -> Int? = { null },
    content: @Composable () -> Unit,
) {
    if (Meadowmark.active) {
        MeadowmarkLandscape(
            modifier = modifier,
            motionSource = motionSource,
            itemPositionSource = itemPositionSource,
            content = { content() },
        )
    } else {
        content()
    }
}

/** Keep legacy backgrounds untouched; Meadowmark screens show the scene through them. */
@Composable
fun meadowmarkSocialBackground(fallback: Color): Color =
    if (Meadowmark.active) Color.Transparent else fallback
