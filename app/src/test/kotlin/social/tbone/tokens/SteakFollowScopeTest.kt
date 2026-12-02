package social.tbone.tokens

import org.junit.Assert.*
import org.junit.Test
import social.tbone.account.Account
import social.tbone.account.FollowEntry
import social.tbone.account.SignerType
import social.tbone.lists.ListEntry
import social.tbone.lists.LocalListState

class SteakFollowScopeTest {
    private val account = Account("me", signerType = SignerType.AMBER, follows = listOf("relay-follow"), followEntries = listOf(FollowEntry("entry-follow")))
    @Test fun offlineFollowsReplaceRelayFollowsAndIncludeSelf() {
        assertEquals(setOf("me", "local-follow"), effectiveSteakFollows(account, LocalListState(enabled = true, entries = listOf(ListEntry("local-follow")))))
    }
    @Test fun explicitEmptyOfflineListShowsSelfOnly() {
        assertEquals(setOf("me"), effectiveSteakFollows(account, LocalListState(enabled = true)))
    }
    @Test fun onlineIncludesCachedEntriesAndKeysWithoutDuplicates() {
        assertEquals(setOf("me", "relay-follow", "entry-follow"), effectiveSteakFollows(account, LocalListState()))
    }
    @Test fun togglingModesChangesScopeImmediatelyWithoutDatabaseChanges() {
        val offline = LocalListState(enabled = true, entries = listOf(ListEntry("local")))
        assertFalse("relay-follow" in effectiveSteakFollows(account, offline))
        assertTrue("relay-follow" in effectiveSteakFollows(account, offline.copy(enabled = false)))
    }
}
