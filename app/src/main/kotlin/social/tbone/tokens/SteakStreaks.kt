package social.tbone.tokens

import social.tbone.nostr.DailyTokens

/** UTC acceptance days, not device timezone or unclaimed offers. Today has a completion grace. */
object SteakStreaks {
    fun days(me: String, other: String, receipts: List<DailyTokens.VerifiedTokenReceipt>, now: Long): Int {
        if (me == other) return 0
        val today = Math.floorDiv(now, 86400L)
        val eligible = receipts.distinctBy { it.offerId }.filter { it.claimedAt in 0..now }
        val sent = eligible.filter { it.senderPubkey == me && it.recipientPubkey == other }
            .map { Math.floorDiv(it.claimedAt, 86400L) }.toSet()
        val received = eligible.filter { it.senderPubkey == other && it.recipientPubkey == me }
            .map { Math.floorDiv(it.claimedAt, 86400L) }.toSet()
        val mutual = sent intersect received
        var day = if (today in mutual) today else today - 1
        var count = 0
        while (day in mutual) { count++; day-- }
        return count
    }
}
