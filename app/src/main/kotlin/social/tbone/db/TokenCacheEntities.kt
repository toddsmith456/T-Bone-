package social.tbone.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/**
 * Cryptographically verified NIP-XX Daily Claimable Token receipt.
 *
 * Only persisted AFTER the underlying `kind: 8701` Offer and `kind: 8702` Claim
 * pass full Schnorr signature, NIP-13 PoW, 24-hour claim window, and sender
 * cooldown checks. Because verified `(offerId, claimId)` pairs are immutable,
 * caching them avoids re-fetching and re-verifying historical steaks on every
 * profile view or leaderboard refresh.
 */
@Entity(
    tableName = "verified_tokens",
    indices = [
        Index(value = ["slug", "recipientPubkey", "claimedAt"]),
        Index(value = ["slug", "senderPubkey", "offeredAt"]),
    ],
)
data class VerifiedTokenEntity(
    @PrimaryKey val offerId: String,
    val claimId: String,
    val slug: String,
    val recipientPubkey: String,
    val senderPubkey: String,
    val offeredAt: Long,
    val claimedAt: Long,
    val relayHint: String?,
    val verifiedAt: Long,
)

/**
 * Latest verified summary of a pubkey's `kind: 38701` Profile Token Ledger.
 *
 * Powers instant cold-start profile counts and Follows/Global leaderboards
 * without blindly trusting unverified counts from relays.
 */
@Entity(
    tableName = "token_ledgers",
    primaryKeys = ["pubkey", "slug"],
    indices = [
        Index(value = ["slug", "verifiedCount", "latestClaimedAt"]),
    ],
)
data class TokenLedgerStateEntity(
    val pubkey: String,
    val slug: String,
    val ledgerEventId: String,
    val ledgerCreatedAt: Long,
    val verifiedCount: Int,
    val latestClaimedAt: Long,
    val updatedAt: Long,
)

@Dao
interface TokenCacheDao {

    @Query(
        "SELECT * FROM verified_tokens " +
            "WHERE slug = :slug AND recipientPubkey = :recipientPubkey " +
            "ORDER BY claimedAt DESC, offerId ASC"
    )
    suspend fun getVerifiedForRecipient(slug: String, recipientPubkey: String): List<VerifiedTokenEntity>

    @Query(
        "SELECT * FROM verified_tokens " +
            "WHERE slug = :slug AND offerId IN (:offerIds)"
    )
    suspend fun getVerifiedByOfferIds(slug: String, offerIds: List<String>): List<VerifiedTokenEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVerifiedTokens(items: List<VerifiedTokenEntity>)

    @Query(
        "DELETE FROM verified_tokens " +
            "WHERE slug = :slug AND recipientPubkey = :recipientPubkey AND offerId NOT IN (:keepOfferIds)"
    )
    suspend fun pruneRecipientTokensNotIn(
        slug: String,
        recipientPubkey: String,
        keepOfferIds: List<String>,
    )

    @Query("DELETE FROM verified_tokens WHERE slug = :slug AND recipientPubkey = :recipientPubkey")
    suspend fun clearRecipientTokens(slug: String, recipientPubkey: String)

    @Query("SELECT * FROM token_ledgers WHERE pubkey = :pubkey AND slug = :slug LIMIT 1")
    suspend fun getLedgerState(pubkey: String, slug: String): TokenLedgerStateEntity?

    @Query(
        "SELECT * FROM token_ledgers " +
            "WHERE slug = :slug AND verifiedCount > 0 " +
            "ORDER BY verifiedCount DESC, latestClaimedAt DESC, pubkey ASC " +
            "LIMIT :limit"
    )
    suspend fun getLeaderboardRows(slug: String, limit: Int): List<TokenLedgerStateEntity>

    @Query("SELECT * FROM token_ledgers WHERE slug = :slug AND pubkey IN (:pubkeys) AND verifiedCount > 0 ORDER BY verifiedCount DESC, latestClaimedAt DESC, pubkey ASC")
    suspend fun getLeaderboardForAuthors(slug: String, pubkeys: List<String>): List<TokenLedgerStateEntity>

    @Query("SELECT * FROM token_ledgers WHERE slug = :slug AND verifiedCount > 0 ORDER BY verifiedCount DESC, latestClaimedAt DESC, pubkey ASC LIMIT 200")
    fun observeLeaderboard(slug: String): kotlinx.coroutines.flow.Flow<List<TokenLedgerStateEntity>>

    @Transaction
    suspend fun appendReceipt(receipt: VerifiedTokenEntity, ledger: TokenLedgerStateEntity?) {
        upsertVerifiedTokens(listOf(receipt))
        val current = getLedgerState(receipt.recipientPubkey, receipt.slug)
        val newest = listOfNotNull(current, ledger).sortedWith(
            compareByDescending<TokenLedgerStateEntity> { it.ledgerCreatedAt }.thenBy { it.ledgerEventId }
        ).firstOrNull() ?: return
        val all = getVerifiedForRecipient(receipt.slug, receipt.recipientPubkey)
        upsertLedgerState(newest.copy(verifiedCount = all.size, latestClaimedAt = all.maxOfOrNull { it.claimedAt } ?: 0L))
    }

    /** Receipts and their aggregate must commit together; never replace a newer ledger. */
    @Transaction
    suspend fun storeSnapshot(state: TokenLedgerStateEntity, receipts: List<VerifiedTokenEntity>) {
        val current = getLedgerState(state.pubkey, state.slug)
        if (current != null && (current.ledgerCreatedAt > state.ledgerCreatedAt ||
            (current.ledgerCreatedAt == state.ledgerCreatedAt && current.ledgerEventId < state.ledgerEventId))) return
        clearRecipientTokens(state.slug, state.pubkey)
        if (receipts.isNotEmpty()) upsertVerifiedTokens(receipts)
        upsertLedgerState(state)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLedgerState(state: TokenLedgerStateEntity)

    @Query("SELECT * FROM verified_tokens WHERE slug = :slug AND ((recipientPubkey = :me AND senderPubkey = :other) OR (recipientPubkey = :other AND senderPubkey = :me)) ORDER BY claimedAt DESC")
    fun observePair(slug: String, me: String, other: String): kotlinx.coroutines.flow.Flow<List<VerifiedTokenEntity>>

    @Query("DELETE FROM verified_tokens")
    suspend fun clearAllVerifiedTokens()

    @Query("DELETE FROM token_ledgers")
    suspend fun clearAllLedgerStates()
}
