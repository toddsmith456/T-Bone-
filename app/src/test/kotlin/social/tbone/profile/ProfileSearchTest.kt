package social.tbone.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import social.tbone.nostr.ProfileContent
import social.tbone.nostr.relay.RelayMessage
import java.util.concurrent.ConcurrentHashMap

class ProfileSearchTest {

    @Test
    fun compatibilityNormalizeHandlesMathematicalFontsFullwidthAndAccents() {
        assertEquals("alice", ProfileSearch.normalize("𝔄𝕝𝕚𝕔𝕖"))
        assertEquals("alice", ProfileSearch.normalize("Ａｌｉｃｅ"))
        assertEquals("jose", ProfileSearch.normalize("José"))
    }

    @Test
    fun matchesAcrossDisplayNameNameNip05AndAbout() {
        assertTrue(ProfileSearch.matches("alice", ProfileContent(displayName = "𝓐𝓵𝓲𝓬𝓮")))
        assertTrue(ProfileSearch.matches("alice", ProfileContent(name = "Ａｌｉｃｅ")))
        assertTrue(ProfileSearch.matches("example.com", ProfileContent(nip05 = "alice@example.com")))
        assertTrue(ProfileSearch.matches("photography", ProfileContent(about = "𝙿𝚑𝚘𝚝𝚘𝚐𝚛𝚊𝚙𝚑𝚢 and coffee")))
        assertFalse(ProfileSearch.matches("bob", ProfileContent(displayName = "𝓐𝓵𝓲𝓬𝓮")))
        assertFalse(ProfileSearch.matches(" ", ProfileContent(name = "Alice")))
    }

    @Test
    fun emojiAndSymbolAliasesRemainSearchableWithoutLosingDisplayText() {
        val profile = ProfileContent(displayName = "🔥Alice")
        assertTrue(ProfileSearch.matches("alice", profile))
        assertTrue(ProfileSearch.matches("🔥", profile))
        assertTrue(ProfileSearch.matches("🔥alice", profile))
        assertEquals("🔥Alice", profile.bestName)
        assertTrue(ProfileSearch.matchesNameOrAddress("alice", profile))
        assertFalse(ProfileSearch.matchesNameOrAddress("photography", ProfileContent(about = "photography")))
    }

    @Test
    fun relayQueriesArePlainBoundedAndStripRelayInstructions() {
        val variants = ProfileSearch.relayQueryVariants(
            "alice observer:be7bf5de068c1d842ed34a7c270507ec940f5ea51671cfd062a95e9d09420d0a include:spam",
        )
        assertEquals(listOf("alice"), variants)
        assertTrue(variants.size <= 3)
        assertFalse(variants.any { it.contains("observer:") || it.contains("include:") })

        val emojiVariants = ProfileSearch.relayQueryVariants("🔥Alice")
        assertTrue(emojiVariants.contains("🔥alice"))
        assertTrue(emojiVariants.contains("alice"))
        assertTrue(emojiVariants.size <= 3)
        assertFalse(emojiVariants.any { it.contains("𝐚") || it.contains("𝓪") })
    }

    @Test
    fun brainstormControlsAreOptInAndObserverMustBeAValidPubkey() {
        val observer = "be7bf5de068c1d842ed34a7c270507ec940f5ea51671cfd062a95e9d09420d0a"
        assertEquals("observer:$observer alice", ProfileSearch.brainstormFilterTerm("alice", observer))
        assertEquals("observer:$observer alice", ProfileSearch.brainstormFilterTerm("alice include:spam", observer))
        assertEquals("include:spam alice", ProfileSearch.brainstormFilterTerm("alice", observer, includeSpam = true))
        assertEquals(null, ProfileSearch.brainstormFilterTerm("alice", null))
        assertEquals(null, ProfileSearch.brainstormFilterTerm("alice", "not-a-pubkey"))
        assertEquals(null, ProfileSearch.brainstormFilterTerm(" ", observer))
        assertFalse(ProfileSearch.relayQueryVariants("alice include:spam observer:$observer").any {
            it.contains("include:") || it.contains("observer:")
        })
    }

