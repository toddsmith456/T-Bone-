package social.tbone.ui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.tbone.FeedRegressionActivity
import social.tbone.ui.theme.BonyTheme

@RunWith(AndroidJUnit4::class)
class StableMediaFrameTest {
    @get:Rule val compose = createAndroidComposeRule<FeedRegressionActivity>()

    @Test fun decodeTrackChangesAndRecycledRowsKeepTheirFrame() {
        val mounted = mutableStateOf(true)
        val decoded = mutableStateOf(16f / 9f)
        compose.setContent {
            BonyTheme {
                val holder = rememberSaveableStateHolder()
                if (mounted.value) holder.SaveableStateProvider("note-id") {
                    StableMediaFrame("file:///test-video", null) { record ->
                        val candidate = decoded.value
                        SideEffect { record(candidate) }
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
        compose.waitForIdle()
        val bounds = compose.onNodeWithTag("stable-media-frame").fetchSemanticsNode().boundsInRoot
        repeat(8) { index ->
            compose.runOnIdle { decoded.value = if (index % 2 == 0) 0.5625f else 1.778f }
            compose.waitForIdle()
            assertEquals(bounds, compose.onNodeWithTag("stable-media-frame").fetchSemanticsNode().boundsInRoot)
        }
        compose.runOnIdle { mounted.value = false }
        compose.waitForIdle()
        compose.runOnIdle { mounted.value = true }
        compose.waitForIdle()
        assertEquals(bounds, compose.onNodeWithTag("stable-media-frame").fetchSemanticsNode().boundsInRoot)
    }
}
