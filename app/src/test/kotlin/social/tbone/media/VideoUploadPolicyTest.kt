package social.tbone.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoUploadPolicyTest {
    @Test
    fun profileDefaultsAndPreferenceMigrationAreSmallest() {
        assertEquals(VideoUploadProfile.SMALLEST, VideoUploadProfile.fromPref(null))
        assertEquals(VideoUploadProfile.SMALLEST, VideoUploadProfile.fromPref("legacy-value"))
        assertEquals(VideoUploadProfile.SMALLEST, VideoUploadProfile.fromPref("smallest"))
        assertEquals(VideoUploadProfile.BALANCED, VideoUploadProfile.fromPref("balanced"))
        assertEquals(VideoUploadProfile.HIGHER_QUALITY, VideoUploadProfile.fromPref("higher_quality"))
    }

    @Test
    fun profilesAre360p480p720pAndNeverUpscale() {
        assertEquals(360, VideoUploadProfile.SMALLEST.maxDisplayHeight)
        assertEquals(480, VideoUploadProfile.BALANCED.maxDisplayHeight)
        assertEquals(720, VideoUploadProfile.HIGHER_QUALITY.maxDisplayHeight)
        assertEquals(240, VideoUploadPolicy.outputHeight(240, VideoUploadProfile.SMALLEST))
        assertEquals(360, VideoUploadPolicy.outputHeight(1080, VideoUploadProfile.SMALLEST))
        assertEquals(720, VideoUploadPolicy.outputHeight(0, VideoUploadProfile.HIGHER_QUALITY))
    }

    @Test
    fun onlyValidSmallerTranscodesArePreferred() {
        assertTrue(VideoUploadPolicy.preferTranscoded(80, 100))
        assertFalse(VideoUploadPolicy.preferTranscoded(100, 100))
        assertFalse(VideoUploadPolicy.preferTranscoded(110, 100))
        assertFalse(VideoUploadPolicy.preferTranscoded(0, 100))
        assertFalse(VideoUploadPolicy.preferTranscoded(80, -1))
        assertFalse(VideoUploadPolicy.preferTranscoded(VideoUploadPolicy.MAX_BYTES + 1, 100_000_000))
    }

    @Test
    fun fiveHundredMegabyteSafetyCeilingIsNotTheCompressionTarget() {
        assertTrue(VideoUploadPolicy.isWithinCeiling(VideoUploadPolicy.MAX_BYTES))
        assertFalse(VideoUploadPolicy.isWithinCeiling(VideoUploadPolicy.MAX_BYTES + 1))
        assertFalse(VideoUploadPolicy.isWithinCeiling(0))
    }
}
