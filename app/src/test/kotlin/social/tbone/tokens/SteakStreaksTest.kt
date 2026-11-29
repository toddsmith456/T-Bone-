package social.tbone.tokens

import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.DailyTokens

class SteakStreaksTest {
    private fun receipt(day: Long, reverse: Boolean = false, id: String = "$day-$reverse") = DailyTokens.VerifiedTokenReceipt(
        slug = "steak", recipientPubkey = if (reverse) "me" else "you", senderPubkey = if (reverse) "you" else "me",
        offerId = id, claimId = "claim-$id", offeredAt = day * 86400 - 60, claimedAt = day * 86400, relayHint = null)
    private fun mutual(vararg days: Long) = days.flatMap { listOf(receipt(it), receipt(it, true)) }
    @Test fun bothDirectionsRequiredOnEachUtcDay() {
        assertEquals(3, SteakStreaks.days("me", "you", mutual(7, 8, 9), 9 * 86400))
        assertEquals(0, SteakStreaks.days("me", "you", listOf(receipt(7), receipt(8), receipt(9)), 9 * 86400))
    }
    @Test fun todayHasGraceButMissingYesterdayBreaks() {
        assertEquals(3, SteakStreaks.days("me", "you", mutual(7, 8, 9), 10 * 86400))
        assertEquals(0, SteakStreaks.days("me", "you", mutual(7, 8, 9), 11 * 86400))
        assertEquals(1, SteakStreaks.days("me", "you", mutual(7, 9), 9 * 86400))
    }
    @Test fun futureSelfAndDuplicatesDoNotInflate() {
        val rows = mutual(7, 8, 9, 10)
        assertEquals(2, SteakStreaks.days("me", "you", rows + rows, 8 * 86400))
        assertEquals(0, SteakStreaks.days("me", "me", rows, 8 * 86400))
    }
    @Test fun boundaryIsUtcRegardlessOfDeviceZone() {
        assertEquals(2, SteakStreaks.days("me", "you", mutual(7, 8), 9 * 86400 - 1))
        assertEquals(2, SteakStreaks.days("me", "you", mutual(7, 8), 9 * 86400))
        assertEquals(0, SteakStreaks.days("me", "you", mutual(7, 8), 10 * 86400))
    }
}
