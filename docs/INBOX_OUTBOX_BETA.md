# Experimental inbox/outbox discovery (read-only beta)

## Contract

- Settings → Relays → **Inbox / outbox discovery**. Default **off**, including upgrades.
- This beta only supplements the **visible Home following feed**. No recipient-inbox
  delivery, DM routing, WOT scoring, automatic relay-list publishing or account-list edits.
- Fetch already-published, signed kind-10002 events for the active profile and follows.
  Use latest timestamp / lowest ID tie-break. A newer empty list clears older choices.
- Keep read/write directions separate. Only followed authors' write/unmarked relays
  are queried for notes. Inbox destinations are not activated in this phase.
- Query all safe configured seed relays; allow up to fifteen seconds for discovery.
  All seed EOSEs are considered, not merely the first. No invented seeds for an empty
  personal list. The ordinary personal feed never waits for discovery.
- Select up to seven discovered outboxes by author coverage, deterministic ties.
  This is an optional discovery budget, **not a total personal-relay cap**.
- Each selected relay gets only its covered authors; verify signatures, author/kind
  and future timestamps locally. Use normal Home reply/content filtering and deduplication.
- Home shows live progress, coverage, connected outboxes and verified note counts.
  Last results remain account-scoped in memory after leaving Home. Relay settings has
  a read-only "Check existing published lists now" preview that opens no note subscriptions
  and closes its sockets after discovery. Cancel previews on navigation, account/transport
  changes or disabling. Refresh Home to rediscover lists. No background crawler or disk cache.

## Isolation and lifecycle

The dedicated `@OutboxReadPool` cannot send EVENT or AUTH, including through `send()`.
It is not handed to Compose, notifications, the signing coordinator or account storage.
It inherits the same startup/Tor transport gate as other pools. Remote URLs use existing
hint validation; direct DNS rejects private/local answers, including mixed public/private
answers. Tor never resolves onion names locally. Paid/auth-required outboxes are not signed
into or paid automatically. No metadata/list event is written as a side effect.

`collectLatest` and a session mutex serialize cleanup and restart. Leaving Home, hiding the
feed, changing account/follows/transport/settings or destroying the ViewModel cancels its
subscriptions and dedicated sockets. Callback guards reject stale-session results. Existing
personal reads remain active and don't wait for outbox discovery to settle.

## Default-list scope

17 personal URLs are seeded for **each newly added identity** without supplied preferences,
even on existing installs. Retain eight non-removed starters and add report candidates 1–9.
Omit Damus, Primal and Wellorder from `NEW_INSTALL_RELAYS` only. Do not rewrite
saved accounts or change the legacy `DEFAULT_RELAYS`, Global list, or published relay lists.
Consequently this does not claim to remove every Primal/Damus fallback contact in the app.
Primus remains subject to its operator's WOA/payment policy. No local WOT is introduced.
The unused `MAX_TOTAL_RELAYS = 8` constant and dormant selector are removed.

## Manual device checklist

1. Upgrade an existing beta: verify relay list unchanged, switch off, no discovery sockets.
2. Fresh install/account: 17 starters, requested nine present, three removed endpoints absent.
3. Enable and return Home: personal feed loads normally; refresh to rediscover lists.
4. Inspect diagnostics/logs: note discovery REQ/CLOSE only, never EVENT or AUTH.
5. Toggle off: extra sockets close; personal feed and posting remain unchanged.
6. Repeat while switching identities, follow lists, Home/Global/Clock/custom slots and Tor.
7. Check empty/missing/read-only lists, restricted outboxes and dead seeds; personal fallback works.
8. Check dark, high-contrast, Classic/Youniversal layouts and TalkBack switch accessibility.

Automated tests cover signed role parsing, latest/empty/tie behavior, unsafe destinations,
DNS rebinding, read-only wire traffic, all-seed EOSE handling, scoped authors, cancellation,
persisted opt-in and all 17 personal connections. Device/network quality is not inferred
from JVM test success; the manual checklist still needs an actual Android device.
