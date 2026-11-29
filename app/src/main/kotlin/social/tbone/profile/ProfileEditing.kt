package social.tbone.profile

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import social.tbone.nostr.ProfileContent
import java.net.URI

/** A staged edit: uploads and text changes are not published until Save. */
data class ProfileDraft(
    val name: String = "",
    val displayName: String = "",
    val about: String = "",
    val nip05: String = "",
    val secondNip05: String = "",
    val lud16: String = "",
    val lud06: String = "",
    val picture: String = "",
    val banner: String = "",
    val website: String = "",
) {
    companion object {
        fun from(profile: ProfileContent) = ProfileDraft(profile.name.orEmpty(), profile.displayName.orEmpty(), profile.about.orEmpty(),
            profile.nip05.orEmpty(), profile.nip05s.firstOrNull { !it.equals(profile.nip05, true) }.orEmpty(),
            profile.lud16.orEmpty(), profile.lud06.orEmpty(), profile.picture.orEmpty(), profile.banner.orEmpty(), profile.website.orEmpty())
    }
    fun validationError(): String? {
        for ((label, url) in listOf("picture" to picture, "banner" to banner, "website" to website)) {
            if (url.isNotBlank() && !isProfileWebUrl(url.trim())) return "$label must be an http or https URL"
        }
        for (id in listOf(nip05, secondNip05)) if (id.isNotBlank() && Nip05Address.parse(id) == null) return "NIP-05 must be name@domain (or a bare domain)"
        if (lud16.isNotBlank() && !Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(lud16.trim())) return "Lightning address must be name@domain"
        if (lud06.isNotBlank() && !lud06.trim().startsWith("lnurl1", true)) return "LNURL must start with lnurl1"
        if (nip05.isNotBlank() && secondNip05.isNotBlank() && Nip05Address.parse(nip05) == Nip05Address.parse(secondNip05)) return "Use two different NIP-05 addresses"
        return null
    }
}

fun isProfileWebUrl(url: String): Boolean = runCatching {
    val uri = URI(url)
    uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)

/** Patch changed fields only; preserve unknown metadata and concurrently changed untouched fields. */
fun mergeProfileMetadata(latest: JsonObject, original: ProfileDraft, edited: ProfileDraft): JsonObject {
    val fields = latest.toMutableMap()
    fun put(key: String, old: String, new: String) {
        if (old == new) return
        if (new.isBlank()) fields.remove(key) else fields[key] = JsonPrimitive(if (key == "about") new else new.trim())
    }
    put("name", original.name, edited.name)
    put("display_name", original.displayName, edited.displayName)
    put("about", original.about, edited.about)
    put("nip05", original.nip05, edited.nip05)
    put("lud16", original.lud16, edited.lud16)
    put("lud06", original.lud06, edited.lud06)
    put("picture", original.picture, edited.picture)
    put("banner", original.banner, edited.banner)
    put("website", original.website, edited.website)
    if (original.secondNip05 != edited.secondNip05 || original.nip05 != edited.nip05) {
        // Additive extension; leave the standard primary string intact for other clients.
        val existing = (latest["nip05s"] as? JsonArray).orEmpty().mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
        val extras = (listOf(edited.secondNip05.trim()) + existing.filterNot { it.equals(original.secondNip05, true) })
            .filter { it.isNotBlank() && !it.equals(edited.nip05.trim(), true) }.distinctBy { it.lowercase() }
        if (extras.isEmpty()) fields.remove("nip05s") else fields["nip05s"] = JsonArray(extras.map(::JsonPrimitive))
    }
    return JsonObject(fields)
}
