package social.tbone.spam

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.Event
import social.tbone.nostr.ProfileContent
import social.tbone.settings.FilterWord
import social.tbone.settings.WordMatchMode

class AdvancedFiltersTest {
    private fun note(text: String = "hello", time: Long = 100, parent: String? = null, author: String = "a") = Event(
        id = "id$time$author", pubkey = author, createdAt = time, kind = 1,
        tags = parent?.let { listOf(JsonArray(listOf("e", it, "", "reply").map(::JsonPrimitive))) }.orEmpty(),
        content = text, sig = "",
    )
    @Test fun `notification-only authors never activate or hide feed notes`() {
        val config = AdvancedFilterConfig(notificationMutedAuthors = setOf("a"))
        assertFalse(config.active)
        assertNull(AdvancedFilters.reason(note("ordinary visible note"), config, null, null, null))
        val raw = social.tbone.nostr.NostrJson.encodeToString(AdvancedFilterConfig.serializer(), config)
        assertEquals(config, social.tbone.nostr.NostrJson.decodeFromString(AdvancedFilterConfig.serializer(), raw))
    }

    @Test fun defaultsAreInactive() {
        assertFalse(AdvancedFilterConfig().active)
        assertNull(AdvancedFilters.reason(note("https://spam.test"), AdvancedFilterConfig(), null, null, null))
    }
    @Test fun linksAreAuthorSpecific() {
        val c = AdvancedFilterConfig(linkAuthors = setOf("a"))
        for (url in listOf("https://example.com", "HTTP://example.com", "www.example.com")) {
            assertNotNull(AdvancedFilters.reason(note(url), c, null, null, null))
            assertNull(AdvancedFilters.reason(note(url, author = "b"), c, null, null, null))
        }
        assertNull(AdvancedFilters.reason(note("no link"), c, null, null, null))
        assertNull(AdvancedFilters.reason(note("https://example.com"), c, null, null, "a"))
    }
    @Test fun profileFieldsAreIndependentAndSupportWholeOrAnywhere() {
        val rule = setOf(FilterWord("bot"))
        val profile = ProfileContent(displayName = "BOT shop", name = "robot", about = "human")
        assertNotNull(AdvancedFilters.reason(note(), AdvancedFilterConfig(displayWords = rule), profile, null, null))
        assertNull(AdvancedFilters.reason(note(), AdvancedFilterConfig(usernameWords = rule), profile, null, null))
        assertNotNull(AdvancedFilters.reason(note(), AdvancedFilterConfig(usernameWords = setOf(FilterWord("bot", WordMatchMode.ANYWHERE))), profile, null, null))
        assertNull(AdvancedFilters.reason(note(), AdvancedFilterConfig(bioWords = rule), profile, null, null))
        assertNotNull(AdvancedFilters.reason(note(), AdvancedFilterConfig(bioWords = rule), ProfileContent(about = "a bot!"), null, null))
        assertNull(AdvancedFilters.reason(note(), AdvancedFilterConfig(displayWords = rule), null, null, null))
    }
    @Test fun instantUsesImmediateParentAndInclusiveSecondsNotArrivalTime() {
        val parent = note(author = "b")
        val c = AdvancedFilterConfig(instantReplies = true)
        for (seconds in 0L..2L) assertNotNull(AdvancedFilters.reason(note(time = 100 + seconds, parent = parent.id), c, null, parent, null))
        for (seconds in listOf(-1L, 3L, 100L)) assertNull(AdvancedFilters.reason(note(time = 100 + seconds, parent = parent.id), c, null, parent, null))
        assertNull(AdvancedFilters.reason(note(time = 101, parent = parent.id), c, null, null, null))
        assertNull(AdvancedFilters.reason(note(time = 101, parent = "other"), c, null, parent, null))
        assertNull(AdvancedFilters.reason(note(time = 101, parent = parent.id, author = "b"), c, null, parent, null))
        assertNull(AdvancedFilters.reason(note(time = 101, parent = parent.id), c.copy(instantReplies = false), null, parent, null))
    }
}
