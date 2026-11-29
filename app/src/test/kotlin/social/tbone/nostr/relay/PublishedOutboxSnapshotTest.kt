package social.tbone.nostr.relay

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.*
import social.tbone.nostr.geohash.GeohashKeyDerivation

class PublishedOutboxSnapshotTest {
    private val key = ByteArray(32).also { it[31] = 1 }
    private val other = ByteArray(32).also { it[31] = 2 }
    private val now = 1_800_000_000L
    private fun pk(key: ByteArray) = GeohashKeyDerivation.pubkeyBytesFromPrivkey(key).toHex()
    private fun event(vararg tags: List<String>, time: Long = now, kind: Int = EventKind.RELAY_LIST, secret: ByteArray = key): Event {
        val unsigned = UnsignedEvent(pk(secret), time, kind, tags.map { JsonArray(it.map(::JsonPrimitive)) }, "")
        val id = unsigned.computeId()
        return Event(id, unsigned.pubkey, time, kind, unsigned.tags, "", GeohashKeyDerivation.schnorrSign(id.hexToBytes(), secret))
    }
    private fun snapshot(tor: Boolean = false) = PublishedOutboxSnapshot(setOf(pk(key)), tor)

    @Test fun `unmarked is both and direction markers remain separate`() {
        val data = snapshot()
        assertTrue(data.accept(event(listOf("r", "wss://both.example/"), listOf("r", "wss://read.example", "read"), listOf("r", "wss://write.example", "write")), now))
        assertEquals(setOf("wss://both.example", "wss://read.example"), data.lists[pk(key)]!!.inboxes)
        assertEquals(setOf("wss://both.example", "wss://write.example"), data.lists[pk(key)]!!.outboxes)
        assertFalse(data.plan(setOf(pk(key))).containsKey("wss://read.example"))
    }
    @Test fun `malformed unsafe metadata-only and unknown markers cannot become note destinations`() {
        val data = snapshot()
        data.accept(event(*listOf("ws://public.example", "wss://localhost", "wss://127.0.0.1", "wss://192.168.1.1", "wss://user:pass@public.example", "https://public.example", "wss://purplepag.es").map { listOf("r", it) }.toTypedArray(), listOf("r", "wss://bad.example", "unexpected")), now)
        assertTrue(data.plan(setOf(pk(key))).isEmpty())
    }
    @Test fun `signature author kind and future time are checked`() {
        val data = snapshot()
        val valid = event(listOf("r", "wss://valid.example"))
        assertFalse(data.accept(valid.copy(content = "tampered"), now))
        assertFalse(data.accept(event(listOf("r", "wss://valid.example"), secret = other), now))
        assertFalse(data.accept(event(listOf("r", "wss://valid.example"), kind = 1), now))
        assertFalse(data.accept(event(listOf("r", "wss://valid.example"), time = now + 601), now))
        assertTrue(data.lists.isEmpty())
    }
    @Test fun `latest published list replaces and removes stale destinations`() {
        val data = snapshot()
        data.accept(event(listOf("r", "wss://old.example"), time = now - 1), now)
        data.accept(event(listOf("r", "wss://new.example")), now)
        assertFalse(data.accept(event(listOf("r", "wss://old.example"), time = now - 1), now))
        assertEquals(setOf("wss://new.example"), data.plan(setOf(pk(key))).keys)
    }
    @Test fun `empty newer list clears old outboxes without synthesizing replacements`() {
        val data = snapshot()
        data.accept(event(listOf("r", "wss://old.example"), time = now - 1), now)
        assertTrue(data.accept(event(), now))
        assertTrue(data.plan(setOf(pk(key))).isEmpty())
    }
    @Test fun `equal timestamps use lowest ID irrespective of arrival order`() {
        val events = listOf(event(listOf("r", "wss://one.example")), event(listOf("r", "wss://two.example")))
        val a = snapshot(); val b = snapshot()
        events.forEach { a.accept(it, now) }; events.reversed().forEach { b.accept(it, now) }
        assertEquals(events.minOf { it.id }, a.lists[pk(key)]!!.event.id)
        assertEquals(a.plan(setOf(pk(key))), b.plan(setOf(pk(key))))
    }
    @Test fun `onions require Tor and each relay receives only its own authors`() {
        val raw = event(listOf("r", "ws://abc.onion"))
        val direct = snapshot(); val tor = snapshot(true)
        direct.accept(raw, now); tor.accept(raw, now)
        assertTrue(direct.plan(setOf(pk(key))).isEmpty())
        assertEquals(setOf(pk(key)), tor.plan(setOf(pk(key)))["ws://abc.onion"])
    }
    @Test fun `selection budget is independent and never invents unfollowed authors`() {
        val data = PublishedOutboxSnapshot(setOf(pk(key), pk(other)), false)
        data.accept(event(listOf("r", "wss://one.example")), now)
        data.accept(event(listOf("r", "wss://two.example"), secret = other), now)
        assertEquals(1, data.plan(setOf(pk(key), pk(other)), maxDiscovered = 1).size)
        assertEquals(mapOf("wss://one.example" to setOf(pk(key))), data.plan(setOf(pk(key))))
        assertTrue(data.plan(emptySet()).isEmpty())
    }
}
