package social.tbone.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
abstract class ProfileOverrideDao {
    @Query("SELECT * FROM profile_overrides WHERE ownerPubkey = :ownerPubkey")
    abstract suspend fun forOwner(ownerPubkey: String): List<ProfileOverrideEntity>

    @Query("SELECT * FROM profile_overrides WHERE ownerPubkey = :ownerPubkey AND targetPubkey = :targetPubkey LIMIT 1")
    abstract suspend fun get(ownerPubkey: String, targetPubkey: String): ProfileOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(profile: ProfileOverrideEntity)

    @Query("DELETE FROM profile_overrides WHERE ownerPubkey = :ownerPubkey AND targetPubkey = :targetPubkey")
    abstract suspend fun delete(ownerPubkey: String, targetPubkey: String): Int

    @Query("DELETE FROM profile_overrides WHERE ownerPubkey = :ownerPubkey")
    abstract suspend fun deleteOwner(ownerPubkey: String): Int

    @Query("SELECT DISTINCT ownerPubkey FROM profile_overrides")
    abstract suspend fun owners(): List<String>

    @Query("DELETE FROM profile_overrides")
    abstract suspend fun clearAll(): Int
}
