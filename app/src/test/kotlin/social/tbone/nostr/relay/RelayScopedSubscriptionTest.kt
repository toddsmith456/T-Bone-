package social.tbone.nostr.relay

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertTrue
import org.junit.Test
import social.tbone.nostr.Filter

class RelayScopedSubscriptionTest {
    @Test
    fun `scoped subscription sends REQ and CLOSE only to its relay`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val client = OkHttpClient()
        val messages = List(2) { CopyOnWriteArrayList<String>() }
        val servers = List(2) { index ->
            MockWebServer().apply {
                enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        messages[index] += text
                    }
                }))
                start()
            }
        }
        try {
            val urls = servers.map { it.url("/").toString().replaceFirst("http://", "ws://") }
            val pool = RelayPool(scope, { url -> RelayConnection(url, client) })
            urls.forEach(pool::acquireRelay)
            pool.subscribeTo(
                filters = listOf(Filter(kinds = listOf(0))),
                id = "scoped-test",
                label = "scoped-test",
                relays = setOf(urls[0]),
            )
            withTimeout(5_000) {
                while (messages[0].none { it.contains("\"REQ\"") }) delay(20)
            }
            pool.unsubscribe("scoped-test")
            withTimeout(5_000) {
                while (messages[0].none { it.contains("\"CLOSE\"") }) delay(20)
            }
            // Allow an erroneous broadcast to the other socket to arrive.
            delay(200)
            assertTrue(messages[0].any { it.contains("\"REQ\"") })
            assertTrue(messages[0].any { it.contains("\"CLOSE\"") })
            assertTrue(messages[1].none { it.contains("\"REQ\"") })
            assertTrue(messages[1].none { it.contains("\"CLOSE\"") })
            urls.forEach(pool::releaseRelay)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdownNow()
            servers.forEach { runCatching { it.shutdown() } }
        }
    }
}
