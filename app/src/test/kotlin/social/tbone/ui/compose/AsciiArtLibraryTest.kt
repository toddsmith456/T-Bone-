package social.tbone.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AsciiArtLibraryTest {
    @Test
    fun catalogRetainsUnicodeAndLocallyAuthoredCollections() {
        assertTrue(AsciiArtLibrary.builtIns.size >= 50)
        assertTrue(AsciiArtLibrary.builtIns.any { it.category == AsciiArtLibrary.UNICODE })
        assertTrue(AsciiArtLibrary.categories.contains(AsciiArtLibrary.MY_ART))
        assertTrue(AsciiArtLibrary.categories.contains(AsciiArtLibrary.MONEY_TECH))
        assertEquals(AsciiArtLibrary.builtIns.size, AsciiArtLibrary.builtIns.map { it.id }.toSet().size)
    }

    @Test
    fun curatedArchiveItemsCarryVisibleAttributionMetadata() {
        val credited = AsciiArtLibrary.builtIns.filter { it.credit != null }
        assertEquals(5, credited.size)
        assertTrue(credited.all { it.credit!!.contains("CC BY 4.0") })
        assertTrue(credited.all { it.art.isNotBlank() })
    }
}
