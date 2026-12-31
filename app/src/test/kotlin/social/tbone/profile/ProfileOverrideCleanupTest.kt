package social.tbone.profile

import org.junit.Assert.assertEquals
import org.junit.Test
import social.tbone.account.AccountStartupStatus

class ProfileOverrideCleanupTest {
    @Test
    fun `unreadable account data never prunes private overrides`() {
        assertEquals(
            emptySet<String>(),
            overrideOwnersToPrune(
                AccountStartupStatus.UNREADABLE,
                storedOwners = setOf("removed", "active"),
                accountPubkeys = emptySet(),
            ),
        )
    }

    @Test
    fun `ready account list prunes only genuinely absent owners`() {
        assertEquals(
            setOf("removed"),
            overrideOwnersToPrune(
                AccountStartupStatus.READY,
                storedOwners = setOf("active", "hidden", "removed"),
                // Hidden accounts remain in the raw account list and are not absent.
                accountPubkeys = setOf("active", "hidden"),
            ),
        )
    }

    @Test
    fun `empty account state prunes overrides left by removed accounts`() {
        assertEquals(
            setOf("old"),
            overrideOwnersToPrune(
                AccountStartupStatus.EMPTY,
                storedOwners = setOf("old"),
                accountPubkeys = emptySet(),
            ),
        )
    }
}
