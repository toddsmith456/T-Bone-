package social.tbone.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AsciiArtLibraryTest {
    @Test
    fun catalogIncludesUnicodeAndAtLeastFiftyOriginalEntries() {
        assertTrue(AsciiArtLibrary.builtIns.size >= 50)
        assertTrue(AsciiArtLibrary.builtIns.any { it.category == AsciiArtLibrary.UNICODE })
        assertEquals(AsciiArtLibrary.builtIns.size, AsciiArtLibrary.builtIns.map { it.id }.toSet().size)
    }

    @Test
    fun insertsAtCursorAndKeepsArtVerbatim() {
        val art = " /\\_/\\\n( o.o )\n > ^ <"
        val (text, caret) = insertAsciiArtAtSelection("hello", 5, 5, art)
        assertEquals("hello\n\n$art", text)
        assertEquals("hello\n\n".length + art.length, caret)
    }

    @Test
    fun replacesSelectionAndAddsOptionalWrapper() {
        val wrapped = asciiArtForInsertion("(=^.^=)", wrapForAlignment = true)
        assertEquals("```text\n(=^.^=)\n```", wrapped)
        val (text, caret) = insertAsciiArtAtSelection("left right", 5, 10, wrapped)
        assertEquals("left \n\n$wrapped", text)
        assertEquals("left \n\n".length + wrapped.length, caret)
    }
}
