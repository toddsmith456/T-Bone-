package social.tbone.nostr.relay

import social.tbone.Tunables

/** Brainstorm is search-only and must never trigger NIP-42 signing by itself. */
internal fun isBrainstormSearchRelay(relayUrl: String): Boolean =
    RelayPool.normalize(relayUrl) == RelayPool.normalize(Tunables.BRAINSTORM_SEARCH_RELAY)
