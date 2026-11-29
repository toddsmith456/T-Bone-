package social.tbone.spam

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.Event

class ExtraSpamSignalsTest {
    private val text = "This is a repeated promotional message containing enough letters for the minimum threshold."
    private fun event(id: String, time: Long = 100, author: String = "alice", body: String = text) = Event(id, author, time, 1, emptyList(), body, "")
    @After fun reset() { RepeatedAuthorLedger.clear(); AdvancedFilterRuntime.configure(AdvancedFilterConfig()) }
    @Test fun newChecksStartOff() {
        val c = AdvancedFilterConfig()
        assertFalse(c.disguisedLinks); assertFalse(c.invisibleCharacters); assertFalse(c.repeatedAuthor)
    }
    @Test fun disguiseUsesActualUrlComponentsNotAtSignsInPaths() {
        assertTrue(DeceptiveLinks.matches("claim at https://trusted.example@evil.test/claim"))
        assertFalse(DeceptiveLinks.matches("https://good.test/path@other.test?a=b@c.test"))
        assertFalse(DeceptiveLinks.matches("https://good.test/?next=https://other.test"))
        assertFalse(DeceptiveLinks.matches("https://user:pass@good.test/"))
        assertFalse(DeceptiveLinks.matches("email alice@example.test"))
    }
    @Test fun invisibleChecksAreConservativeAndMultilingualSafe() {
        assertTrue(InvisibleText.matches("cl\u200Baim your ca\u200Bsh today"))
        assertTrue(InvisibleText.matches("normal words\u200B\u200B\u200B"))
        assertFalse(InvisibleText.matches("one ca\u200Bsh word"))
        assertFalse(InvisibleText.matches("hello 👨\u200D👩\u200D👧\u200D👦 family"))
        assertFalse(InvisibleText.matches("سلام می\u200Cروم hello world"))
        assertFalse(InvisibleText.matches("नमस्ते हिन्दी hello world"))
    }
    @Test fun repeatRequiresThreeDistinctEventsFromSameAuthor() {
        val a = event("a"); val b = event("b", 101); val c = event("c", 102)
        RepeatedAuthorLedger.observe(a); RepeatedAuthorLedger.observe(a)
        RepeatedAuthorLedger.observe(event("other", 100, "bob"))
        assertFalse(RepeatedAuthorLedger.isFlagged(a))
        RepeatedAuthorLedger.observe(b)
        assertFalse(RepeatedAuthorLedger.isFlagged(b))
        RepeatedAuthorLedger.observe(c)
        assertTrue(RepeatedAuthorLedger.isFlagged(c))
        assertFalse(RepeatedAuthorLedger.isFlagged(a))
        assertFalse(RepeatedAuthorLedger.isFlagged(b))
    }
    @Test fun repeatWindowAndMinimumAreEnforced() {
        assertNull(RepeatedAuthorLedger.key("thanks"))
        RepeatedAuthorLedger.observe(event("a", 100))
        RepeatedAuthorLedger.observe(event("b", 1000))
        assertTrue(RepeatedAuthorLedger.isFlagged(event("c", 1900)))
        assertFalse(RepeatedAuthorLedger.isFlagged(event("d", 1901)))
    }
    @Test fun orderOfRelayArrivalDoesNotChangeWhichCopyIsThird() {
        RepeatedAuthorLedger.observe(event("c", 102))
        RepeatedAuthorLedger.observe(event("b", 101))
        RepeatedAuthorLedger.observe(event("a", 100))
        assertFalse(RepeatedAuthorLedger.isFlagged(event("b", 101)))
        assertTrue(RepeatedAuthorLedger.isFlagged(event("c", 102)))
    }
    @Test fun togglesGateChecksAndOwnNotesRemainExempt() {
        val note = event("a", body = "https://trusted.test@evil.test/ claim it")
        assertNull(AdvancedFilters.reason(note, AdvancedFilterConfig(), null, null, null))
        assertNotNull(AdvancedFilters.reason(note, AdvancedFilterConfig(disguisedLinks = true), null, null, null))
        assertNull(AdvancedFilters.reason(note, AdvancedFilterConfig(disguisedLinks = true), null, null, "alice"))
    }
}
