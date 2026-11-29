package social.tbone.nostr.relay

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.*
import social.tbone.nostr.geohash.GeohashKeyDerivation
import java.util.concurrent.CopyOnWriteArrayList

class FollowingOutboxReaderTest {
    private val key = ByteArray(32).also { it[31] = 3 }
    private val other = ByteArray(32).also { it[31] = 4 }
    private fun signed(kind: Int, tags: List<List<String>> = emptyList(), secret: ByteArray = key): Event {
        val pk = GeohashKeyDerivation.pubkeyBytesFromPrivkey(secret).toHex()
        val time = System.currentTimeMillis() / 1000L
        val unsigned = UnsignedEvent(pk, time, kind, tags.map { JsonArray(it.map(::JsonPrimitive)) }, "test")
        val id = unsigned.computeId()
        return Event(id, pk, time, kind, unsigned.tags, unsigned.content, GeohashKeyDerivation.schnorrSign(id.hexToBytes(), secret))
    }
    private fun eventMessage(id: String, event: Event) = "[\"EVENT\",\"$id\",${Json.encodeToString(event)}]"

    @Test fun `discovery waits for all seeds reads scoped authors and cleans up without writes`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val client = OkHttpClient()
        val seedA = MockWebServer(); val seedB = MockWebServer(); val outbox = MockWebServer()
        val traffic = CopyOnWriteArrayList<String>()
        val aEoseSent = CompletableDeferred<Unit>()
        val bRequest = CompletableDeferred<Pair<WebSocket, String>>()
        val noteRequest = CompletableDeferred<JsonArray>()
        val delivered = Channel<Event>(Channel.UNLIMITED)
        val relayList = signed(EventKind.RELAY_LIST, listOf(listOf("r", "wss://outbox.example", "write"), listOf("r", "wss://inbox.example", "read")))
        val note = signed(EventKind.TEXT_NOTE)
        fun listener(seed: Int) = object : WebSocketListener() {
            override fun onMessage(ws: WebSocket, text: String) {
                traffic.add(text)
                val data = Json.parseToJsonElement(text).jsonArray
                if (data[0].jsonPrimitive.content != "REQ") return
                val id = data[1].jsonPrimitive.content
                when (seed) {
                    1 -> { ws.send("[\"EOSE\",\"$id\"]"); aEoseSent.complete(Unit) }
                    2 -> bRequest.complete(ws to id)
                    else -> {
                        noteRequest.complete(data)
                        // A malicious relay must not smuggle an unrelated author or private kind.
                        ws.send(eventMessage(id, signed(EventKind.TEXT_NOTE, secret = other)))
                        ws.send(eventMessage(id, signed(1059)))
                        ws.send(eventMessage(id, note.copy(content = "tampered")))
                        ws.send(eventMessage(id, note))
                        ws.send("[\"EOSE\",\"$id\"]")
                    }
                }
            }
        }
        repeat(3) { seedA.enqueue(MockResponse().withWebSocketUpgrade(listener(1))) }
        seedB.enqueue(MockResponse().withWebSocketUpgrade(listener(2)))
        outbox.enqueue(MockResponse().withWebSocketUpgrade(listener(3)))
        listOf(seedA, seedB, outbox).forEach { it.start() }
        fun url(server: MockWebServer) = server.url("/").toString().replace("http://", "ws://")
        val readPool = RelayPool(scope, { host -> RelayConnection(url(when (host) {
            "wss://seed-a.example", "wss://seed-c.example", "wss://seed-d.example" -> seedA
            "wss://seed-b.example" -> seedB
            "wss://outbox.example" -> outbox
            else -> error("Unexpected destination $host")
        }), client) }, readOnly = true)
        val personal = RelayPool(scope, { error("Not started by test scheduler") })
        val reader = FollowingOutboxReader(readPool)
        var job: Job? = null
        try {
            job = scope.launch { reader.run(FollowingOutboxRequest("self", setOf(note.pubkey), listOf("wss://seed-a.example", "wss://seed-c.example", "wss://seed-d.example", "wss://seed-b.example"), false)) { delivered.trySend(it) } }
            withTimeout(5000) { aEoseSent.await() }
            val (ws, id) = withTimeout(5000) { bRequest.await() }
            assertEquals("Looking for existing published relay lists…", reader.status.value.phase)
            assertFalse(noteRequest.isCompleted)
            ws.send(eventMessage(id, relayList))
            ws.send("[\"EOSE\",\"$id\"]")
            val req = withTimeout(5000) { noteRequest.await() }
            assertEquals(listOf(note.pubkey), req[2].jsonObject["authors"]!!.jsonArray.map { it.jsonPrimitive.content })
            assertEquals(note.id, withTimeout(5000) { delivered.receive() }.id)
            assertTrue(delivered.tryReceive().isFailure)
            withTimeout(5000) { reader.status.first { it.selectedRelays == 1 } }
            assertEquals(setOf("wss://outbox.example"), readPool.relayUrls())
            assertTrue(personal.relayUrls().isEmpty())
            // Even accidental callers cannot turn the isolated pool into a publisher.
            readPool.publish(relayList)
            assertEquals(0, readPool.publishTo(relayList, readPool.relayUrls()))
            assertFalse(readPool.send("wss://outbox.example", ClientMessage.Auth(relayList)))
            assertFalse(readPool.send("wss://outbox.example", ClientMessage.Publish(relayList)))
            job.cancelAndJoin()
            assertTrue(readPool.relayUrls().isEmpty())
            assertFalse(reader.status.value.running)
            assertEquals(0, reader.status.value.connectedRelays)
            assertEquals(1, reader.status.value.selectedRelays)
            assertEquals(1, reader.status.value.verifiedNotes)
            assertEquals("self", reader.status.value.owner)
            assertTrue(reader.status.value.phase.startsWith("Paused"))
            assertTrue(traffic.all { Json.parseToJsonElement(it).jsonArray[0].jsonPrimitive.content in setOf("REQ", "CLOSE") })
        } finally {
            job?.cancelAndJoin()
            scope.coroutineContext[Job]?.cancelAndJoin()
            client.dispatcher.cancelAll(); client.connectionPool.evictAll(); client.dispatcher.executorService.shutdownNow()
            listOf(seedA, seedB, outbox).forEach { it.shutdown() }
        }
    }

    @Test fun `settings check reports missing lists and releases every socket`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val server = MockWebServer()
        val client = OkHttpClient()
        val traffic = CopyOnWriteArrayList<String>()
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(ws: WebSocket, text: String) {
                traffic.add(text)
                val arr = Json.parseToJsonElement(text).jsonArray
                if (arr[0].jsonPrimitive.content == "REQ") ws.send("[\"EOSE\",${arr[1]}]")
            }
        }))
        server.start()
        val pool = RelayPool(scope, { RelayConnection(server.url("/").toString().replace("http://", "ws://"), client) }, readOnly = true)
        val reader = FollowingOutboxReader(pool)
        try {
            withTimeout(5000) {
                reader.run(FollowingOutboxRequest("owner", setOf("follow"), listOf("wss://seed.example"), false, readNotes = false)) { fail("Preview must never deliver notes") }
            }
            assertTrue(pool.relayUrls().isEmpty())
            assertFalse(reader.status.value.running)
            assertEquals(1, reader.status.value.answeredSeeds)
            assertTrue(reader.status.value.phase.startsWith("No published lists"))
            assertEquals("owner", reader.status.value.owner)
            assertTrue(traffic.all { Json.parseToJsonElement(it).jsonArray[0].jsonPrimitive.content in setOf("REQ", "CLOSE") })
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
            client.dispatcher.cancelAll(); client.connectionPool.evictAll(); client.dispatcher.executorService.shutdownNow()
            server.shutdown()
        }
    }

    @Test fun `opt-in readiness visibility source and account ownership are all required`() {
        assertTrue(followingOutboxReadsAllowed(true, true, true, true, "alice", "alice"))
        assertFalse(followingOutboxReadsAllowed(false, true, true, true, "alice", "alice"))
        assertFalse(followingOutboxReadsAllowed(true, false, true, true, "alice", "alice"))
        assertFalse(followingOutboxReadsAllowed(true, true, false, true, "alice", "alice"))
        assertFalse(followingOutboxReadsAllowed(true, true, true, false, "alice", "alice"))
        assertFalse(followingOutboxReadsAllowed(true, true, true, true, "bob", "alice"))
        assertFalse(followingOutboxReadsAllowed(true, true, true, true, null, null))
    }

    @Test fun `empty relay preferences never create fallback connections`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            var attempted = false
            val pool = RelayPool(scope, { attempted = true; error("No connection expected") }, readOnly = true)
            val reader = FollowingOutboxReader(pool)
            reader.run(FollowingOutboxRequest("self", setOf("follow"), emptyList(), false)) { fail("No event expected") }
            reader.run(FollowingOutboxRequest("self", emptySet(), listOf("wss://seed.example"), false)) { fail("No event expected") }
            assertFalse(attempted)
            assertTrue(pool.relayUrls().isEmpty())
        } finally { scope.coroutineContext[Job]?.cancelAndJoin() }
    }
}
