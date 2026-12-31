package social.tbone.nostr.relay

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RelayWorkGovernorTest {

    @Test
    fun `disabled test preserves existing behavior`() = runTest {
        val governor = RelayWorkGovernor(clock = { 0L }, resumeDebounceMs = 1_000L)
        governor.setForeground(false)

        assertFalse(governor.backgrounded)
        assertTrue(governor.allowTemporaryRelay())
        assertTrue(governor.allowReconnect())
        assertTrue(governor.allowPeriodicWork())
        assertTrue(governor.allowSpeculativeWork())
        assertEquals(RelayWorkMetrics(), governor.metrics.value)
    }

    @Test
    fun `enabled background state gates temporary and automatic work`() = runTest {
        val governor = RelayWorkGovernor(clock = { 0L }, resumeDebounceMs = 1_000L)
        governor.setTestEnabled(true)
        governor.setForeground(false)

        assertTrue(governor.backgrounded)
        assertFalse(governor.allowTemporaryRelay())
        assertFalse(governor.allowReconnect())
        assertFalse(governor.allowPeriodicWork())
        assertFalse(governor.allowSpeculativeWork())
        assertEquals(1L, governor.metrics.value.temporaryAcquisitionsDeferred)
        assertEquals(1L, governor.metrics.value.reconnectsSuppressed)
        assertEquals(1L, governor.metrics.value.periodicWorkDeferred)
        assertEquals(1L, governor.metrics.value.speculativeWorkDeferred)
    }

    @Test
    fun `disabling during resume debounce releases waiter`() = runTest {
        val governor = RelayWorkGovernor(
            clock = { testScheduler.currentTime },
            resumeDebounceMs = 1_000L,
        )
        governor.setTestEnabled(true)
        governor.setForeground(false)
        governor.setForeground(true)
        val waiter = launch { governor.awaitForeground() }
        runCurrent()
        assertTrue(waiter.isActive)
        assertTrue(governor.isResumeDebounceActive())

        governor.setTestEnabled(false)
        runCurrent()

        assertTrue(waiter.isCompleted)
        assertFalse(governor.isResumeDebounceActive())
        assertTrue(governor.allowPeriodicWork())
    }

    @Test
    fun `resume waits for debounce and disabling rolls back waiters`() = runTest {
        val governor = RelayWorkGovernor(
            clock = { testScheduler.currentTime },
            resumeDebounceMs = 1_000L,
        )
        governor.setTestEnabled(true)
        governor.setForeground(false)
        val waiter = launch { governor.awaitForeground() }
        runCurrent()
        assertTrue(waiter.isActive)

        governor.setForeground(true)
        runCurrent()
        assertTrue(waiter.isActive)
        assertTrue(governor.isResumeDebounceActive())
        assertFalse(governor.allowPeriodicWork())

        advanceTimeBy(999L)
        runCurrent()
        assertTrue(waiter.isActive)
        advanceTimeBy(1L)
        runCurrent()
        assertTrue(waiter.isCompleted)
        assertTrue(governor.allowPeriodicWork())

        governor.setForeground(false)
        val rollbackWaiter = launch { governor.awaitForeground() }
        runCurrent()
        governor.setTestEnabled(false)
        runCurrent()
        assertTrue(rollbackWaiter.isCompleted)
        assertFalse(governor.backgrounded)
        assertTrue(governor.allowTemporaryRelay())
    }
}
