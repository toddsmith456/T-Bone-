package social.tbone

/**
 * Central home for magic numbers and configuration constants.
 * One place to tune behaviour without grepping the whole codebase.
 */
object Tunables {

    // ── Feed ──────────────────────────────────────────────────────────────────

    /** Maximum events kept in the home/global feed list. */
    const val MAX_FEED_EVENTS = 300

    /** Maximum poll choices offered by the composer. */
    const val MAX_POLL_OPTIONS = 30

    /** Maximum size of a kind-6 repost content field before parsing is skipped. */
    const val MAX_REPOST_CONTENT_BYTES = 64 * 1024

    // ── Relay selection ───────────────────────────────────────────────────────

    /**
     * Starter snapshot for each newly added account without supplied relay
     * preferences. Existing accounts are never reseeded; legacy empty accounts
     * retain [DEFAULT_RELAYS], and intentionally empty lists remain empty.
     */
    val NEW_INSTALL_RELAYS = listOf(
        "wss://hotrightnow.nostr1.com",
        "wss://atlas.nostr.land",
        "wss://nostr.computingcache.com",
        "wss://nostr-02.yakihonne.com",
        "wss://relay.ditto.pub",
        "wss://nostr.bitcoiner.social",
        "wss://purplepag.es",
        "wss://relay.nostr.net",
        "wss://primus.nostr1.com",
        "wss://nos.lol",
        "wss://relay.coinos.io",
        "wss://offchain.pub",
        "wss://purplerelay.com",
        "wss://relay.snort.social",
        "wss://relay.satlantis.io",
        "wss://relay.nostr.wirednet.jp",
        "wss://nostr.mom",
    )

    /** Legacy fallback relays used when an existing account has no relay list. */
    val DEFAULT_RELAYS = listOf(
        "wss://relay.damus.io",
        "wss://relay.primal.net",
        "wss://nos.lol",
        "wss://relay.nostr.band",
    )

    /**
     * Built-in Fediverse bridge relays (Ditto / Mostr).
     *
     * Note: `wss://relay.mostr.pub` now HTTP-301 redirects to `https://relay.ditto.pub/`
     * (which OkHttp WebSocket does not follow) and `wss://ditto.pub/relay` serves HTML,
     * so `wss://relay.ditto.pub` is the canonical live WebSocket endpoint for both
     * Ditto and Mostr bridged notes.
     *
     * Used for read-only fallback lookups when enabled in Relay Settings,
     * and offered as a one-tap preset to add to the user's personal relay list.
     */
    val FEDIVERSE_BRIDGE_RELAYS = listOf(
        "wss://relay.ditto.pub",
    )

    /**
     * Relays that store only profile/relay-list metadata (kinds 0 / 10002),
     * never kind-1 notes. Their fast empty EOSE must never prematurely finish
     * a note or quote lookup while general relays are still answering.
     */
    val METADATA_ONLY_RELAYS = setOf(
        "wss://purplepag.es",
    )

    /** NIP-50 search relay. */
    const val SEARCH_RELAY = "wss://relay.nostr.band"

    /** Search-only Brainstorm overlay; never added to personal relay lists. */
    const val BRAINSTORM_SEARCH_RELAY = "wss://search.brainstorm.world"
    const val BRAINSTORM_HOUSE_OBSERVER = "be7bf5de068c1d842ed34a7c270507ec940f5ea51671cfd062a95e9d09420d0a"

    // ── Tor / proxy ───────────────────────────────────────────────────────────

    /** Orbot HTTP CONNECT proxy port — preferred (no DNS leak). */
    const val TOR_HTTP_PROXY_PORT = 8118

    /** Orbot SOCKS proxy ports to probe when the HTTP proxy is unavailable. */
    val TOR_SOCKS_PORTS = listOf(9050, 9150)

    // ── Reconnect back-off & cooldown ─────────────────────────────────────────

    /** Initial reconnect delay after a relay disconnects. */
    const val RECONNECT_DELAY_MS = 5_000L

