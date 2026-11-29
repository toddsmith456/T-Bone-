package social.tbone.reactions

import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import social.tbone.Tunables
import social.tbone.account.AccountRepository
import social.tbone.db.EngagementCacheEntity
import social.tbone.lists.MuteListRepository
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.nostr.replyEventId
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import social.tbone.settings.AppSettings
import social.tbone.settings.ContentFilter
import social.tbone.settings.FilterWord
import social.tbone.settings.NsfwMode
import social.tbone.spam.TemplateLedger
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks NIP-10 reply counts per note and whether the active user replied.
 *
 * State: `Map<eventId, replyCount>` and `Set<eventId>` of notes the active
 * account replied to. Feed/thread/profile call [subscribeTo] when a batch of
 * notes becomes visible, and a live collector counts replies as they stream.
 *
 * Replies that the content filters would HIDE (muted words, blocked authors,
 * NSFW hide mode) are not counted: the note card's "N replies" sits outside
 * the note, and pointing at replies you can never open is a dead count. The
 * raw total is kept internally and the hidden portion is subtracted at the
 * [replies] boundary, so changing the word list re-classifies what is known
 * instead of waiting for new replies to arrive.
 */
@Singleton
class RepliesRepository @Inject constructor(
    private val pool: RelayPool,
    private val accountRepository: AccountRepository,
    private val engagementCoordinator: EngagementSubscriptionCoordinator,
    private val engagementCache: EngagementCacheRepository,
    private val appSettings: AppSettings,
    private val muteRepository: MuteListRepository,
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught exception in RepliesRepository")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    private val replyCountCache = LruCache<String, Int>(Tunables.REACTION_CACHE_SIZE)
    private val liveReplyCountCache = LruCache<String, Int>(Tunables.REACTION_CACHE_SIZE)
    private val repliedCache = LruCache<String, Boolean>(Tunables.REACTION_CACHE_SIZE)
    // Reply event IDs already counted — prevents the SAME reply from being
    // counted multiple times when it arrives via several subscriptions
    // (feed + replies sub + thread live) or from multiple relays.
    private val countedReplyIds = LruCache<String, Boolean>(Tunables.REACTION_CACHE_SIZE * 4)

    /**
     * Reply events seen live, keyed by reply id. Retained so a muted-word /
     * block change can re-classify which replies are hidden without waiting
     * for the next reply to arrive. Bounded like the dedupe cache.
     */
    private val replyEvents = LruCache<String, Event>(Tunables.REACTION_CACHE_SIZE * 4)

    /** Hidden-reply bookkeeping: parentId -> how many replies filters hide. */
    private val hiddenLock = Any()
    private val hiddenReplyCounts = HashMap<String, Int>()
    private val _hiddenReplyCounts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Raw per-note totals (every reply counted), before hidden subtraction. */
    private val _rawReplies = MutableStateFlow<Map<String, Int>>(emptyMap())

    /**
     * Displayed reply counts: raw totals minus the replies the content
     * filters hide, floored at zero. A note card must not advertise replies
     * the reader can never open.
     */
    val replies: StateFlow<Map<String, Int>> = combine(
        _rawReplies,
        _hiddenReplyCounts,
    ) { raw, hidden ->
        if (hidden.isEmpty()) {
            raw
        } else {
            raw.mapValues { (id, count) -> (count - (hidden[id] ?: 0)).coerceAtLeast(0) }
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private val _repliedByMe = MutableStateFlow<Set<String>>(emptySet())
    val repliedByMe: StateFlow<Set<String>> = _repliedByMe.asStateFlow()

    // Option 2: 50ms conflated settle window coalesces bursty reply streams into
    // a single StateFlow update instead of copying the full map per reply event.
    private val pendingLock = Any()
    private val pendingReplyCounts = LinkedHashMap<String, Int>()
    private val pendingRepliedByMe = LinkedHashSet<String>()
    private val uiDirty = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var activePubkey: String? = null

    /** Follow set, so a mute on someone else never hides a followed author's reply. */
    @Volatile private var followedPubkeys: Set<String> = emptySet()

    init {
        scope.launch {
            for (signal in uiDirty) {
                delay(Tunables.UI_BATCH_WINDOW_MS)
                flushUiUpdates()
            }
        }
        scope.launch {
            accountRepository.activeAccount
                .map { it?.pubkey }
                .distinctUntilChanged()
                .collect { pubkey ->
                    activePubkey = pubkey
                    // AccountRepository emits again for ordinary profile/relay
                    // edits. Only an actual account switch should clear this
                    // UI marker; likes/reposts and account metadata updates must
                    // not erase the reply context already shown in the feed.
                    synchronized(pendingLock) { pendingRepliedByMe.clear() }
                    _repliedByMe.value = emptySet()
                }
        }
        scope.launch {
            accountRepository.activeAccount
                .map { it?.follows?.toSet().orEmpty() }
                .distinctUntilChanged()
                .collect { followedPubkeys = it }
        }
        // Filter changes re-classify the replies we have already seen, so the
        // displayed count shrinks (or grows back) without waiting for new
        // replies to arrive. The spam toggles, the template ledger's version
        // (a message crossing the multi-account threshold) and the follow set
        // (spam-signal exemption) all change what counts as hidden too.
        scope.launch {
            combine(
                combine(
                    appSettings.lookalikeFilterOn,
                    appSettings.templateFilterOn,
                    TemplateLedger.version,
                ) { lookalike, template, _ -> lookalike to template },
                muteRepository.effectiveMuted,
                appSettings.nsfwMode,
                appSettings.hideWords,
                accountRepository.activeAccount
                    .map { it?.follows?.toSet().orEmpty() }
                    .distinctUntilChanged(),
            ) { spam, blocked, nsfwMode, hideWords, follows ->
                ReclassifyInput(spam.first, spam.second, blocked, nsfwMode, hideWords, follows)
            }
                .distinctUntilChanged()
                .collect { input ->
                    reclassifyHidden(
                        input.blocked, input.nsfwMode, input.hideWords,
                        input.lookalike, input.template, input.follows,
                    )
                }
        }
        // Live collector: count replies as they stream from any subscription.
        scope.launch {
            pool.messages.collect { (_, msg) ->
                runCatching {
                    if (msg is RelayMessage.EventMessage
                        && (msg.event.kind == EventKind.TEXT_NOTE ||
                            msg.event.kind == EventKind.COMMENT)
                        && msg.event.verify()
                    ) {
                        val parentId = msg.event.parsedTags.replyEventId ?: return@runCatching
                        bump(parentId, msg.event)
                    }
                }.onFailure { t ->
                    if (t is CancellationException) throw t
                    Timber.w(t, "RepliesRepository message handling failed")
                }
            }
        }
    }

    private fun flushUiUpdates() {
        val (replyDelta, myDelta) = synchronized(pendingLock) {
            val r = if (pendingReplyCounts.isEmpty()) emptyMap() else pendingReplyCounts.toMap().also { pendingReplyCounts.clear() }
            val m = if (pendingRepliedByMe.isEmpty()) emptySet() else pendingRepliedByMe.toSet().also { pendingRepliedByMe.clear() }
            r to m
        }
        if (replyDelta.isNotEmpty()) {
            _rawReplies.update { current ->
                val merged = current + replyDelta
                if (merged.size > Tunables.REACTION_CACHE_SIZE) {
                    merged.entries.drop(merged.size - Tunables.REACTION_CACHE_SIZE + Tunables.REACTION_CACHE_SIZE / 4)
                        .associate { it.key to it.value }
                } else merged
            }
        }
        if (myDelta.isNotEmpty()) {
            _repliedByMe.update { current ->
                val merged = current + myDelta
                if (merged.size > Tunables.REACTION_CACHE_SIZE) {
                    merged.drop(merged.size - Tunables.REACTION_CACHE_SIZE + Tunables.REACTION_CACHE_SIZE / 4).toSet()
                } else merged
            }
        }
    }

    /** Seeds cold-start reply counts from Room before relay EOSE returns. */
    fun seedFromCache(entries: List<EngagementCacheEntity>) {
        if (entries.isEmpty()) return
        val seededCounts = LinkedHashMap<String, Int>()
        val seededMine = LinkedHashSet<String>()
        synchronized(replyCountCache) {
            for (entry in entries) {
                if (entry.replyCount > 0 && replyCountCache.get(entry.eventId) == null) {
                    replyCountCache.put(entry.eventId, entry.replyCount)
                    seededCounts[entry.eventId] = entry.replyCount
                }
                if (entry.repliedByMe) {
                    synchronized(repliedCache) { repliedCache.put(entry.eventId, true) }
                    seededMine += entry.eventId
                }
            }
        }
        if (seededCounts.isNotEmpty()) {
            _rawReplies.update { current -> seededCounts + current }
        }
        if (seededMine.isNotEmpty()) {
            _repliedByMe.update { current -> current + seededMine }
        }
    }

    /** Clears all in-memory reply count state (used during duress wipe). */
    fun clearMemory() {
        synchronized(replyCountCache) {
            replyCountCache.evictAll()
            liveReplyCountCache.evictAll()
        }
        synchronized(repliedCache) { repliedCache.evictAll() }
        synchronized(countedReplyIds) { countedReplyIds.evictAll() }
        replyEvents.evictAll()
        synchronized(hiddenLock) {
            hiddenReplyCounts.clear()
            _hiddenReplyCounts.value = emptyMap()
        }
        synchronized(pendingLock) {
            pendingReplyCounts.clear()
            pendingRepliedByMe.clear()
        }
        _rawReplies.value = emptyMap()
        _repliedByMe.value = emptySet()
    }

    /** Subscribe to replies for any note IDs not yet tracked (batched + combined). */
    fun subscribeTo(eventIds: List<String>) {
        engagementCoordinator.subscribeForNotes(eventIds)
    }

    private fun bump(parentId: String, reply: Event) {
        // Dedupe: each reply event is counted exactly once, no matter how
        // many subscriptions or relays delivered it.
        val isNew = synchronized(countedReplyIds) {
            if (countedReplyIds.get(reply.id) != null) {
                false
            } else {
                countedReplyIds.put(reply.id, true)
                true
            }
        }
        if (!isNew) return

        replyEvents.put(reply.id, reply)
        val hidden = isHiddenReply(reply)

        val count = synchronized(replyCountCache) {
            val live = (liveReplyCountCache.get(parentId) ?: 0) + 1
            liveReplyCountCache.put(parentId, live)
            val displayed = maxOf(replyCountCache.get(parentId) ?: 0, live)
            replyCountCache.put(parentId, displayed)
            displayed
        }
        if (hidden) noteHiddenReply(parentId)
        val shown = displayedFor(parentId, count)
        val isOwnReply = activePubkey != null && reply.pubkey == activePubkey
        val didReply = if (isOwnReply) {
            synchronized(repliedCache) { repliedCache.put(parentId, true) }
            true
        } else {
            synchronized(repliedCache) { repliedCache.get(parentId) == true }
        }
        synchronized(pendingLock) {
            pendingReplyCounts[parentId] = count
            if (isOwnReply) pendingRepliedByMe.add(parentId)
        }
        activePubkey?.let { acct ->
            // Persist the count the UI shows, so a cold-start seed agrees
            // with the filtered live count after a restart.
            engagementCache.recordReplySnapshot(acct, parentId, shown, didReply)
        }
        uiDirty.trySend(Unit)
    }

    /** True when the content filters would hide this reply from every surface. */
    private fun isHiddenReply(reply: Event): Boolean {
        val blocked = muteRepository.effectiveMuted.value
        val nsfwMode = appSettings.nsfwMode.value
        val hideWords = appSettings.hideWords.value
        val lookalike = appSettings.lookalikeFilterOn.value
        val template = appSettings.templateFilterOn.value
        if (
            blocked.isEmpty() && hideWords.isEmpty() && nsfwMode != NsfwMode.HIDE &&
            !lookalike && !template
        ) return false
        // No referenced-events map here: direct rules (muted words, blocked
        // author, NSFW hide, spam signals) plus the reply's own p-tags cover
        // the cases that reach the feed's "N replies" row.
        return ContentFilter.hideReason(
            reply,
            blocked,
            nsfwMode,
            hideWords,
            referencedEvents = emptyMap(),
            followedPubkeys = followedPubkeys,
            lookalikeFilterOn = lookalike,
            templateFilterOn = template,
            ownPubkey = activePubkey,
        ) != null
    }

    private fun noteHiddenReply(parentId: String) {
        synchronized(hiddenLock) {
            hiddenReplyCounts[parentId] = (hiddenReplyCounts[parentId] ?: 0) + 1
            _hiddenReplyCounts.value = HashMap(hiddenReplyCounts)
        }
    }

    /** Raw count minus the hidden replies, floored at zero. */
    private fun displayedFor(parentId: String, raw: Int): Int {
        val hidden = synchronized(hiddenLock) { hiddenReplyCounts[parentId] ?: 0 }
        return (raw - hidden).coerceAtLeast(0)
    }

    /**
     * Recomputes hidden-reply counts from the retained reply events after a
     * filter change. Parents whose replies have aged out of the retention
     * window keep their previous count — we can no longer judge them, and
     * keeping a real mute beats erasing it.
     */
    private fun reclassifyHidden(
        blocked: Set<String>,
        nsfwMode: NsfwMode,
        hideWords: Set<FilterWord>,
        lookalikeFilterOn: Boolean = false,
        templateFilterOn: Boolean = false,
        follows: Set<String> = followedPubkeys,
    ) {
        if (
            blocked.isEmpty() && hideWords.isEmpty() && nsfwMode != NsfwMode.HIDE &&
            !lookalikeFilterOn && !templateFilterOn
        ) {
            // No filter can hide anything: every count is exactly zero.
            synchronized(hiddenLock) {
                hiddenReplyCounts.clear()
                _hiddenReplyCounts.value = emptyMap()
            }
            return
        }
        val fresh = HashMap<String, Int>()
        val covered = HashSet<String>()
        for (reply in replyEvents.snapshot().values) {
            val parentId = reply.parsedTags.replyEventId ?: continue
            covered += parentId
            val hidden = ContentFilter.hideReason(
                reply,
                blocked,
                nsfwMode,
                hideWords,
                referencedEvents = emptyMap(),
                followedPubkeys = follows,
                lookalikeFilterOn = lookalikeFilterOn,
                templateFilterOn = templateFilterOn,
                ownPubkey = activePubkey,
            ) != null
            if (hidden) fresh[parentId] = (fresh[parentId] ?: 0) + 1
        }
        synchronized(hiddenLock) {
            val merged = HashMap<String, Int>()
            // Covered parents take the fresh verdict (absent = nothing hidden).
            for ((parentId, count) in fresh) merged[parentId] = count
            // Parents no longer covered by the retention window keep theirs.
            for ((parentId, count) in hiddenReplyCounts) {
                if (parentId !in covered) merged[parentId] = count
            }
            hiddenReplyCounts.clear()
            hiddenReplyCounts.putAll(merged)
            _hiddenReplyCounts.value = HashMap(hiddenReplyCounts)
        }
    }
}

/** One emission of the re-classification combine (bundled for distinctUntilChanged). */
private data class ReclassifyInput(
    val lookalike: Boolean,
    val template: Boolean,
    val blocked: Set<String>,
    val nsfwMode: NsfwMode,
    val hideWords: Set<FilterWord>,
    val follows: Set<String>,
)
