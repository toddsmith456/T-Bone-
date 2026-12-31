package social.tbone.account.signer

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import social.tbone.nostr.UnsignedEvent

@RunWith(AndroidJUnit4::class)
class AmberSignerIntentTest {
    private val pubkey = "a".repeat(64)

    @Test fun signEventIntentCarriesRawNip55JsonPayload() = runBlocking {
        val bridge = AmberSignerBridge(SigningIndicator())
        val signer = AmberSigner(pubkey, bridge, "social.tbone.fork")
        // Characters that used to be percent-encoded by Uri.Builder.opaquePart,
        // which made Amber reject the intent as a malformed nostrsigner request.
        val content = "link #tag?a=1&b=%20 with \"quotes\" and \\backslash"
        val unsigned = UnsignedEvent(
            pubkey = pubkey,
            createdAt = 1_700_000_000L,
            kind = 7,
            tags = listOf(buildJsonArray { add("e"); add("abc") }),
            content = content,
        )

        val signing = async(start = CoroutineStart.UNDISPATCHED) { signer.signEvent(unsigned) }
        val intent = bridge.pendingRequest.value?.intent ?: error("no pending Amber request")
        val data = intent.dataString ?: error("missing nostrsigner URI")
        assertTrue(data.startsWith("nostrsigner:"))
        assertFalse("NIP-55 native payload must not be percent-encoded", data.contains("%7B") || data.contains("%22"))
        val payload = data.removePrefix("nostrsigner:")
        val parsed = Json.parseToJsonElement(payload).jsonObject
        assertEquals(content, parsed["content"]?.jsonPrimitive?.content)
        assertEquals(7L, parsed["kind"]?.jsonPrimitive?.long)
        assertEquals(pubkey, parsed["pubkey"]?.jsonPrimitive?.content)
        assertEquals("sign_event", intent.getStringExtra("type"))
        assertEquals(pubkey, intent.getStringExtra("current_user"))
        assertEquals("social.tbone.fork", intent.getStringExtra("package"))
        assertEquals(parsed["id"]?.jsonPrimitive?.content, intent.getStringExtra("id"))
        bridge.pendingRequest.value!!.complete(Result.failure(IllegalStateException("test complete")))
        assertTrue(signing.await().isFailure)
    }

    @Test fun allEncryptionIntentsCarryRawPayloads() = runBlocking {
        val payload = "secret #?%& \"quoted\""
        val recipient = "b".repeat(64)
        // Each method goes through AmberSigner.buildIntent, which must leave the
        // payload unencoded just like signEvent (DMs, private mutes, gift wraps).
        for (expectedType in listOf("nip44_encrypt", "nip44_decrypt", "nip04_encrypt", "nip04_decrypt")) {
            val bridge = AmberSignerBridge(SigningIndicator())
            val signer = AmberSigner(pubkey, bridge, "social.tbone.fork")
            val call = async(start = CoroutineStart.UNDISPATCHED) {
                when (expectedType) {
                    "nip44_encrypt" -> signer.nip44Encrypt(payload, recipient)
                    "nip44_decrypt" -> signer.nip44Decrypt(payload, recipient)
                    "nip04_encrypt" -> signer.nip04Encrypt(payload, recipient)
                    "nip04_decrypt" -> signer.nip04Decrypt(payload, recipient)
                    else -> error(expectedType)
                }
            }
            val intent = bridge.pendingRequest.value?.intent ?: error("no pending Amber request for $expectedType")
            assertEquals("nostrsigner:$payload", intent.dataString)
            assertEquals(expectedType, intent.getStringExtra("type"))
            assertEquals(pubkey, intent.getStringExtra("current_user"))
            assertEquals(recipient, intent.getStringExtra("pubKey"))
            bridge.pendingRequest.value!!.complete(Result.success("result"))
            assertEquals("result", call.await().getOrThrow())
        }
    }
}
