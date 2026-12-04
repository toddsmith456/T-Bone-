package social.tbone.profile

import java.net.IDN
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import social.tbone.di.ImageClientProvider
import social.tbone.nostr.NostrJson
import social.tbone.nostr.ProfileContent

data class Nip05Address(val name: String, val domain: String) {
    val address: String get() = "$name@$domain"
    companion object {
        fun parse(value: String): Nip05Address? = runCatching {
            val raw = value.trim().lowercase(Locale.ROOT)
            val parts = if ('@' in raw) raw.split('@') else listOf("_", raw)
            require(parts.size == 2 && parts[0].matches(Regex("[a-z0-9_.-]+")))
            val host = IDN.toASCII(parts[1]).lowercase(Locale.ROOT)
            require(host.contains('.') && host.length <= 253 && host.split('.').all { it.matches(Regex("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?")) })
            Nip05Address(parts[0], host)
        }.getOrNull()
    }
}

data class ProfileIdentity(val address: String, val verified: Boolean)

/** Same-domain discovery only. Never query an unrelated registry or enumerate arbitrary domains. */
@Singleton
class Nip05Identities @Inject constructor() {
    private val _verified = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val verified = _verified.asStateFlow()
    private val attempts = ConcurrentHashMap<String, Long>()

    suspend fun refresh(pubkey: String, profile: ProfileContent) = withContext(Dispatchers.IO) {
        val candidates = profile.nip05Addresses.mapNotNull(Nip05Address::parse).take(8)
        if (candidates.isEmpty()) return@withContext
        val key = pubkey + candidates.joinToString { it.address }
        val now = System.currentTimeMillis()
        val prior = attempts.putIfAbsent(key, now)
        if (prior != null && now - prior < 120_000) return@withContext
        attempts[key] = now
        if (attempts.size > 1000) attempts.keys.firstOrNull()?.let { attempts.remove(it) }
        val found = LinkedHashSet<String>()
        for (candidate in candidates) {
            try {
                val json = read("https://${candidate.domain}/.well-known/nostr.json?name=${candidate.name}")
                found += aliasesFor(pubkey, candidate.domain, json)
                // Posterchan publishes ONE kind-0 nip05 plus aliases granted by its instance registry.
                // Query only a domain already declared by this profile, and verify every extra name.
                val registry = read("https://${candidate.domain}/client/admin-nip05?pubkey=$pubkey")
                val aliases = (registry?.get("addresses") as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.content?.let(Nip05Address::parse) }
                    .filter { it.domain == candidate.domain }.take(8)
                for (alias in aliases) {
                    val proof = read("https://${alias.domain}/.well-known/nostr.json?name=${alias.name}")
                    found += aliasesFor(pubkey, alias.domain, proof)
                }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { /* leave declared identities visible, but unverified */ }
        }
        _verified.update { it + (pubkey to found.toList()) }
    }

    private fun read(url: String): JsonObject? = runCatching {
        val client = ImageClientProvider.client.newBuilder().followRedirects(false).followSslRedirects(false)
            .callTimeout(java.time.Duration.ofSeconds(8)).build()
        client.newCall(Request.Builder().url(url.toHttpUrl()).get().build()).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val source = response.body?.source() ?: return@use null
            val buffer = okio.Buffer()
            var total = 0L
            while (total <= 131072) {
                val n = source.read(buffer, minOf(8192L, 131073L - total))
                if (n < 0) break
                total += n
            }
            if (total > 131072) return@use null
            NostrJson.parseToJsonElement(buffer.readUtf8()) as? JsonObject
        }
    }.getOrNull()

    companion object {
        fun aliasesFor(pubkey: String, domain: String, response: JsonObject?): List<String> =
            (response?.get("names") as? JsonObject)?.entries.orEmpty().mapNotNull { (name, value) ->
                if ((value as? JsonPrimitive)?.content?.equals(pubkey, true) == true)
                    Nip05Address.parse("$name@$domain")?.address else null
            }.distinct()
        fun display(profile: ProfileContent?, verified: List<String>): List<ProfileIdentity> {
            val declared = profile?.nip05Addresses.orEmpty()
            return (declared + verified).mapNotNull { Nip05Address.parse(it)?.address }.distinct()
                .map { address -> ProfileIdentity(address, address in verified) }
        }
    }
}
