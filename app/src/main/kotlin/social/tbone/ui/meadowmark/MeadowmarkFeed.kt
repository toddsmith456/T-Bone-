package social.tbone.ui.meadowmark

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.meadowmark.morph.MeadowmarkNoteCoreShape
import dev.meadowmark.morph.meadowmarkNoteSurface
import dev.meadowmark.scene.LocalMeadowmarkHorizon
import dev.meadowmark.scene.MeadowmarkLandscape
import dev.meadowmark.theme.Meadowmark

/*
 * Feed adapters: the only code that places Meadowmark's landscape and note
 * surfaces into T-Bone's feed. Every function here is a no-op (and allocates
 * nothing) when another engine is active.
 */

/** Side gutter between a note surface and the screen edge. */
private val NoteGutter = 18.dp

/** Half the vertical gap between consecutive notes (20 dp in total). */
private val NoteHalfGap = 10.dp

/**
 * Hosts the feed viewport. With Meadowmark active the viewport sits inside the
 * landscape (sky above, meadow below, horizon at its centre); otherwise
 * [content] receives [modifier] unchanged and nothing else is composed.
 */
@Composable
fun MeadowmarkFeedViewport(
    modifier: Modifier,
    listState: LazyListState,
    content: @Composable (Modifier) -> Unit,
) {
    if (Meadowmark.active) {
        // Read the scroll position's snapshot state directly: LazyListInfo can
        // retain the previous placement while a hardware layer is replayed.
        // Surface draw nodes observe these reads and redraw for every move.
        MeadowmarkLandscape(
            modifier = modifier,
            motionSource = {
                val firstVisible = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                listState.firstVisibleItemIndex to (firstVisible?.offset?.let { -it } ?: listState.firstVisibleItemScrollOffset)
            },
            itemPositionSource = { key ->
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
            },
        ) {
            content(Modifier.fillMaxSize())
        }
    } else {
        content(modifier)
    }
}

/** True when this composable is inside the Meadowmark feed landscape. */
@Composable
fun meadowmarkInLandscape(): Boolean = Meadowmark.active && LocalMeadowmarkHorizon.current != null

/**
 * The container for one feed row inside the landscape: gutters, the cloud /
 * stone surface seeded by [key], and a clip so press feedback stays inside the
 * surface. Null outside the landscape (callers keep their existing container).
 */
@Composable
fun meadowmarkNoteContainer(key: String, landmark: Boolean = false): Modifier? {
    if (!meadowmarkInLandscape()) return null
    val gutter = if (landmark) 11.dp else NoteGutter
    return Modifier
        .padding(horizontal = gutter, vertical = NoteHalfGap)
        .meadowmarkNoteSurface(key)
        .clip(MeadowmarkNoteCoreShape)
}
