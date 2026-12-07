package social.tbone.ui.meadowmark

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.meadowmark.scene.MeadowmarkLandscape
import dev.meadowmark.theme.Meadowmark

/**
 * Shared-element note morphs are disabled for now. Their global lookahead pass
 * crashed in Android 17 lazy-feed placement; keep ordinary note rendering stable.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.meadowmarkSharedNote(key: String): Modifier = this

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
