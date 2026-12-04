package social.tbone.ui.feed

import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.Event

class OpenedFeedChronologyTest {
    private fun event(id: String, at: Long) = Event(id, "author", at, 1, emptyList(), "text", "sig")
    @Test fun oldSearchResultIsNotPinnedOnTop() {
        val result = mergeOpenedFeedEvent(listOf(event("new", 300), event("old", 100)), event("searched", 200))
        assertEquals(listOf("new", "searched", "old"), result.map { it.id })
        assertEquals(listOf("later", "new", "searched", "old"), mergeOpenedFeedEvent(result, event("later", 400)).map { it.id })
    }
    @Test fun openingExistingNoteDoesNotDuplicateOrReorderIt() {
        val notes = listOf(event("a", 200), event("b", 100))
        assertEquals(notes, mergeOpenedFeedEvent(notes, notes.last()))
    }
    @Test fun timestampTiesStayDeterministic() {
        assertEquals(listOf("a", "z"), mergeOpenedFeedEvent(listOf(event("z", 10)), event("a", 10)).map { it.id })
    }
}
