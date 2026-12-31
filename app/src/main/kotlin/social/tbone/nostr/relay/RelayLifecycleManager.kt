package social.tbone.nostr.relay

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import social.tbone.BuildConfig
import social.tbone.settings.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Supplies process-wide foreground state and the persisted Phase 1 test switch
 * to [RelayWorkGovernor]. This is intentionally independent of FeedScreen: a
 * pause or resume must also govern search, relay settings, and other screens.
 *
 * There is no DM/notification relay exception here. T-Bone has no DMs; local
 * notification UI work is not a relay subscription and is not changed.
 */
@Singleton
class RelayLifecycleManager @Inject constructor(
    private val governor: RelayWorkGovernor,
    private val appSettings: AppSettings,
    private val scope: CoroutineScope,
) {
    private var started = false

    private val processObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> governor.setForeground(true)
            Lifecycle.Event.ON_STOP -> governor.setForeground(false)
            else -> Unit
        }
    }

    @Synchronized
    fun start() {
        if (started) return
        started = true
        val processLifecycle = ProcessLifecycleOwner.get().lifecycle
        processLifecycle.addObserver(processObserver)
        // Also handle starting while already resumed or already stopped. The
        // observer replay plus this initial value covers both process orders.
        governor.setForeground(processLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        scope.launch {
            appSettings.relayWorkLifecycleTestEnabled.collect { enabled ->
                // The preference is private-beta-only. Do not let a value
                // shared across build variants enable governance in release.
                governor.setTestEnabled(BuildConfig.IS_BETA && enabled)
            }
        }
    }
}
