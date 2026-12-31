package social.tbone.profile

import social.tbone.account.AccountStartupStatus

/** Owners whose private overrides may be deleted after an account-list update. */
internal fun overrideOwnersToPrune(
    startupStatus: AccountStartupStatus,
    storedOwners: Set<String>,
    accountPubkeys: Set<String>,
): Set<String> = when (startupStatus) {
    // A decode/status failure is not evidence that an account was removed.
    AccountStartupStatus.UNREADABLE -> emptySet()
    AccountStartupStatus.EMPTY, AccountStartupStatus.READY -> storedOwners - accountPubkeys
}
