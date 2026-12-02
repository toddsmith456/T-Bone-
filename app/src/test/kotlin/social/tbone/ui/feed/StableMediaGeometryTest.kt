package social.tbone.ui.feed

import org.junit.Assert.*
import org.junit.Test

class StableMediaGeometryTest {
    @Test fun firstValidDecodeLatchesAndRoundingCannotOscillate() {
        var ratio: Float? = null
        val candidates = listOf(null, Float.NaN, 0f, -1f, Float.POSITIVE_INFINITY, 1.777f, 1.778f, 0.5625f, null)
        for (candidate in candidates) {
            ratio = settleMediaAspectRatio(ratio, candidate)
            if (candidate == 1.777f || ratio != null) assertEquals(1.777f, ratio!!, 0f)
        }
    }
    @Test fun signedMetadataDoesNotChangeOnPlayerTrackOrQualitySwitch() {
        var ratio: Float? = 9f / 16f
        repeat(10000) { index ->
            ratio = settleMediaAspectRatio(ratio, if (index % 2 == 0) 16f / 9f else 0.561f)
            assertEquals(9f / 16f, ratio!!, 0f)
        }
    }
    @Test fun loadingAndErrorNullsNeverEraseTheKnownShape() {
        assertEquals(2f, settleMediaAspectRatio(2f, null)!!, 0f)
        assertEquals(2f, settleMediaAspectRatio(2f, Float.NaN)!!, 0f)
        assertNull(settleMediaAspectRatio(null, null))
    }
    @Test fun invalidMetadataCanRecoverOnce() {
        assertEquals(1f, settleMediaAspectRatio(Float.NaN, 1f)!!, 0f)
        assertNull(settleMediaAspectRatio(-1f, Float.NEGATIVE_INFINITY))
    }
}
