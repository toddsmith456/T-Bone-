package social.tbone.notifications

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.settings.FilterWord
import social.tbone.settings.NsfwMode

/**
 * The single visibility rule shared by the notifications list and the bell
 * dot. The regression behind these tests: a reply hidden by a muted word
 * still lit the unread dot, because the dot compared raw timestamps while
 * the list applied the content filters.
 */
class NotificationVisibilityTest {
    private val me = "11".repeat(32)
    private val other = "22".repeat(32)

    private fun tag(vararg values: String): JsonArray = buildJsonArray {
        values.forEach { add(JsonPrimitive(it)) }
    }

    private fun note(content: String, pubkey: String = other) = Event(
        id = "a".repeat(64),
        pubkey = pubkey,
        createdAt = 123L,
        kind = EventKind.TEXT_NOTE,
        tags = listOf(tag("p", me)),
        content = content,
        sig = "c".repeat(128),
    )

    private fun reply(content: String, pubkey: String = other) = FlatNotifItem(
        id = "reply-${content.hashCode()}",
        type = NotifType.REPLY,
        actorPubkey = pubkey,
        timestamp = 1_000L,
        note = note(content, pubkey),
    )

    private fun config(
        enabled: Set<NotifFilter> = NotifFilter.entries.toSet(),
        blocked: Set<String> = emptySet(),
        hideWords: Set<FilterWord> = emptySet(),
        followed: Set<String> = emptySet(),
    ) = NotificationVisibilityConfig(
        enabledTypes = enabled,
        blockedPubkeys = blocked,
        nsfwMode = NsfwMode.OFF,
        hideWords = hideWords,
        followedPubkeys = followed,
    )

    @Test fun `notification-only mute hides every type including followed actors without note bodies`() {
        val muted = config(followed = setOf(other)).copy(notificationMutedAuthors = setOf(other))
        for (type in NotifType.entries) {
            val row = FlatNotifItem(id = "muted-$type", type = type, actorPubkey = other, timestamp = 1000L)
            assertFalse("$type must be muted", isNotificationVisible(row, muted, emptyMap()))
            assertTrue("$type must restore on remove", isNotificationVisible(row, muted.copy(notificationMutedAuthors = emptySet()), emptyMap()))
        }
        assertTrue(isNotificationVisible(reply("visible", me), muted, emptyMap()))
    }

    @Test fun `notification-only mute matches the actor not the referenced author`() {
        val row = reply("hello", me).copy(note = note("referenced note", other))
        assertTrue(isNotificationVisible(row, config().copy(notificationMutedAuthors = setOf(other)), emptyMap()))
    }

    @Test
    fun `an ordinary reply is visible`() {
        assertTrue(isNotificationVisible(reply("hello there"), config(), emptyMap()))
    }

    @Test
    fun `a reply matching a muted word is hidden`() {
        val item = reply("this is SPAM for you")
        val withWord = config(hideWords = setOf(FilterWord("spam")))
        assertFalse(isNotificationVisible(item, withWord, emptyMap()))
        // …and the same row stays visible once the word is gone.
        assertTrue(isNotificationVisible(item, config(), emptyMap()))
    }

    @Test
    fun `a followed author is never hidden by reference`() {
        // Followed authors' notes stay visible per the ContentFilter rules;
        // this pins the config plumbing for the shared gate.
        val item = reply("followed author says hello", pubkey = other)
        val followed = config(followed = setOf(other))
        assertTrue(isNotificationVisible(item, followed, emptyMap()))
    }

    @Test
    fun `a blocked actor's notification is hidden even without a note body`() {
        val item = FlatNotifItem(
            id = "reaction-1",
            type = NotifType.REACTION,
            actorPubkey = other,
            timestamp = 1_000L,
            emoji = "🔥",
        )
        assertFalse(isNotificationVisible(item, config(blocked = setOf(other)), emptyMap()))
        assertTrue(isNotificationVisible(item, config(), emptyMap()))
    }

    @Test
    fun `a disabled notification type is hidden`() {
        val item = reply("a reply")
        val repliesOff = config(enabled = NotifFilter.entries.toSet() - NotifFilter.REPLIES)
        assertFalse(isNotificationVisible(item, repliesOff, emptyMap()))
        assertTrue(isNotificationVisible(item, config(), emptyMap()))
    }

    @Test
    fun `classic plus likes render as the heart glyph`() {
        assertEquals("♥", reactionDisplayGlyph("+"))
        assertEquals("♥", reactionDisplayGlyph(null))
        assertEquals("♥", reactionDisplayGlyph(""))
        // Everything else — including the explicit heart characters some
        // clients publish — passes through untouched.
        assertEquals("🔥", reactionDisplayGlyph("🔥"))
        assertEquals("❤️", reactionDisplayGlyph("❤️"))
        assertEquals("♥", reactionDisplayGlyph("♥"))
    }
}
