package social.tbone.spam

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import social.tbone.account.AccountRepository
import social.tbone.nostr.EventKind
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Feeds [TemplateLedger] from the relay pool chokepoint: every kind 1 /
 * kind 1111 event the client sees (timeline, threads, notifications,
 * search) is normalized and recorded — *except* from you or people you
 * follow, who are exempt from the spam signals entirely.
 *
 * Observation runs whether or not the user's toggles are on (cheap
 * normalization only), so the ledger has history the moment someone turns
 * the checks on — same posture as Satori's `observe()` at the pool.
 */
@Singleton
class SpamSignalsCollector @Inject constructor(
    private val pool: RelayPool,
    accountRepository: AccountRepository,
    profiles: social.tbone.profile.ProfileRepository,
) {
    private val exceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "SpamSignalsCollector failed")
    }

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + exceptionHandler,
    )

    @Volatile private var me: String? = null
    @Volatile private var follows: Set<String> = emptySet()

    init {
        scope.launch { profiles.profiles.collect { AdvancedFilterRuntime.updateProfiles(it) } }
        scope.launch {
            accountRepository.activeAccount.collect { account ->
                me = account?.pubkey
                follows = account?.follows?.toSet().orEmpty()
            }
        }
        scope.launch {
            pool.messages.collect { (_, msg) ->
                if (msg !is RelayMessage.EventMessage) return@collect
                val event = msg.event
                if (event.kind != EventKind.TEXT_NOTE && event.kind != EventKind.COMMENT) {
                    return@collect
                }
                if (!event.verify()) return@collect
                AdvancedFilterRuntime.observe(event)
                val author = event.pubkey
                if (author == me || author in follows) return@collect
                if (!event.verify()) return@collect
                val key = TemplateLedger.templateKey(event.content) ?: return@collect
                TemplateLedger.observe(key, author)
            }
        }
    }
}
