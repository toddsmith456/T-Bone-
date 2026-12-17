package dev.meadowmark.scene

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneGovernorTest {
    @Test fun sustainedFrameJankStepsSceneDownAfterOneBadWindow() {
        val governor = SceneGovernor()
        var now = 1_000_000_000L
        val startedAt = now
        assertFalse(governor.onFrame(now))

        var steppedAt = 0L
        while (now - startedAt < 12_000_000_000L && steppedAt == 0L) {
            // Two display-paced frames, then one 50 ms frame: roughly 33% jank
            // while staying below the pause threshold and keeping a realistic
            // frame count for the 5-second window.
            repeat(2) {
                now += 16_666_667L
                if (governor.onFrame(now)) steppedAt = now
            }
            now += 50_000_000L
            if (governor.onFrame(now)) steppedAt = now
        }

        assertTrue("sustained jank should step the scene down", steppedAt > 0L)
        assertTrue("degradation requires one sustained 5-second window", steppedAt - startedAt >= 5_000_000_000L)
        assertTrue("degradation should react within one window", steppedAt - startedAt < 7_000_000_000L)
    }
}
