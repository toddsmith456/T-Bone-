package dev.meadowmark

import dev.meadowmark.morph.NoteSurfacePainter
import dev.meadowmark.morph.shouldInvalidateSurfaceForMotion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSurfaceMotionInvalidationTest {
    @Test fun staticCloudAndStoneSkipRedrawUntilPhaseChanges() {
        assertFalse(shouldInvalidateSurfaceForMotion(NoteSurfacePainter.PHASE_CLOUD, NoteSurfacePainter.PHASE_CLOUD))
        assertFalse(shouldInvalidateSurfaceForMotion(NoteSurfacePainter.PHASE_STONE, NoteSurfacePainter.PHASE_STONE))
        assertTrue(shouldInvalidateSurfaceForMotion(NoteSurfacePainter.PHASE_CLOUD, NoteSurfacePainter.PHASE_MORPH))
        assertTrue(shouldInvalidateSurfaceForMotion(NoteSurfacePainter.PHASE_MORPH, NoteSurfacePainter.PHASE_MORPH))
        assertTrue(shouldInvalidateSurfaceForMotion(NoteSurfacePainter.PHASE_MORPH, NoteSurfacePainter.PHASE_STONE))
    }
}
