package social.tbone.account.signer

import android.content.Intent
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class AmberSignerBridgeTest {
    @Test fun concurrentRequestsCannotReplaceEachOther() = runBlocking {
        val indicator = SigningIndicator()
        val bridge = AmberSignerBridge(indicator)
        val first = async(start = CoroutineStart.UNDISPATCHED) { bridge.request(Intent()) }
        val pendingFirst = bridge.pendingRequest.value!!
        val second = async(start = CoroutineStart.UNDISPATCHED) { bridge.request(Intent()) }
        assertSame(pendingFirst, bridge.pendingRequest.value)
        assertTrue(indicator.signingInProgress.value)
        pendingFirst.complete(Result.success("first"))
        assertEquals("first", first.await().getOrThrow())
        yield()
        val pendingSecond = bridge.pendingRequest.value!!
        assertNotSame(pendingFirst, pendingSecond)
        pendingSecond.complete(Result.success("second"))
        assertEquals("second", second.await().getOrThrow())
        assertNull(bridge.pendingRequest.value)
        assertFalse(indicator.signingInProgress.value)
    }

    @Test fun cancellingQueuedRequestDoesNotClearActiveRequest() = runBlocking {
        val indicator = SigningIndicator()
        val bridge = AmberSignerBridge(indicator)
        val first = async(start = CoroutineStart.UNDISPATCHED) { bridge.request(Intent()) }
        val active = bridge.pendingRequest.value!!
        val queued = async(start = CoroutineStart.UNDISPATCHED) { bridge.request(Intent()) }
        queued.cancelAndJoin()
        assertSame(active, bridge.pendingRequest.value)
        assertTrue(indicator.signingInProgress.value)
        active.complete(Result.success("done"))
        assertEquals("done", first.await().getOrThrow())
        assertNull(bridge.pendingRequest.value)
        assertFalse(indicator.signingInProgress.value)
    }
}
