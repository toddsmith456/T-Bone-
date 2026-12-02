package social.tbone.lists

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import social.tbone.account.signer.NostrSignerFactory
import social.tbone.nostr.Event
import social.tbone.nostr.NostrJson
import javax.inject.Inject
import javax.inject.Singleton

/** Decode public AND private NIP-51 tags; never silently treat a locked list as empty. */
@Singleton
class MuteListCodec @Inject constructor(private val signerFactory: NostrSignerFactory) {
    data class Decoded(val entries: List<ListEntry>, val privateTags: List<JsonArray>)

    suspend fun decode(event: Event, allowInteractive: Boolean = true): Result<Decoded> {
        if (event.content.isNotBlank() && !allowInteractive) {
            return Result.failure(IllegalStateException("Private mutes require explicit user unlock"))
        }
        return decodeMuteList(event, if (requestPrivateMuteSigner(event, allowInteractive)) signerFactory.forActiveAccount() else null)
    }

    suspend fun encodePrivate(event: Event, tags: List<JsonArray>): Result<String> {
        val signer = signerFactory.forActiveAccount() ?: return Result.failure(IllegalStateException("No signer"))
        if (signer.pubkey != event.pubkey) return Result.failure(IllegalStateException("Mute account changed"))
        val plaintext = JsonArray(tags).toString()
        return if (event.content.contains("?iv=")) signer.nip04Encrypt(plaintext, event.pubkey)
            else signer.nip44Encrypt(plaintext, event.pubkey)
    }
}

/** Testable decoder, with no Android or key-storage dependency. */
internal suspend fun decodeMuteList(event: Event, signer: social.tbone.account.signer.NostrSigner?): Result<MuteListCodec.Decoded> = try {
    val privateTags = if (event.content.isBlank()) emptyList() else {
        check(signer != null && signer.pubkey == event.pubkey) { "No matching signer for private mutes" }
        val plaintext = if (event.content.contains("?iv=")) signer.nip04Decrypt(event.content, event.pubkey)
            else signer.nip44Decrypt(event.content, event.pubkey)
        val array = NostrJson.parseToJsonElement(plaintext.getOrThrow()) as? JsonArray ?: error("Invalid private mute list")
        array.map { it as? JsonArray ?: error("Invalid private mute tag") }
    }
    Result.success(MuteListCodec.Decoded(
        OfflineListRepository.entriesFromEvent(event.copy(tags = event.tags + privateTags), event.pubkey), privateTags,
    ))
} catch (e: CancellationException) { throw e }
  catch (e: Exception) { Result.failure(e) }

/** Background subscriptions may never launch an interactive signer. */
internal fun requestPrivateMuteSigner(event: Event, allowInteractive: Boolean): Boolean =
    allowInteractive && event.content.isNotBlank()
