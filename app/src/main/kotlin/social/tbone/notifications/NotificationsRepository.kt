package social.tbone.notifications

import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import social.tbone.account.AccountRepository
import social.tbone.calendar.CalendarRepository
import social.tbone.db.EventRepository
import social.tbone.db.NotificationDao
import social.tbone.db.NotificationEntity
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.nostr.Filter
import social.tbone.nostr.Nip57
import social.tbone.nostr.Nip88
import social.tbone.nostr.NostrJson
import social.tbone.nostr.relay.RelayHintCache
import social.tbone.nostr.relay.RelayHintPolicy
import social.tbone.nostr.relay.RelayMessage
import social.tbone.nostr.relay.RelayPool
import social.tbone.nostr.replyEventId
import social.tbone.profile.ProfileRepository
import social.tbone.settings.AppSettings
import social.tbone.spam.TemplateLedger
import social.tbone.ui.feed.QuoteLookupSession
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The full Wisp-style notification mechanism, kept alive app-wide.
 *
 * - Holds long-lived relay subscriptions for the active account (p-tags, plus
 *   an e-tag subscription over your own recent notes), re-sent by RelayPool on
 *   every reconnect.
 * - Caches the latest 200 notifications per account in Room so the tab opens
 *   instantly; older history loads on demand via [loadMore].
 * - Groups reactions/reposts per referenced note (emoji → actor lists),
 *   replies/quotes/mentions per event, follows per actor; keeps a flat list,
 *   a 24h summary and an unread flag.
 * - Debounces rebuilds (16 ms) and dedupes with a seen-events cache.
 * - Ownership: reactions/reposts only notify when the referenced note is yours.
 */
