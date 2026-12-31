package social.tbone.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import social.tbone.nostr.ProfileContent
import social.tbone.profile.ProfileSearch

@Entity(
    tableName = "profiles",
    indices = [
        Index(value = ["isFollowed", "lastAccessedAt"]),
        Index(value = ["createdAt"]),
    ],
)
data class ProfileEntity(
    @PrimaryKey val pubkey: String,
    val contentJson: String,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val lastAccessedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val fetchedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val isFollowed: Boolean = false,
    @ColumnInfo(defaultValue = "") val searchText: String = "",
)

fun ProfileEntity.toProfileContent(): ProfileContent? = ProfileContent.parse(contentJson)

/** Builds normalized searchable text used for offline Room profile & @mention search. */
fun buildProfileSearchText(content: ProfileContent): String {
    val fields = ProfileSearch.searchableFields(content)
    val parts = fields.flatMap { field ->
        listOf(ProfileSearch.normalize(field)) + ProfileSearch.aliases(field)
    }.filter { it.isNotBlank() }.distinct()
    // Keep enough room for multi-word names, NIP-05 aliases and emoji aliases;
    // ranking still reads the parsed content rather than this SQL blob.
    return parts.joinToString(" ").take(1_024)
}
