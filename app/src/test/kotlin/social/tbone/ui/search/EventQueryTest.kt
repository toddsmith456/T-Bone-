package social.tbone.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import social.tbone.nostr.Nip19

/**
 * What the search box accepts as a note/nevent reference.
 *
 * The regression behind these tests: event lookup was narrowed to a single
 * search relay, so pasted nevents stopped resolving — and pasted LINKS
 * containing a nevent (njump.me/…) were never recognised at all.
 */
class EventQueryTest {
    private val eventId = "e1".repeat(32)
    private val author = "b2".repeat(32)

    @Test
    fun `bare note1 resolves to the hex id`() {
        val note = Nip19.hexToNote(eventId)
        val query = extractEventQuery(note)
        assertNotNull(query)
        assertEquals(eventId, query!!.hexId)
        assertEquals(emptyList<String>(), query.relayHints)
    }

    @Test
    fun `bare nevent1 resolves and keeps relay hints`() {
        val nevent = Nip19.hexToNevent(eventId, author, 1, relayHints = listOf("wss://relay.example.com"))
        val query = extractEventQuery(nevent)
        assertNotNull(query)
        assertEquals(eventId, query!!.hexId)
        assertEquals(listOf("wss://relay.example.com"), query.relayHints)
    }

    @Test
    fun `nostr URI prefix is accepted`() {
        val note = Nip19.hexToNote(eventId)
        assertEquals(eventId, extractEventQuery("nostr:$note")!!.hexId)
        assertEquals(eventId, extractEventQuery("NOSTR:$note")!!.hexId)
    }

    @Test
    fun `a nevent embedded in a pasted link resolves`() {
        val nevent = Nip19.hexToNevent(eventId, author, 1)
        val query = extractEventQuery("https://njump.me/$nevent")
        assertNotNull(query)
        assertEquals(eventId, query!!.hexId)
    }

    @Test
    fun `raw 64 char hex is treated as an event id`() {
        assertEquals(eventId, extractEventQuery(eventId)!!.hexId)
        assertEquals(eventId, extractEventQuery(eventId.uppercase())!!.hexId)
    }

    @Test
    fun `a hashtag query is never an event reference`() {
        assertNull(extractEventQuery("#note1abc"))
        assertNull(extractEventQuery("#nevent1xyz"))
    }

    @Test
    fun `plain text and empty queries are not event references`() {
        assertNull(extractEventQuery(""))
        assertNull(extractEventQuery("   "))
        assertNull(extractEventQuery("some plain words"))
        assertNull(extractEventQuery("https://example.com/page"))
    }

    @Test
    fun `an invalid nevent reports an invalid reference instead of falling through`() {
        val query = extractEventQuery("nevent1qqqnotarealbech32stringxyz")
        assertNotNull(query)
        assertNull(query!!.hexId)
    }
}
