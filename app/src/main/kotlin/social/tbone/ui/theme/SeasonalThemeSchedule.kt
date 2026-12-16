package social.tbone.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.LocalDate

/** Annual visibility rules are evaluated against the device's local calendar date. */
internal object SeasonalThemeSchedule {
    val meadowmarkUnlockDate: LocalDate = LocalDate.of(2027, 1, 1)
    const val MEADOWMARK_ALLOWLIST_NPUB = "npub13c0ralhk2zdealz98kp4jz2qkmn92uc86k9cn40hpa8c237vdcyszpe8s8"

    fun isMeadowmarkVisible(date: LocalDate, activePubkeyHex: String?): Boolean =
        date >= meadowmarkUnlockDate || isAllowlisted(activePubkeyHex)

    fun isAllowlisted(activePubkeyHex: String?): Boolean {
        val allowlistedHex = runCatching {
            social.tbone.nostr.Nip19.npubToHex(MEADOWMARK_ALLOWLIST_NPUB)
        }.getOrNull() ?: return false
        return activePubkeyHex?.equals(allowlistedHex, ignoreCase = true) == true
    }

    /** Visible from local midnight on Oct 31 through Dec 31; hidden from Jan 1 midnight. */
    fun isChristmasVisible(date: LocalDate): Boolean = when (date.monthValue) {
        10 -> date.dayOfMonth >= 31
        11, 12 -> true
        else -> false
    }

    /** The year in which the current Halloween-to-New-Year season began. */
    fun christmasSeasonYear(date: LocalDate): Int? =
        if (!isChristmasVisible(date)) null else date.year
}

internal data class SeasonalThemeAccess(val localDate: LocalDate, val meadowmarkVisible: Boolean)

internal val LocalSeasonalThemeAccess = staticCompositionLocalOf {
    SeasonalThemeAccess(LocalDate.now(), meadowmarkVisible = false)
}
