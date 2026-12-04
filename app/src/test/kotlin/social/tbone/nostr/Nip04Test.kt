package social.tbone.nostr

import org.junit.Assert.*
import org.junit.Test
import org.bouncycastle.asn1.sec.SECNamedCurves
import java.math.BigInteger

class Nip04Test {
    @Test fun encryptedMuteTagsRoundTripBothDirections() {
        val a = ByteArray(32).also { it[31] = 1 }
        val b = ByteArray(32).also { it[31] = 2 }
        val curve = SECNamedCurves.getByName("secp256k1")
        val ap = curve.g.multiply(BigInteger(1, a)).normalize().affineXCoord.encoded
        val bp = curve.g.multiply(BigInteger(1, b)).normalize().affineXCoord.encoded
        val text = "[[\"p\",\"${"a".repeat(64)}\"],[\"word\",\"spam\"]]"
        val encrypted = Nip04.encrypt(text, a, bp)
        assertTrue(encrypted.contains("?iv="))
        assertEquals(text, Nip04.decrypt(encrypted, b, ap))
        assertEquals(text, Nip04.decrypt(Nip04.encrypt(text, a, ap), a, ap))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsMalformedPayload() {
        Nip04.decrypt("invalid", ByteArray(32), ByteArray(32))
    }
}
