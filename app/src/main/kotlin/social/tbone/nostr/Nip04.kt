package social.tbone.nostr

import org.bouncycastle.asn1.sec.SECNamedCurves
import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Legacy NIP-04 for interoperating with existing encrypted NIP-51 lists only. */
object Nip04 {
    private fun sharedKey(privateKey: ByteArray, publicKey: ByteArray): ByteArray {
        require(privateKey.size == 32 && publicKey.size == 32)
        val curve = SECNamedCurves.getByName("secp256k1")
        val scalar = BigInteger(1, privateKey)
        require(scalar > BigInteger.ZERO && scalar < curve.n)
        return curve.curve.decodePoint(byteArrayOf(2) + publicKey).multiply(scalar).normalize().affineXCoord.encoded
    }

    fun encrypt(plaintext: String, privateKey: ByteArray, publicKey: ByteArray): String {
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = sharedKey(privateKey, publicKey)
        try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            return Base64.getEncoder().encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))) + "?iv=" + Base64.getEncoder().encodeToString(iv)
        } finally { key.fill(0) }
    }

    fun decrypt(payload: String, privateKey: ByteArray, publicKey: ByteArray): String {
        val parts = payload.split("?iv=")
        require(parts.size == 2) { "Invalid NIP-04 payload" }
        val iv = Base64.getDecoder().decode(parts[1])
        require(iv.size == 16)
        val key = sharedKey(privateKey, publicKey)
        try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            return String(cipher.doFinal(Base64.getDecoder().decode(parts[0])), Charsets.UTF_8)
        } finally { key.fill(0) }
    }
}