    /** Maximum reconnect delay (exponential back-off ceiling). */
    const val MAX_RECONNECT_DELAY_MS = 60_000L

    /** Minimum time a relay must stay connected before its failure history resets. */
    const val RELAY_HEALTHY_SESSION_MS = 10_000L

    /** Sliding window used to detect rapid repeated relay failures. */
    const val RELAY_FAILURE_WINDOW_MS = 60_000L

    /** Rapid failures within [RELAY_FAILURE_WINDOW_MS] that trigger cooldown. */
    const val RELAY_FAILURE_THRESHOLD = 5

    /** Cooldown pause for persistently broken/flaky relays before retrying. */
    const val RELAY_COOLDOWN_MS = 5 * 60_000L

    // ── UI coalescing & batched persistence ───────────────────────────────────

    /** Settle window for batching rapid repository StateFlow updates (ms). */
    const val UI_BATCH_WINDOW_MS = 50L

    /** Write-behind settle window for coalescing Room event/profile upserts (ms). */
    const val DB_WRITE_BATCH_MS = 250L

    /** Maximum queued Room writes before flushing immediately. */
    const val DB_WRITE_BATCH_MAX = 100

    /** Buffer size for RelayPool's multiplexed message SharedFlow. */
    const val RELAY_POOL_BUFFER_CAPACITY = 2_048

    /** Buffer size for each RelayConnection's inbound WebSocket channel. */
    const val RELAY_SOCKET_BUFFER_CAPACITY = 512

    /** Maximum (subscriptionId:eventId) pairs tracked for unscoped cross-relay dedup. */
    const val RELAY_DEDUP_CACHE_SIZE = 16_384

    /** Hard cap for temporary lookup/search relays; personal relays are separate. */
    const val MAX_EPHEMERAL_RELAYS = 15

    // ── Batched metadata & combined engagement subscriptions (Option 5) ───────

    /** Debounce window to coalesce scattered kind-0 profile requests into one REQ (ms). */
    const val METADATA_BATCH_WINDOW_MS = 100L

    /** Maximum author pubkeys per batched kind-0 metadata REQ filter. */
    const val METADATA_BATCH_MAX = 100

    /** Cooldown before re-requesting a pubkey whose kind-0 has not arrived yet (ms). */
    const val METADATA_RETRY_COOLDOWN_MS = 60_000L

    /** Max wait for relays to EOSE a batched kind-0 metadata subscription (ms). */
    const val METADATA_EOSE_TIMEOUT_MS = 8_000L

    /** Debounce window to coalesce engagement (reactions + replies + poll votes) into one REQ (ms). */
    const val ENGAGEMENT_BATCH_WINDOW_MS = 100L

    /** Maximum event IDs per filter chunk in a combined engagement REQ. */
    const val ENGAGEMENT_BATCH_MAX = 40

    // ── Subscription timeouts ─────────────────────────────────────────────────

    /** EOSE timeout for the NIP-50 search subscription. */
    const val SEARCH_EOSE_TIMEOUT_MS = 10_000L

    /** EOSE timeout for historical reaction subscriptions. */
    const val REACTION_EOSE_TIMEOUT_MS = 30_000L

    // ── Caches ────────────────────────────────────────────────────────────────

    /** Maximum verified event IDs kept in VerifiedEventCache. */
    const val VERIFIED_EVENT_CACHE_SIZE = 10_000

    /** Maximum profile entries kept in ProfileRepository's in-memory cache. */
    const val PROFILE_CACHE_SIZE = 1_000

    /** Maximum reaction entries (by event ID) kept in ReactionsRepository. */
    const val REACTION_CACHE_SIZE = 5_000

    /** Maximum cached Nostr events retained in Room on startup hygiene. */
    const val MAX_CACHED_EVENTS = 2_000

    /** Maximum cached Nostr profiles retained in Room on startup hygiene. */
    const val MAX_CACHED_PROFILES = 2_000
}
