package dev.meadowmark.scene

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneGovernorTest {
    @Test fun sustainedFrameJankStepsSceneDownAfterTwoBadWindows() {
        val governor = SceneGovernor()
        var now = 1_000_000_000L
        val startedAt = now
        assertFalse(governor.onFrame(now))

        var steppedAt = 0L
        while (now - startedAt < 20_000_000_000L && steppedAt == 0L) {
            // Two display-paced frames, then one slow frame: >25% jank while
            // staying below the governor's pause threshold.
            repeat(2) {
                now += 16_666_667L
                assertFalse(governor.onFrame(now))
            }
            now += 200_000_000L
            if (governor.onFrame(now)) steppedAt = now
        }

        assertTrue("sustained jank should step the scene down", steppedAt > 0L)
        assertTrue("degradation waits for two 5-second windows", steppedAt - startedAt >= 10_000_000_000L)
    }
}
