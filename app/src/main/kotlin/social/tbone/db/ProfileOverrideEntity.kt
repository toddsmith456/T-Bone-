package social.tbone.db

import androidx.room.Entity
import social.tbone.profile.ProfileOverride

/** A private display override; owner and target are both part of identity. */
@Entity(
    tableName = "profile_overrides",
    primaryKeys = ["ownerPubkey", "targetPubkey"],
)
data class ProfileOverrideEntity(
    val ownerPubkey: String,
    val targetPubkey: String,
    val nickname: String? = null,
    val picturePath: String? = null,
    val updatedAt: Long = 0L,
)

fun ProfileOverrideEntity.toProfileOverride(): ProfileOverride = ProfileOverride(
    ownerPubkey = ownerPubkey,
    targetPubkey = targetPubkey,
    nickname = nickname,
    picturePath = picturePath,
    updatedAt = updatedAt,
)