@Singleton
class NotificationsRepository @Inject constructor(
    private val pool: RelayPool,
    private val accountRepository: AccountRepository,
    private val profileRepository: ProfileRepository,
    private val eventRepository: EventRepository,
    private val appSettings: AppSettings,
    private val notificationDao: NotificationDao,
    private val calendarRepository: CalendarRepository,
    private val steakRepository: social.tbone.tokens.SteakRepository,
    private val muteRepository: social.tbone.lists.MuteListRepository,
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught exception in NotificationsRepository")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    private val seenEvents = LruCache<String, Boolean>(4000)
    private val lock = Any()
    private val groupMap = mutableMapOf<String, NotifGroup>()
    private val flatItems = mutableListOf<FlatNotifItem>()
    private val flatItemIds = mutableSetOf<String>()
    // id -> created_at, insertion-ordered so we can prune the oldest.
    private val myOwnEventIds = LinkedHashMap<String, Long>()

    @Volatile private var currentPubkey: String? = null
    @Volatile private var settled = false

    private var notifSubId: String? = null
    private var ownRefSubId: String? = null
    private var ownRefResubJob: Job? = null
    private var eoseTimeoutJob: Job? = null

    // "Load more" pagination state. Each query asks for the next page before
    // the oldest loaded event, so sparse activity across long gaps is not lost.
    private var pagedSubId: String? = null
    private var pagedTimeoutJob: Job? = null
    @Volatile private var pagedExpectedRelays: Set<String> = emptySet()
    private val pagedEoseRelays = ConcurrentHashMap.newKeySet<String>()
    private val pagedBuffer = mutableListOf<Event>()
    @Volatile private var pagedUntil: Long = 0L
    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    private val _hasMore = MutableStateFlow(false)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()

    private val rebuildSignals = Channel<Unit>(Channel.CONFLATED)

    // Coalesced notification persistence (see persist/flushPendingPersist).
    private val persistLock = Any()
    private val pendingPersist = LinkedHashMap<String, NotificationEntity>()
    private val persistFlushSignal = Channel<Unit>(Channel.CONFLATED)

    private val _groups = MutableStateFlow<List<NotifGroup>>(emptyList())
    val groups: StateFlow<List<NotifGroup>> = _groups.asStateFlow()

    private val _flat = MutableStateFlow<List<FlatNotifItem>>(emptyList())

    /** Uncapped in-memory rows from the past 24 hours, used for accurate totals. */
    private val _recentItems = MutableStateFlow<List<FlatNotifItem>>(emptyList())
    val recentItems: StateFlow<List<FlatNotifItem>> = _recentItems.asStateFlow()

    /**
     * Calendar events surface in the notification tab exactly like any other
     * notification: upcoming / in-progress events become CALENDAR rows,
     * merged with the Nostr feed and sorted newest-first.
     */
    val flat: Flow<List<FlatNotifItem>> = combine(
        _flat,
        calendarRepository.events.map { events ->
            val now = System.currentTimeMillis()
            // Calendar events surface only from 10 minutes before an
            // occurrence starts (and stay while one is starting) — same rule
            // as the OS alarms. Repeating events contribute each occurrence.
            val windowStart = now - 10L * 60L * 1000L
            val windowEnd = now + 10L * 60L * 1000L
            events.mapNotNull { event ->
                val next = event.nextOccurrenceAtOrAfter(windowStart) ?: return@mapNotNull null
                if (next > windowEnd) null
                else FlatNotifItem(
                    id = "cal_${event.id}_$next",
                    type = NotifType.CALENDAR,
                    actorPubkey = "calendar",
                    timestamp = next,
                    calendarEventId = event.id,
                    calendarTitle = event.title,
                )
            }
        },
    ) { nostr, cal ->
        (nostr + cal).sortedByDescending { it.timestamp }.distinctBy { it.id }
    }

    private val _summary = MutableStateFlow(NotifSummary())
    val summary: StateFlow<NotifSummary> = _summary.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val refLookup = QuoteLookupSession(
        scope = scope,
        pool = pool,
        eventRepository = eventRepository,
        appSettings = appSettings,
        labelPrefix = "notif",
        onResolved = { ev -> fetchProfiles(listOf(ev.pubkey)) },
    )

    val referencedNotes: StateFlow<Map<String, Event>> = refLookup.quotedEvents

    /**
     * Referenced notes whose lookup genuinely finished without returning an
     * event, so notification cards can show "not available" instead of "loading…".
     */
    val unresolvedReferencedIds: StateFlow<Set<String>> = refLookup.unresolvedQuoteIds

    fun retryReferencedNote(id: String) = refLookup.retryId(id)

    /**
     * Spam-signal toggles + the template ledger's version, so a toggle flip
     * or a new multi-account template re-runs the dot's gate (the list uses
     * the same inputs through the view model's config).
     */
    private val spamSignals: Flow<Pair<Boolean, Boolean>> = combine(
        appSettings.lookalikeFilterOn,
        appSettings.templateFilterOn,
        TemplateLedger.version,
    ) { lookalike, template, _ -> lookalike to template }

    /**
     * Filter inputs for [hasUnread], mirrored from the view model's list
     * gate: type filters, blocks, NSFW mode, hidden words, the follow set
     * (a followed author's notification is never hidden by reference) and
     * the opt-in spam signals (which exempt follows and self).
     */
    private val visibilityConfig: Flow<NotificationVisibilityConfig> = combine(
        appSettings.notificationEnabledTypes,
        combine(muteRepository.effectiveMuted, appSettings.advancedFilters) { blocked, advanced ->
            blocked to advanced.notificationMutedAuthors
        },
        appSettings.nsfwMode,
        appSettings.hideWords,
        combine(accountRepository.activeAccount, spamSignals) { account, spam -> account to spam },
    ) { names, blocked, nsfwMode, hideWords, accountAndSpam ->
        val (account, spam) = accountAndSpam
        NotificationVisibilityConfig(
            enabledTypes = names.mapNotNull { NotifFilter.fromName(it) }.toSet()
                // An unknown name (a filter from a newer build) must not
                // silently disable everything else; an empty set means the
                // user turned every filter off.
                .ifEmpty { if (names.isEmpty()) emptySet() else NotifFilter.entries.toSet() },
            blockedPubkeys = blocked.first,
            notificationMutedAuthors = blocked.second,
            nsfwMode = nsfwMode,
            hideWords = hideWords,
            followedPubkeys = account?.follows?.toSet().orEmpty(),
            revision = TemplateLedger.version.value,
            ownPubkey = account?.pubkey,
            lookalikeFilterOn = spam.first,
            templateFilterOn = spam.second,
        )
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val accountReadCursor: Flow<Long> = accountRepository.activeAccount
        .map { it?.pubkey }
        .distinctUntilChanged()
        .flatMapLatest { pubkey ->
            if (pubkey.isNullOrBlank()) flowOf(0L) else appSettings.lastViewedNotificationsAtFor(pubkey)
        }

    /**
     * Unread flag driving the bell dot. TRUE only when at least one row the
     * user would actually SEE — obeying the same type/block/NSFW/muted-word
     * rules as the list — is newer than the last visit. A reply hidden by a
     * muted word must not light the dot: opening the tab cannot reveal it,
     * so the dot would claim an update that does not exist.
     */
    val hasUnread: StateFlow<Boolean> = combine(
        _flat,
        visibilityConfig,
        refLookup.quotedEvents,
        accountReadCursor,
    ) { rows, config, refs, lastReadTs ->
        rows.any { it.timestamp > lastReadTs && isNotificationVisible(it, config, refs) }
    }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    companion object {
        /** Nostr subscriptions and the summary remain scoped to 24 hours. */
        private const val RECENT_WINDOW_SECONDS = 86_400L
        private const val CACHE_LIMIT = 200
        private const val SUMMARY_QUERY_LIMIT = 10_000
        /** Coalescing window for notification row writes (ms). */
        private const val PERSIST_FLUSH_WINDOW_MS = 250L
        private const val PAGE_SIZE = 200
        private const val PAGE_TIMEOUT_MS = 15_000L
        private const val SQLITE_IN_BATCH = 500
    }

    init {
        scope.launch {
            accountRepository.activeAccount
                .distinctUntilChangedBy { it?.pubkey }
                .collect { account ->
                    if (account != null) start(account.pubkey) else stop()
                }
        }
        scope.launch {
            for (signal in rebuildSignals) {
                delay(16)
                while (rebuildSignals.tryReceive().isSuccess) Unit
                rebuild()
            }
        }
        scope.launch {
            for (signal in persistFlushSignal) {
                // Coalesce a burst (a backfill page, a reconnect replay) into one
                // transaction instead of one per notification.
                delay(PERSIST_FLUSH_WINDOW_MS)
                while (persistFlushSignal.tryReceive().isSuccess) Unit
                flushPendingPersist()
            }
        }
        scope.launch {
            pool.messages.collect { poolMessage ->
                runCatching {
                    val msg = poolMessage.message
                    when (msg) {
                        is RelayMessage.EventMessage -> {
                            val event = msg.event
                            if (!event.verify()) return@runCatching
                            when {
                                event.kind == EventKind.METADATA -> profileRepository.processEvent(event)
                                msg.subscriptionId == pagedSubId -> ingestPaged(event)
                                msg.subscriptionId == notifSubId -> ingest(event)
                                msg.subscriptionId == ownRefSubId -> ingest(event)
                                else -> {
                                    val me = currentPubkey
                                    if (me != null && event.pubkey == me) {
                                        rememberOwnEvent(event)
                                    }
                                }
                            }
                        }
                        is RelayMessage.EndOfStoredEvents -> {
                            when {
                                msg.subscriptionId == notifSubId && !settled -> {
                                    settled = true
                                    _isLoading.value = false
                                    _hasMore.value = true
                                    rebuildSignals.trySend(Unit)
                                }
                                msg.subscriptionId == pagedSubId -> {
                                    pagedEoseRelays.add(RelayPool.normalize(poolMessage.relayUrl))
                                    if (pagedExpectedRelays.isEmpty() ||
                                        pagedEoseRelays.containsAll(pagedExpectedRelays)
                                    ) {
                                        finishPaged(msg.subscriptionId)
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }.onFailure { t ->
                    if (t is CancellationException) throw t
                    Timber.e(t, "NotificationsRepository message handling failed")
                }
            }
        }
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    private suspend fun start(pubkey: String) {
        stop()
        currentPubkey = pubkey
        pagedUntil = 0L
        _hasMore.value = false
        settled = false
        _isLoading.value = true
        synchronized(lock) { myOwnEventIds.clear() }
        refLookup.reset(clearResolved = true)

        // Seed "events I wrote" FIRST (authored notes directly, plus
        // feed-cached notes filtered to this account). A reply/comment may
        // never belong to the home feed, and a poll is not present in older
        // caches; both still need tracking so reactions, reposts and votes
        // can be attributed. The cache validation below needs this set.
        val mine = (
            eventRepository.getRecentAuthoredEvents(pubkey) +
                eventRepository.getRecentFeedEvents(pubkey)
            ).filter { it.pubkey == pubkey }
            .distinctBy { it.id }
        synchronized(lock) {
            mine.forEach { myOwnEventIds[it.id] = it.createdAt }
            pruneOwnEventIdsLocked()
        }
        resubscribeOwnRefs()

        // Restore the latest 200 notifications (not merely the last 24 hours)
        // so the tab opens instantly with a useful, bounded history — but
        // re-validate every restored row through the same eligibility gate
        // as live events. Rows written by older builds could contain events
        // that never involved this account (relays that ignored the #p
        // filter on the "load older" path); those are dropped here and
        // deleted from the database, so a poisoned cache heals itself on
        // the next launch instead of greeting the user forever.
        val cached = notificationDao.getLatest(pubkey, CACHE_LIMIT)
        val invalidIds = mutableListOf<String>()
        synchronized(lock) {
            groupMap.clear()
            flatItems.clear()
            flatItemIds.clear()
        }
        for (entity in cached) {
            val item = runCatching {
                NostrJson.decodeFromString<FlatNotifItem>(entity.json)
            }.getOrNull()
            if (item == null || !isStillValid(item, pubkey)) {
                invalidIds.add(entity.id)
                continue
            }
            synchronized(lock) {
                if (flatItemIds.add(item.id)) {
                    flatItems.add(item)
                } else if (entity.id != item.id) {
                    invalidIds.add(entity.id)
                }
            }
        }
        synchronized(lock) {
            flatItems.sortByDescending { it.timestamp }
            rebuildGroupsFromFlatLocked()
        }
        _hasMore.value = synchronized(lock) { flatItems.isNotEmpty() }
        rebuild()
        if (invalidIds.isNotEmpty()) {
            scope.launch {
                runCatching {
                    invalidIds.chunked(SQLITE_IN_BATCH).forEach { chunk ->
                        notificationDao.deleteByIds(pubkey, chunk)
                    }
                }
            }
        }

        // Enforce the per-account cache bound even if this database was upgraded
        // from a build that retained an unbounded/24-hour time window.
        scope.launch {
            runCatching { notificationDao.keepLatest(pubkey, CACHE_LIMIT) }
                .onFailure { Timber.w(it, "Failed pruning notification cache") }
        }

        subscribeNotifications(pubkey)

        // Safety net: never leave the spinner spinning if a relay never sends
        // EOSE. Show what we have (cached or empty) after a few seconds.
        eoseTimeoutJob?.cancel()
        eoseTimeoutJob = scope.launch {
            delay(8_000)
            if (!settled) {
                settled = true
                _isLoading.value = false
                _hasMore.value = true
                rebuildSignals.trySend(Unit)
            }
        }
    }

    private fun stop() {
        currentPubkey = null
        // Queued writes belong to the account that just went inactive.
        synchronized(persistLock) { pendingPersist.clear() }
        notifSubId?.let { pool.unsubscribe(it) }
        notifSubId = null
        ownRefSubId?.let { pool.unsubscribe(it) }
        ownRefSubId = null
        ownRefResubJob?.cancel()
        ownRefResubJob = null
        pagedSubId?.let { pool.unsubscribe(it) }
        pagedSubId = null
        pagedExpectedRelays = emptySet()
        pagedEoseRelays.clear()
        pagedTimeoutJob?.cancel()
        pagedTimeoutJob = null
        synchronized(lock) { pagedBuffer.clear() }
        _loadingMore.value = false
        eoseTimeoutJob?.cancel()
        eoseTimeoutJob = null
        refLookup.reset(clearResolved = true)
    }

    private fun subscribeNotifications(pubkey: String) {
        val since = now() - RECENT_WINDOW_SECONDS
        notifSubId = pool.subscribe(
            listOf(Filter.notifications(pubkey, limit = SUMMARY_QUERY_LIMIT).copy(since = since)),
            label = "notifications",
        )
    }

    /** Pull-to-refresh: drop live state, keep cache, re-ask relays. */
    fun refresh() {
        val me = currentPubkey ?: return
        synchronized(lock) {
            // Keep the visible cache in place while refreshing the relay query;
            // clearing it here made pull-to-refresh flash an empty screen.
            seenEvents.evictAll()
        }
        _isLoading.value = true
        _hasMore.value = true
        settled = false
        notifSubId?.let { pool.unsubscribe(it) }
        subscribeNotifications(me)
        eoseTimeoutJob?.cancel()
        eoseTimeoutJob = scope.launch {
            delay(8_000)
            if (!settled) {
                settled = true
                _isLoading.value = false
                _hasMore.value = true
                rebuildSignals.trySend(Unit)
            }
        }
    }

    /** Marks everything seen as of right now. */
    fun markRead() {
        val pubkey = currentPubkey ?: return
        // Relay event timestamps can be ahead of device time. Advance to the
        // newest row already loaded as well, otherwise opening notifications
        // leaves a phantom dot on a future-dated cached event.
        val readThrough = notificationReadThroughTimestamp(System.currentTimeMillis() / 1000, _flat.value)
        scope.launch {
            appSettings.setLastViewedNotificationsAtFor(pubkey, readThrough)
        }
    }

    // ── Ingestion ─────────────────────────────────────────────────────────────

    private suspend fun ingest(event: Event) {
        val me = currentPubkey ?: return
        if (event.pubkey == me) {
            rememberOwnEvent(event)
            return
        }
        // No relay-side filtering is trusted here: mergeEvent classifies the
        // event through classifyNotification, which requires the event
        // itself to prove it involves this account.
        synchronized(lock) {
            if (seenEvents.get(event.id) != null) return
            seenEvents.put(event.id, true)
        }
        val item = mergeEvent(event)
        if (item != null) {
            noteSeen(event)
            persist(item)
        }
    }

    /** Older, on-demand page — merge without touching unread/latest markers. */
    private fun ingestPaged(event: Event) {
        val me = currentPubkey ?: return
        if (event.pubkey == me) return
        synchronized(lock) {
            if (seenEvents.get(event.id) != null) return
            seenEvents.put(event.id, true)
            pagedBuffer.add(event)
        }
    }

    /**
     * Classifies [event] through the shared eligibility gate and merges it.
     * Every entry point (live subscription, own-refs subscription, and the
     * "load older" pages) funnels through here, so no path can create a
     * notification for an event that does not provably involve the account —
     * regardless of what any relay chose to send.
     */
    private suspend fun mergeEvent(event: Event): FlatNotifItem? {
        val me = currentPubkey ?: return null
        val ownIds = resolveOwnIds(event, me)
        return when (classifyNotification(event, me) { it in ownIds }) {
            NotificationClass.REACTION -> {
                val refId = event.parsedTags.lastOrNull { it.name == "e" }?.value() ?: return null
                synchronized(lock) { mergeReactionLocked(event, refId) }
            }
            NotificationClass.REPOST -> {
                val refId = event.parsedTags.lastOrNull { it.name == "e" }?.value() ?: return null
                synchronized(lock) { mergeRepostLocked(event, refId) }
            }
            NotificationClass.VOTE -> {
                val pollId = Nip88.getPollEventId(event) ?: return null
                synchronized(lock) { mergeVoteLocked(event, pollId) }
            }
            NotificationClass.QUOTE -> {
                val quoteId = notificationQuoteIds(event).firstOrNull { it in ownIds } ?: return null
                val item = synchronized(lock) { mergeQuoteLocked(event, quoteId) }
                scope.launch { eventRepository.save(event, "") }
                item
            }
            NotificationClass.REPLY -> {
                val replyId = event.parsedTags.replyEventId ?: return null
                val item = synchronized(lock) { mergeReplyLocked(event, replyId) }
                scope.launch { eventRepository.save(event, "") }
                item
            }
            NotificationClass.MENTION -> {
                val item = synchronized(lock) { mergeMentionLocked(event) }
                scope.launch { eventRepository.save(event, "") }
                item
            }
            NotificationClass.ZAP -> synchronized(lock) { mergeZapLocked(event) }
            NotificationClass.STEAK -> {
                steakRepository.onIncomingOfferObserved(event)
                synchronized(lock) { mergeSteakLocked(event) }
            }
            null -> null
        }
    }

    /**
     * Resolves which of the events referenced by [event] belong to [me]:
     * the tracked own-event set first, then the local event cache for the
     * few ids not already known.
     */
    private suspend fun resolveOwnIds(event: Event, me: String): Set<String> {
        val candidates = buildSet {
            addAll(notificationReferencedIds(event))
            addAll(notificationQuoteIds(event))
            Nip88.getPollEventId(event)?.let { add(it) }
        }
        if (candidates.isEmpty()) return emptySet()
        val own = HashSet<String>()
        val unknown = synchronized(lock) {
            candidates.filterTo(own) { it in myOwnEventIds }
            candidates - own
        }
        for (id in unknown) {
            if (eventRepository.getById(id)?.pubkey == me) own.add(id)
        }
        return own
    }

    private fun noteSeen(event: Event) {
        _hasMore.value = true
        rebuildSignals.trySend(Unit)
    }

    /**
     * Re-checks a cache-restored row before it is shown again. Text-note
     * rows carry their event, so they are held to exactly the live standard
     * (classifyNotification must agree with the row's type). Reaction,
     * repost and vote rows carry only a referenced id: they are dropped
     * only when that note is positively known to be someone else's, never
     * merely because it aged out of the local event cache.
     */
    private suspend fun isStillValid(item: FlatNotifItem, me: String): Boolean {
        if (item.actorPubkey == me) return false
        return when (item.type) {
            NotifType.MENTION, NotifType.REPLY, NotifType.QUOTE -> {
                val note = item.note ?: return false
                if (note.pubkey == me) return false
                val ownIds = resolveOwnIds(note, me)
                when (classifyNotification(note, me) { it in ownIds }) {
                    NotificationClass.MENTION -> item.type == NotifType.MENTION
                    NotificationClass.REPLY -> item.type == NotifType.REPLY
                    NotificationClass.QUOTE -> item.type == NotifType.QUOTE
                    else -> false
                }
            }
            NotifType.REACTION, NotifType.REPOST, NotifType.VOTE -> {
                val refId = item.referencedEventId ?: return false
                val knownOwn = synchronized(lock) { refId in myOwnEventIds }
                if (knownOwn) return true
                val author = eventRepository.getById(refId)?.pubkey
                author == null || author == me
            }
            // A zap was already proved to be addressed to us by the eligibility
            // gate when it was ingested; there is no referenced note to re-check
            // and the actor is the sender decoded from the receipt.
            NotifType.ZAP -> true
            NotifType.STEAK -> {
                val offer = item.tokenOffer ?: return false
                offer.pubkey != me && social.tbone.nostr.DailyTokens.parseOffer(
                    event = offer,
                    nowSeconds = now(),
                    requireSig = false,
                )?.let { it.slug == social.tbone.nostr.DailyTokens.STEAK_SLUG && it.recipientPubkey == me } == true
            }
            NotifType.CALENDAR -> true
        }
    }

    /**
     * Queue a merged notification for persistence.
     *
     * This used to `scope.launch` one coroutine per notification, each doing its own
     * INSERT followed by its own `keepLatest` trim. A 24 h backfill therefore issued
     * thousands of separate transactions and thousands of DELETE passes, all on the
     * same thread pool the feed's reads were using. Writes now coalesce into one
     * batch insert and one trim per flush.
     */
    private fun persist(item: FlatNotifItem) {
        val me = currentPubkey ?: return
        val entity = NotificationEntity(
            id = item.id,
            pubkey = me,
            type = item.type.name,
            json = NostrJson.encodeToString(FlatNotifItem.serializer(), item),
            createdAt = item.timestamp,
        )
        synchronized(persistLock) { pendingPersist[entity.id] = entity }
        persistFlushSignal.trySend(Unit)
    }

    /** Writes every queued notification row in one transaction, then trims once. */
    private suspend fun flushPendingPersist() {
        val batch = synchronized(persistLock) {
            if (pendingPersist.isEmpty()) return
            pendingPersist.values.toList().also { pendingPersist.clear() }
        }
        val me = currentPubkey
        if (me == null) {
            // Account went away mid-flush (sign-out, duress wipe). Drop the batch
            // rather than write rows for a pubkey that is no longer active.
            return
        }
        runCatching {
            notificationDao.upsertAll(batch)
            notificationDao.keepLatest(me, CACHE_LIMIT)
        }.onFailure { Timber.w(it, "Failed persisting %d notification row(s)", batch.size) }
    }

    // ── "Load more" pagination ────────────────────────────────────────────────

    /** Fetch one older page, ending just before the oldest loaded notification. */
    fun loadMore() {
        val me = currentPubkey ?: return
        if (_loadingMore.value || pagedSubId != null) return

        val before = pagedUntil.takeIf { it > 0L }
            ?: synchronized(lock) { flatItems.minOfOrNull { it.timestamp } }
            ?: (now() - RECENT_WINDOW_SECONDS)
        if (before <= 1L) {
            _hasMore.value = false
            return
        }

        pagedUntil = before
        _loadingMore.value = true
        synchronized(lock) { pagedBuffer.clear() }
        val subId = java.util.UUID.randomUUID().toString().take(8)
        pagedExpectedRelays = pool.relayUrls().map(RelayPool::normalize).toSet()
        pagedEoseRelays.clear()
        // Register the ID before sending REQ so a fast relay cannot beat setup.
        pagedSubId = subId
        pool.subscribe(
            listOf(Filter.notifications(me, limit = PAGE_SIZE).copy(until = before - 1)),
            id = subId,
            label = "notif-older",
        )
        pagedTimeoutJob?.cancel()
        pagedTimeoutJob = scope.launch {
            delay(PAGE_TIMEOUT_MS)
            finishPaged(subId)
        }
    }

    /** Completes an older page on EOSE or timeout, then advances its cursor. */
    private fun finishPaged(subId: String) {
        if (pagedSubId != subId) return
        pagedSubId = null
        pagedExpectedRelays = emptySet()
        pagedEoseRelays.clear()
        pagedTimeoutJob?.cancel()
        pagedTimeoutJob = null
        pool.unsubscribe(subId)
        val events = synchronized(lock) {
            val batch = pagedBuffer.toList()
            pagedBuffer.clear()
            batch
        }

        if (events.isEmpty()) {
            _hasMore.value = false
            _loadingMore.value = false
            return
        }

        // Advance by the oldest relay event, even if it does not map to a
        // visible notification (for example a reaction to someone else's note).
        val nextCursor = events.minOf { it.createdAt }
        scope.launch {
            for (event in events) {
                val item = mergeEvent(event)
                if (item != null) persist(item)
            }
            synchronized(lock) {
                flatItems.sortByDescending { it.timestamp }
                rebuildGroupsFromFlatLocked()
            }
            pagedUntil = nextCursor
            _hasMore.value = true
            _loadingMore.value = false
            rebuild()
        }
    }

    // ── Merge (all called under lock) ─────────────────────────────────────────

    private fun mergeReactionLocked(event: Event, refId: String): FlatNotifItem {
        val key = "reactions:$refId"
        val existing = groupMap[key] as? NotifGroup.ReactionGroup
        val reactions = (existing?.reactions ?: emptyMap()).toMutableMap()
        val timestamps = (existing?.reactionTimestamps ?: emptyMap()).toMutableMap()
        val emoji = event.content.trim().ifEmpty { "❤️" }
        val current = reactions[emoji].orEmpty()
        if (event.pubkey !in current) {
            reactions[emoji] = current + event.pubkey
            timestamps[event.pubkey] = event.createdAt
        }
        groupMap[key] = NotifGroup.ReactionGroup(
            groupId = key,
            referencedEventId = refId,
            reactions = reactions,
            reactionTimestamps = timestamps,
            repostPubkeys = existing?.repostPubkeys ?: emptyList(),
            repostTimestamps = existing?.repostTimestamps ?: emptyMap(),
            latestTimestamp = maxOf(existing?.latestTimestamp ?: 0L, event.createdAt),
        )
        val item = FlatNotifItem(
            id = "reaction:$refId:${event.pubkey}:${emoji.hashCode()}",
            type = NotifType.REACTION,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            referencedEventId = refId,
            emoji = emoji,
        )
        addFlatLocked(item)
        return item
    }

    /**
     * A NIP-57 zap receipt.
     *
     * Keyed by the receipt id, not by actor: someone can zap the same note twice
     * and each zap is its own event worth showing (and its own amount). The actor
     * is the sender decoded from the embedded zap request, because the receipt's
     * own author is the recipient's Lightning node.
     */
    private fun mergeZapLocked(event: Event): FlatNotifItem? {
        val receipt = Nip57.receipt(event) ?: return null
        val sender = receipt.sender ?: return null
        val item = FlatNotifItem(
            id = "zap:${event.id}",
            type = NotifType.ZAP,
            actorPubkey = sender,
            timestamp = event.createdAt,
            referencedEventId = receipt.zappedEventId,
            zapSats = receipt.amountSats,
            // Keep the comment short enough for a row; the full text is still in
            // the receipt if it is ever needed.
            zapComment = receipt.comment.take(280).ifBlank { null },
        )
        addFlatLocked(item)
        return item
    }

    /** NIP-XX: incoming daily Steak Offer (`kind: 8701`) addressed to us. */
    private fun mergeSteakLocked(event: Event): FlatNotifItem {
        val item = FlatNotifItem(
            id = "steak:${event.id}",
            type = NotifType.STEAK,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            tokenOffer = event,
        )
        addFlatLocked(item)
        return item
    }

    private fun mergeRepostLocked(event: Event, refId: String): FlatNotifItem {
        val key = "reactions:$refId"
        val existing = groupMap[key] as? NotifGroup.ReactionGroup
        val reposts = (existing?.repostPubkeys ?: emptyList()).toMutableList()
        val repostTimestamps = (existing?.repostTimestamps ?: emptyMap()).toMutableMap()
        if (event.pubkey !in reposts) {
            reposts.add(event.pubkey)
            repostTimestamps[event.pubkey] = event.createdAt
        }
        groupMap[key] = NotifGroup.ReactionGroup(
            groupId = key,
            referencedEventId = refId,
            reactions = existing?.reactions ?: emptyMap(),
            reactionTimestamps = existing?.reactionTimestamps ?: emptyMap(),
            repostPubkeys = reposts,
            repostTimestamps = repostTimestamps,
            latestTimestamp = maxOf(existing?.latestTimestamp ?: 0L, event.createdAt),
        )
        val item = FlatNotifItem(
            id = "repost:$refId:${event.pubkey}",
            type = NotifType.REPOST,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            referencedEventId = refId,
        )
        addFlatLocked(item)
        return item
    }

    private fun mergeReplyLocked(event: Event, replyTarget: String): FlatNotifItem {
        val key = "reply:${event.id}"
        groupMap[key] = NotifGroup.ReplyGroup(
            groupId = key,
            senderPubkey = event.pubkey,
            replyEventId = event.id,
            referencedEventId = replyTarget,
            latestTimestamp = event.createdAt,
        )
        val item = FlatNotifItem(
            id = key,
            type = NotifType.REPLY,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            referencedEventId = replyTarget,
            replyEventId = event.id,
            note = event,
        )
        addFlatLocked(item)
        return item
    }

    private fun mergeQuoteLocked(event: Event, quotedId: String): FlatNotifItem {
        val key = "quote:${event.id}"
        groupMap[key] = NotifGroup.QuoteGroup(
            groupId = key,
            senderPubkey = event.pubkey,
            quoteEventId = event.id,
            referencedEventId = quotedId,
            latestTimestamp = event.createdAt,
        )
        val item = FlatNotifItem(
            id = key,
            type = NotifType.QUOTE,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            referencedEventId = quotedId,
            quoteEventId = event.id,
            note = event,
        )
        addFlatLocked(item)
        return item
    }

    private fun mergeMentionLocked(event: Event): FlatNotifItem {
        val key = "mention:${event.id}"
        groupMap[key] = NotifGroup.MentionGroup(
            groupId = key,
            senderPubkey = event.pubkey,
            eventId = event.id,
            latestTimestamp = event.createdAt,
        )
        val item = FlatNotifItem(
            id = key,
            type = NotifType.MENTION,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            referencedEventId = event.id,
            note = event,
        )
        addFlatLocked(item)
        return item
    }


    private fun mergeVoteLocked(event: Event, pollId: String): FlatNotifItem {
        val key = "vote:${event.id}"
        groupMap[key] = NotifGroup.VoteGroup(
            groupId = key,
            senderPubkey = event.pubkey,
            voteEventId = event.id,
            referencedEventId = pollId,
            latestTimestamp = event.createdAt,
        )
        val item = FlatNotifItem(
            id = key,
            type = NotifType.VOTE,
            actorPubkey = event.pubkey,
            timestamp = event.createdAt,
            referencedEventId = pollId,
            voteOptionIds = Nip88.getResponseOptionIds(event),
        )
        addFlatLocked(item)
        return item
    }

    /** Insert or refresh a flat row (refresh keeps follows' timestamps fresh). */
    private fun addFlatLocked(item: FlatNotifItem) {
        val idx = flatItems.indexOfFirst { it.id == item.id }
        if (idx >= 0) flatItems[idx] = item else flatItems.add(item)
        flatItemIds.add(item.id)
        if (flatItemIds.size > 3000) {
            flatItemIds.clear()
            flatItemIds.addAll(flatItems.map { it.id })
        }
    }

    // ── Rebuild ───────────────────────────────────────────────────────────────

    private fun rebuild() {
        synchronized(lock) {
            val currentTime = now()
            val cutoff = currentTime - RECENT_WINDOW_SECONDS

            _groups.value = groupMap.values
                .sortedByDescending { it.latestTimestamp }
                .take(200)

            _flat.value = flatItems
                .sortedByDescending { it.timestamp }
                .distinctBy { it.id }
                .take(500)
            _recentItems.value = flatItems
                .filter { it.timestamp in cutoff..currentTime }
                .sortedByDescending { it.timestamp }
                .distinctBy { it.id }

            var replies = 0
            var reactions = 0
            var reposts = 0
            var mentions = 0
            var quotes = 0
            var votes = 0
            var zaps = 0
            for (group in groupMap.values) {
                if (group.latestTimestamp < cutoff) continue
                when (group) {
                    is NotifGroup.ReplyGroup -> replies++
                    is NotifGroup.MentionGroup -> mentions++
                    is NotifGroup.QuoteGroup -> quotes++
                    is NotifGroup.VoteGroup -> votes++
                    is NotifGroup.ReactionGroup -> {
                        reactions += group.reactions.values.sumOf { pks ->
                            pks.count { (group.reactionTimestamps[it] ?: 0L) >= cutoff }
                        }
                        reposts += group.repostPubkeys.count {
                            (group.repostTimestamps[it] ?: 0L) >= cutoff
                        }
                    }
                    else -> Unit
                }
            }
            // Zaps and steaks are one row per event (not grouped), so they are counted
            // straight off the flat list rather than through groupMap.
            zaps = flatItems.count {
                it.type == NotifType.ZAP && it.timestamp >= cutoff
            }
            val steaks = flatItems.count {
                it.type == NotifType.STEAK && it.timestamp >= cutoff
            }
            _summary.value = NotifSummary(
                replyCount = replies,
                reactionCount = reactions,
                repostCount = reposts,
                mentionCount = mentions,
                quoteCount = quotes,
                voteCount = votes,
                zapCount = zaps,
                steakCount = steaks,
            )
            _isLoading.value = false
        }
        val actors = _flat.value.map { it.actorPubkey }.distinct()
        fetchProfiles(actors)
        ensureReferencedNotes()
    }

    /** Rebuilds the group map from the flat list (used after cache restore). */
    private fun rebuildGroupsFromFlatLocked() {
        groupMap.clear()
        val reactionRefs = flatItems
            .filter { it.type == NotifType.REACTION || it.type == NotifType.REPOST }
            .filter { !it.referencedEventId.isNullOrBlank() }
            .groupBy { it.referencedEventId!! }
        for ((refId, items) in reactionRefs) {
            val reactions = mutableMapOf<String, MutableList<String>>()
            val rts = mutableMapOf<String, Long>()
            val reposts = mutableListOf<String>()
            val repTs = mutableMapOf<String, Long>()
            var latest = 0L
            for (it in items) {
                latest = maxOf(latest, it.timestamp)
                if (it.type == NotifType.REACTION) {
                    val emoji = it.emoji ?: "❤️"
                    reactions.getOrPut(emoji) { mutableListOf() }.add(it.actorPubkey)
                    rts[it.actorPubkey] = it.timestamp
                } else {
                    if (it.actorPubkey !in reposts) {
                        reposts.add(it.actorPubkey)
                        repTs[it.actorPubkey] = it.timestamp
                    }
                }
            }
            groupMap["reactions:$refId"] = NotifGroup.ReactionGroup(
                groupId = "reactions:$refId",
                referencedEventId = refId,
                reactions = reactions,
                reactionTimestamps = rts,
                repostPubkeys = reposts,
                repostTimestamps = repTs,
                latestTimestamp = latest,
            )
        }
        for (it in flatItems) {
            when (it.type) {
                NotifType.REPLY -> groupMap[it.id] = NotifGroup.ReplyGroup(
                    it.id, it.actorPubkey, it.replyEventId ?: it.id,
                    it.referencedEventId ?: "", it.timestamp,
                )
                NotifType.QUOTE -> groupMap[it.id] = NotifGroup.QuoteGroup(
                    it.id, it.actorPubkey, it.quoteEventId ?: it.id,
                    it.referencedEventId ?: "", it.timestamp,
                )
                NotifType.MENTION -> groupMap[it.id] = NotifGroup.MentionGroup(
                    it.id, it.actorPubkey, it.referencedEventId ?: it.id, it.timestamp,
                )
                NotifType.VOTE -> groupMap[it.id] = NotifGroup.VoteGroup(
                    it.id, it.actorPubkey, it.id, it.referencedEventId ?: "", it.timestamp,
                )
                else -> Unit
            }
        }
    }

    // ── Own-event tracking + e-tag subscription ───────────────────────────────

    private fun rememberOwnEvent(event: Event) {
        synchronized(lock) {
            myOwnEventIds[event.id] = event.createdAt
            pruneOwnEventIdsLocked()
        }
        ownRefResubJob?.cancel()
        ownRefResubJob = scope.launch {
            delay(1_500)
            resubscribeOwnRefs()
        }
    }

    private fun pruneOwnEventIdsLocked() {
        while (myOwnEventIds.size > 600) {
            val oldest = myOwnEventIds.keys.firstOrNull() ?: break
            myOwnEventIds.remove(oldest)
        }
    }

    private fun resubscribeOwnRefs() {
        val ids = synchronized(lock) { myOwnEventIds.keys.toList().takeLast(300) }
        ownRefSubId?.let { pool.unsubscribe(it) }
        ownRefSubId = null
        if (ids.isEmpty()) return
        val since = now() - RECENT_WINDOW_SECONDS
        ownRefSubId = pool.subscribe(
            listOf(
                // Ordinary reactions, reposts and NIP-10 replies reference
                // their target with lowercase #e.
                Filter(
                    eTags = ids,
                    kinds = listOf(
                        EventKind.TEXT_NOTE,
                        EventKind.COMMENT,
                        EventKind.REACTION,
                        EventKind.REPOST,
                        EventKind.GENERIC_REPOST,
                    ),
                    since = since,
                    limit = 100,
                ),
                // NIP-18 quote events often have #q but no #e or #p.
                Filter(qTags = ids, kinds = listOf(EventKind.TEXT_NOTE, EventKind.COMMENT),
                    since = since, limit = 100),
                // NIP-22 comments also carry the thread root in uppercase #E.
                Filter(
                    bigETags = ids,
                    kinds = listOf(EventKind.COMMENT),
                    since = since,
                    limit = 100,
                ),
            ),
            label = "notif-own-refs",
        )
    }

    // ── Referenced notes + profiles ───────────────────────────────────────────

    private fun ensureReferencedNotes() {
        val items = _flat.value
        val hintsById = LinkedHashMap<String, MutableList<String>>()
        val ids = mutableListOf<String>()
        for (item in items) {
            item.note?.let { note ->
                val extracted = RelayHintPolicy.extractReferencedEventHints(note)
                if (extracted.isNotEmpty()) {
                    RelayHintCache.putAll(extracted)
                    extracted.forEach { (id, hints) ->
                        if (hints.isNotEmpty()) {
                            hintsById.getOrPut(id) { mutableListOf() }.addAll(hints)
                        }
                    }
                }
            }
            val refId = item.referencedEventId
            if (!refId.isNullOrBlank()) {
                ids += refId
            }
        }
        if (ids.isEmpty()) return
        refLookup.requestIds(ids.distinct(), hintsById)
    }

    private fun fetchProfiles(pubkeys: List<String>) {
        profileRepository.requestProfiles(pubkeys)
    }

    private fun now(): Long = System.currentTimeMillis() / 1000
}
