package social.tbone.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalProfilePictureTest {
    @Test
    fun `prepared extension is preserved case insensitively`() {
        assertEquals("png", localPictureExtension("PNG", "image/png"))
        assertEquals("webp", localPictureExtension("webp", "image/webp"))
    }

    @Test
    fun `mime is a fallback when the prepared suffix is unknown`() {
        assertEquals("webp", localPictureExtension("bin", "image/webp"))
        assertEquals("gif", localPictureExtension("", "image/gif"))
    }

    @Test
    fun `unknown image type fails safe to jpeg`() {
        assertEquals("jpg", localPictureExtension("bin", "application/octet-stream"))
    }
}
