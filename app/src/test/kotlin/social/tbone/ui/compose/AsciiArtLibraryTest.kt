package social.tbone.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsciiArtLibraryTest {
    @Test
    fun catalogKeepsUnicodeAndLocalArtWhileReplacingAsciiGallery() {
        assertEquals(15, AsciiArtLibrary.builtIns.count { it.imageResource != null })
        assertTrue(AsciiArtLibrary.builtIns.any { it.category == AsciiArtLibrary.UNICODE })
        assertTrue(AsciiArtLibrary.categories.contains(AsciiArtLibrary.MY_ART))
        assertTrue(AsciiArtLibrary.categories.contains(AsciiArtLibrary.FAVORITES))
        assertTrue(AsciiArtLibrary.categories.contains(AsciiArtLibrary.RECENT))
        assertFalse(AsciiArtLibrary.categories.contains("Money & Tech"))
        assertEquals(AsciiArtLibrary.builtIns.size, AsciiArtLibrary.builtIns.map { it.id }.toSet().size)
        assertFalse(AsciiArtLibrary.builtIns.any { it.id in setOf("cat-sit", "gallery-ledger-relay", "ascii-smile") })
    }

    @Test
    fun everyCuratedImageHasPackagedResourceAndLicenseCredit() {
        val curated = AsciiArtLibrary.builtIns.filter { it.imageResource != null }
        assertEquals(15, curated.size)
        assertTrue(curated.all { it.credit == "ASCII Magic · MIT License" })
        assertTrue(curated.all { it.art.isEmpty() }) // Image-only workflow; no raw art is pasted into a post.
        curated.forEach { assertNotNull(it.imageResource) }
    }

    @Test
    fun classicCollectionIsDistinctOriginalPrintableAsciiAndUsesImageFlow() {
        val classic = AsciiArtLibrary.builtIns.filter { it.category == AsciiArtLibrary.CLASSIC_ASCII }
        assertEquals(13, classic.size)
        assertTrue(AsciiArtLibrary.categories.contains(AsciiArtLibrary.CLASSIC_ASCII))
        assertTrue(classic.all { it.imageResource == null })
        assertTrue(classic.all { it.credit == "Original artwork · T-Bone" })
        assertTrue(classic.all { art ->
            art.art.isNotBlank() &&
                art.art.all { it.code in 0x20..0x7e || it == '\n' } &&
                art.art.lines().size <= 40 &&
                art.art.lines().all { it.length <= 80 }
        })
    }

}
