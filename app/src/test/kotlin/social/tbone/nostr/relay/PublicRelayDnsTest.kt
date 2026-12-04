package social.tbone.nostr.relay

import okhttp3.Dns
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class PublicRelayDnsTest {
    @Test fun `public hostname cannot rebind to private or mixed addresses`() {
        val publicIp = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val privateIps = listOf(
            byteArrayOf(127, 0, 0, 1), byteArrayOf(10, 1, 2, 3),
            byteArrayOf(192.toByte(), 168.toByte(), 1, 2), byteArrayOf(169.toByte(), 254.toByte(), 1, 1),
            byteArrayOf(100, 64, 0, 1), ByteArray(16).also { it[15] = 1 },
        )
        for (bytes in privateIps) {
            val dns = PublicRelayDns(object : Dns { override fun lookup(hostname: String) = listOf(publicIp, InetAddress.getByAddress(bytes)) })
            try { dns.lookup("public-looking.example"); fail("Private destination must fail") }
            catch (_: UnknownHostException) { }
        }
        assertEquals(listOf(publicIp), PublicRelayDns(object : Dns { override fun lookup(hostname: String) = listOf(publicIp) }).lookup("public.example"))
    }
}
