package social.tbone.nostr

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Parsed content of a kind-0 (metadata) event.
 * All fields are optional — relays and clients populate different subsets.
 */
@Immutable
@Serializable
data class ProfileContent(
    val name: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    val about: String? = null,
    val picture: String? = null,
    val banner: String? = null,
    val nip05: String? = null,
    val nip05s: List<String> = emptyList(),
    val lud16: String? = null,
    val lud06: String? = null,
    val website: String? = null,
) {
    /** Best available display name, falling back to null if none present. */
    val bestName: String? get() = displayName?.trim()?.takeIf { it.isNotBlank() }
        ?: name?.trim()?.takeIf { it.isNotBlank() }

    /** nip05 remains the standard primary string; nip05s is an additive client extension. */
    val nip05Addresses: List<String> get() = (listOfNotNull(nip05) + nip05s).filter { it.isNotBlank() }.distinctBy { it.lowercase(java.util.Locale.ROOT) }

    val lightningAddress: String?
        get() = lud16?.trim()?.takeIf { it.isNotEmpty() }
            ?: lud06?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        fun parse(content: String): ProfileContent? =
            runCatching {
                val raw = NostrJson.parseToJsonElement(content) as kotlinx.serialization.json.JsonObject
                val fields = raw.toMutableMap()
                val primary = fields["nip05"]
                if (primary is kotlinx.serialization.json.JsonArray) {
                    fields["nip05"] = primary.firstOrNull() ?: kotlinx.serialization.json.JsonNull
                    fields["nip05s"] = kotlinx.serialization.json.JsonArray((primary.drop(1) + (fields["nip05s"] as? kotlinx.serialization.json.JsonArray).orEmpty()).distinct())
                }
                NostrJson.decodeFromString<ProfileContent>(kotlinx.serialization.json.JsonObject(fields).toString())
            }.getOrNull()
    }
}
