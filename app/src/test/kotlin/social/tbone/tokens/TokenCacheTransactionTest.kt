package social.tbone.tokens

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import social.tbone.db.*

class TokenCacheTransactionTest {
    private class Cache : TokenCacheDao {
        var state: TokenLedgerStateEntity? = null
        val rows = linkedMapOf<String, VerifiedTokenEntity>()
        override suspend fun getVerifiedForRecipient(slug: String, recipientPubkey: String) = rows.values.filter { it.slug == slug && it.recipientPubkey == recipientPubkey }
        override suspend fun getVerifiedByOfferIds(slug: String, offerIds: List<String>) = rows.values.filter { it.slug == slug && it.offerId in offerIds }
        override suspend fun upsertVerifiedTokens(items: List<VerifiedTokenEntity>) { items.forEach { rows[it.offerId] = it } }
        override suspend fun pruneRecipientTokensNotIn(slug: String, recipientPubkey: String, keepOfferIds: List<String>) { rows.entries.removeAll { it.value.slug == slug && it.value.recipientPubkey == recipientPubkey && it.key !in keepOfferIds } }
        override suspend fun clearRecipientTokens(slug: String, recipientPubkey: String) { rows.entries.removeAll { it.value.slug == slug && it.value.recipientPubkey == recipientPubkey } }
        override suspend fun getLedgerState(pubkey: String, slug: String) = state?.takeIf { it.pubkey == pubkey && it.slug == slug }
        override suspend fun getLeaderboardRows(slug: String, limit: Int) = listOfNotNull(state).take(limit)
        override suspend fun getLeaderboardForAuthors(slug: String, pubkeys: List<String>) = listOfNotNull(state).filter { it.pubkey in pubkeys }
        override fun observeLeaderboard(slug: String): Flow<List<TokenLedgerStateEntity>> = flowOf(listOfNotNull(state))
        override fun observePair(slug: String, me: String, other: String): Flow<List<VerifiedTokenEntity>> = flowOf(rows.values.toList())
        override suspend fun upsertLedgerState(state: TokenLedgerStateEntity) { this.state = state }
        override suspend fun clearAllVerifiedTokens() { rows.clear() }
        override suspend fun clearAllLedgerStates() { state = null }
    }
    private fun state(time: Long, id: String = "ledger") = TokenLedgerStateEntity("recipient", "steak", id, time, 1, time, time)
    private fun receipt(id: String) = VerifiedTokenEntity(id, "claim-$id", "steak", "recipient", "sender", 1, 2, null, 3)
    @Test fun olderSnapshotsCannotRollbackCountOrReceipts() = runTest {
        val cache = Cache()
        cache.storeSnapshot(state(20), listOf(receipt("new")))
        cache.storeSnapshot(state(10), emptyList())
        assertEquals(setOf("new"), cache.rows.keys)
        assertEquals(20L, cache.state!!.ledgerCreatedAt)
    }
    @Test fun equalTimestampUsesNostrLowestIdTieBreak() = runTest {
        val cache = Cache()
        cache.storeSnapshot(state(20, "aaa"), listOf(receipt("winner")))
        cache.storeSnapshot(state(20, "zzz"), listOf(receipt("loser")))
        assertEquals(setOf("winner"), cache.rows.keys)
    }
    @Test fun completeReplacementPrunesBeyondSqlBindLimit() = runTest {
        val cache = Cache()
        cache.storeSnapshot(state(10), (1..1200).map { receipt("old-$it") })
        cache.storeSnapshot(state(20), listOf(receipt("keep")))
        assertEquals(setOf("keep"), cache.rows.keys)
    }
    @Test fun appendedReceiptUpdatesCountAndKeepsNewestLedger() = runTest {
        val cache = Cache()
        cache.storeSnapshot(state(20), listOf(receipt("old")))
        cache.appendReceipt(receipt("new"), state(10))
        assertEquals(2, cache.state!!.verifiedCount)
        assertEquals(20L, cache.state!!.ledgerCreatedAt)
        assertEquals(setOf("old", "new"), cache.rows.keys)
    }
}