    @Test
    fun rankingHappensBeforeLimitAndNewestVerifiedMetadataWins() {
        val exact = ProfileSearchCandidate("b", ProfileContent(name = "alice"), createdAt = 2)
        val substring = ProfileSearchCandidate("a", ProfileContent(name = "malice"), createdAt = 100)
        val oldExact = ProfileSearchCandidate("b", ProfileContent(name = "alice"), createdAt = 1)
        val ranked = ProfileSearch.rank(
            "alice",
            listOf(substring, oldExact, exact),
            followed = setOf("a"),
            limit = 1,
        )
        assertEquals(listOf("b"), ranked.map { it.pubkey })
        assertEquals(2L, ranked.single().createdAt)

        val renamed = ProfileSearchCandidate("b", ProfileContent(name = "bob"), createdAt = 3)
        val afterRename = ProfileSearch.rank("alice", listOf(oldExact, renamed, substring))
        assertFalse(afterRename.any { it.pubkey == "b" })
    }

    @Test
    fun rawAndEffectiveProfilesBothMatchWithoutChangingDisplayIdentity() {
        val raw = ProfileContent(name = "Alice")
        val effective = ProfileContent(name = "Local nickname")
        val candidate = ProfileSearchCandidate(
            pubkey = "b",
            profile = effective,
            rawProfile = raw,
            createdAt = 4,
        )
        assertTrue(ProfileSearch.matchesCandidate("alice", candidate))
        assertTrue(ProfileSearch.matchesCandidate("alice", candidate, strict = true))
        assertTrue(ProfileSearch.matchesCandidate("local", candidate, strict = true))
        assertFalse(ProfileSearch.matchesCandidate("photography", candidate, strict = true))
        val ranked = ProfileSearch.rank("alice", listOf(candidate))
        assertEquals(listOf("b"), ranked.map { it.pubkey })
        assertEquals("Local nickname", ranked.single().profile.bestName)
        assertEquals("Alice", ranked.single().rawProfile?.bestName)
    }

    @Test
    fun relatedResultsAreBrainstormOnlyAndNeverStrictMatches() {
        val literal = ProfileSearchCandidate("literal", ProfileContent(name = "Alice"))
        val semantic = ProfileSearchCandidate("semantic", ProfileContent(name = "Bob", about = "photography"))
        assertFalse(ProfileSearch.isRelatedResult("alice", literal, brainstormResult = true))
        assertTrue(ProfileSearch.isRelatedResult("alice", semantic, brainstormResult = true))
        assertFalse(ProfileSearch.isRelatedResult("alice", semantic, brainstormResult = false))
        assertFalse(ProfileSearch.isRelatedResult("alice", semantic, strict = true, brainstormResult = true))
        assertFalse(ProfileSearch.isRelatedResult("alice", semantic, includeRelated = false, brainstormResult = true))
        assertTrue(ProfileSearch.matchesCandidate("alice", literal, strict = true))
        assertFalse(ProfileSearch.matchesCandidate("alice", semantic, strict = true))
    }

    @Test
    fun relayControlMessagesWithoutSubscriptionIdsAreIgnoredSafely() {
        val subscriptions = ConcurrentHashMap<String, String>()
        assertEquals(null, trackedSubscriptionId(subscriptions, RelayMessage.Notice("notice")))
        assertEquals(null, trackedSubscriptionId(subscriptions, RelayMessage.Auth("challenge")))
        assertEquals(null, trackedSubscriptionId(subscriptions, RelayMessage.Unknown("unknown")))
        assertEquals(null, trackedSubscriptionId(subscriptions, RelayMessage.Connected))

        subscriptions["search-sub"] = "wss://relay.example"
        assertEquals(
            "search-sub",
            trackedSubscriptionId(subscriptions, RelayMessage.EndOfStoredEvents("search-sub")),
        )
        assertEquals(
            null,
            trackedSubscriptionId(subscriptions, RelayMessage.EndOfStoredEvents("other-sub")),
        )
    }

    @Test
    fun followsAndMutesAreTieBreakersNotReplacementForMatchQuality() {
        val followed = ProfileSearchCandidate("a", ProfileContent(name = "alice smith"), createdAt = 1)
        val other = ProfileSearchCandidate("b", ProfileContent(name = "alice smith"), createdAt = 1)
        val ranked = ProfileSearch.rank("alice", listOf(other, followed), followed = setOf("a"), muted = setOf("b"), limit = 2)
        assertEquals(listOf("a", "b"), ranked.map { it.pubkey })
    }
}
