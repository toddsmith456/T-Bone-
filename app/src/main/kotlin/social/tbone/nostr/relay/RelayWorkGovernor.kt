package social.tbone.nostr.relay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Immutable snapshot of the Phase 1 relay-work lifecycle test.
 *
 * [backgrounded] is true only while the test is enabled and the process is not
 * in the foreground. [resumeAtMillis] debounces automatic work after resume;
 * explicit foreground user actions do not have to wait for that timer.
 */
data class RelayWorkState(
    val testEnabled: Boolean = false,
    val foreground: Boolean = true,
    val backgrounded: Boolean = false,
    val resumeAtMillis: Long = 0L,
)

/** Counters contain counts only—never relay URLs, account keys, or event content. */
data class RelayWorkMetrics(
    val temporaryAcquisitionsDeferred: Long = 0L,
    val reconnectsSuppressed: Long = 0L,
    val periodicWorkDeferred: Long = 0L,
    val speculativeWorkDeferred: Long = 0L,
    val idleRelaysClosed: Long = 0L,
    val subscriptionsPaused: Long = 0L,
    val resumeReconnects: Long = 0L,
)

/**
 * App-wide, testable governance for relay work.
 *
 * The class deliberately has no Android dependency. [RelayLifecycleManager]
 * supplies process lifecycle and the persisted beta switch; [RelayPool] and
 * the media/feed call sites supply the work decisions. With the default
 * disabled state every operation is allowed, preserving the pre-Phase-1 behavior.
 */
class RelayWorkGovernor(
    private val clock: () -> Long = System::currentTimeMillis,
    private val resumeDebounceMs: Long = DEFAULT_RESUME_DEBOUNCE_MS,
) {
    private val _state = MutableStateFlow(RelayWorkState())
    val state: StateFlow<RelayWorkState> = _state.asStateFlow()

    private val _metrics = MutableStateFlow(RelayWorkMetrics())
    val metrics: StateFlow<RelayWorkMetrics> = _metrics.asStateFlow()

    val backgrounded: Boolean get() = _state.value.backgrounded

    @Synchronized
    fun setTestEnabled(enabled: Boolean) {
        val old = _state.value
        val backgrounded = enabled && !old.foreground
        _state.value = RelayWorkState(
            testEnabled = enabled,
            foreground = old.foreground,
            backgrounded = backgrounded,
            // A disabled test must not leave a stale deadline for a later
            // enable. Enabling while foregrounded starts with no debounce.
            resumeAtMillis = if (!enabled || !old.testEnabled || backgrounded) 0L else old.resumeAtMillis,
        )
    }

    @Synchronized
    fun setForeground(foreground: Boolean) {
        val old = _state.value
        val wasBackgrounded = old.backgrounded
        val backgrounded = old.testEnabled && !foreground
        val now = clock()
        _state.value = RelayWorkState(
            testEnabled = old.testEnabled,
            foreground = foreground,
            backgrounded = backgrounded,
            resumeAtMillis = if (old.testEnabled && foreground && wasBackgrounded) {
                now + resumeDebounceMs
            } else if (!foreground || !old.testEnabled) {
                0L
            } else {
                old.resumeAtMillis
            },
        )
    }

    /** Whether a new temporary lease may be opened immediately. */
    fun allowTemporaryRelay(): Boolean {
        if (!backgrounded) return true
        recordTemporaryAcquisitionDeferred()
        return false
    }

    /** Whether an automatic reconnect may be attempted right now. */
    fun allowReconnect(): Boolean {
        if (!backgrounded && !isResumeDebounceActive()) return true
        recordReconnectSuppressed()
        return false
    }

    /** Whether a periodic relay search may run, including the resume debounce. */
    fun allowPeriodicWork(): Boolean {
        if (!backgrounded && !isResumeDebounceActive()) return true
        recordPeriodicWorkDeferred()
        return false
    }

    /** Whether speculative media work may run, including the resume debounce. */
    fun allowSpeculativeWork(): Boolean {
        if (!backgrounded && !isResumeDebounceActive()) return true
        recordSpeculativeWorkDeferred()
        return false
    }

    fun isResumeDebounceActive(): Boolean {
        val snapshot = _state.value
        return snapshot.testEnabled && snapshot.foreground && clock() < snapshot.resumeAtMillis
    }

    /**
     * Waits until automatic relay work may resume. Returns true if this call
     * actually waited for a background period or the resume debounce.
     *
     * Disabling the test wakes waiters immediately, which is the rollback path.
     */
    suspend fun awaitForeground(): Boolean {
        var waited = false
        while (true) {
            val snapshot = _state.value
            if (!snapshot.testEnabled) return waited
            if (!snapshot.foreground) {
                waited = true
                state.first { !it.testEnabled || it.foreground }
                continue
            }
            val remaining = snapshot.resumeAtMillis - clock()
            if (remaining > 0L) {
                waited = true
                // Race the debounce against a lifecycle/settings change so the
                // rollback switch can release waiters immediately.
                withTimeoutOrNull(remaining) {
                    state.first { !it.testEnabled || !it.foreground || it.backgrounded }
                }
                continue
            }
            return waited
        }
    }

    internal fun recordTemporaryAcquisitionDeferred() {
        _metrics.update { it.copy(temporaryAcquisitionsDeferred = it.temporaryAcquisitionsDeferred + 1L) }
    }

    internal fun recordReconnectSuppressed() {
        _metrics.update { it.copy(reconnectsSuppressed = it.reconnectsSuppressed + 1L) }
    }

    internal fun recordPeriodicWorkDeferred() {
        _metrics.update { it.copy(periodicWorkDeferred = it.periodicWorkDeferred + 1L) }
    }

    internal fun recordSpeculativeWorkDeferred() {
        _metrics.update { it.copy(speculativeWorkDeferred = it.speculativeWorkDeferred + 1L) }
    }

    internal fun recordIdleRelayClosed() {
        _metrics.update { it.copy(idleRelaysClosed = it.idleRelaysClosed + 1L) }
    }

    internal fun recordSubscriptionPaused() {
        _metrics.update { it.copy(subscriptionsPaused = it.subscriptionsPaused + 1L) }
    }

    internal fun recordResumeReconnect() {
        _metrics.update { it.copy(resumeReconnects = it.resumeReconnects + 1L) }
    }

    companion object {
        const val DEFAULT_RESUME_DEBOUNCE_MS = 1_500L
    }
}
