package social.tbone.lists

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import social.tbone.account.signer.NostrSigner
import social.tbone.nostr.Event
import social.tbone.nostr.UnsignedEvent

class MuteListCodecTest {
    private val owner = "a".repeat(64)
    private val publicMute = "b".repeat(64)
    private val privateMute = "c".repeat(64)
    private fun tag(vararg values: String) = JsonArray(values.map(::JsonPrimitive))
    private fun event(content: String = "") = Event(id = "d".repeat(64), pubkey = owner, createdAt = 1, kind = 10000,
        tags = listOf(tag("p", publicMute), tag("word", "public")), content = content, sig = "")
    private fun signer(legacy: Boolean, fail: Boolean = false) = object : NostrSigner {
        override val pubkey = owner
        override suspend fun signEvent(event: UnsignedEvent): Result<Event> = error("not signing")
        override suspend fun nip44Encrypt(plaintext: String, recipientPubkey: String): Result<String> = error("not encrypting")
        override suspend fun nip44Decrypt(ciphertext: String, senderPubkey: String): Result<String> {
            assertFalse(legacy); assertEquals(owner, senderPubkey); return answer(fail)
        }
        override suspend fun nip04Decrypt(ciphertext: String, senderPubkey: String): Result<String> {
            assertTrue(legacy); assertEquals(owner, senderPubkey); return answer(fail)
        }
        private fun answer(fail: Boolean): Result<String> = if (fail) Result.failure(IllegalStateException("cancelled")) else
            Result.success(JsonArray(listOf(tag("p", privateMute), tag("p", publicMute), tag("p", owner), tag("word", "secret"))).toString())
    }
    @Test fun `startup private mute loading never requests signer while explicit sync can`() {
        val encrypted = social.tbone.nostr.Event("id", "owner", 1L, 10000, emptyList(), "encrypted?iv=content", "sig")
        assertFalse(requestPrivateMuteSigner(encrypted, allowInteractive = false))
        assertTrue(requestPrivateMuteSigner(encrypted, allowInteractive = true))
        assertFalse(requestPrivateMuteSigner(encrypted.copy(content = ""), allowInteractive = true))
    }

    @Test fun publicListNeedsNoSigner() = runBlocking {
        assertEquals(listOf(publicMute), decodeMuteList(event(), null).getOrThrow().entries.map { it.pubkey })
    }
    @Test fun bothEncryptionFormatsUnionAndDeduplicateWithoutLosingOtherPrivateTags() = runBlocking {
        for (legacy in listOf(true, false)) {
            val result = decodeMuteList(event(if (legacy) "cipher?iv=iv" else "v2cipher"), signer(legacy)).getOrThrow()
            assertEquals(setOf(publicMute, privateMute), result.entries.map { it.pubkey }.toSet())
            assertEquals(4, result.privateTags.size)
            assertEquals(tag("word", "secret"), result.privateTags.last())
        }
    }
    @Test fun lockedOrMissingSignerIsNotAnEmptyList() = runBlocking {
        assertTrue(decodeMuteList(event("cipher?iv=iv"), null).isFailure)
        assertTrue(decodeMuteList(event("cipher?iv=iv"), signer(true, fail = true)).isFailure)
    }
}
