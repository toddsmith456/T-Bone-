package social.tbone.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayTextTest {
    @Test fun preservesUrlsNostrIdentifiersAndHashtagsWhileTranslatingProse() {
        val input = "Hola https://example.com/a#b #viaje nostr:note1abc123 mundo"
        val result = translatePreservingTokens(input) { inputs ->
            assertEquals(listOf("Hola ", " mundo"), inputs)
            inputs.map { it.uppercase() }
        }
        assertEquals("HOLA https://example.com/a#b #viaje nostr:note1abc123 MUNDO", result)
    }

    @Test fun sharedAndSplitVocabularyPlansPreserveEveryToken() {
        val input = "#uno https://example.com nostr:npub1abc hola"
        val result = translatePreservingTokens(input) { inputs ->
            assertEquals(listOf(" hola"), inputs)
            listOf(" hello")
        }
        assertEquals("#uno https://example.com nostr:npub1abc hello", result)
    }

    @Test fun blankModelOutputNeverErasesOriginalProse() {
        val result = translatePreservingTokens("hola") { listOf("  ") }
        assertEquals("hola", result)
    }

    @Test fun tokenOnlyInputDoesNotInvokeTheModel() {
        var called = false
        val input = "#hola https://example.com nostr:note1abc"
        val result = translatePreservingTokens(input) {
            called = true
            emptyList()
        }
        assertEquals(input, result)
        assertTrue(!called)
    }

    @Test fun rejectsMismatchedResultCounts() {
        try {
            translatePreservingTokens("hola") { emptyList() }
            throw AssertionError("expected result count check")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("count"))
        }
    }
}
