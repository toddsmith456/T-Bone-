package social.tbone.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationReadCursorTest {
    @Test
    fun `read cursor includes future-dated rows already on screen`() {
        val loaded = listOf(
            FlatNotifItem("a", NotifType.REPLY, "1".repeat(64), timestamp = 1_500L),
            FlatNotifItem("b", NotifType.REACTION, "2".repeat(64), timestamp = 1_800L),
        )
        assertEquals(1_800L, notificationReadThroughTimestamp(1_000L, loaded))
    }

    @Test
    fun `read cursor uses device time when it is newer than loaded rows`() {
        val loaded = listOf(FlatNotifItem("a", NotifType.REPLY, "1".repeat(64), timestamp = 900L))
        assertEquals(1_000L, notificationReadThroughTimestamp(1_000L, loaded))
    }
}
