package social.tbone.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonalThemeScheduleTest {
    @Test fun meadowmarkUnlocksOnLocalNewYearsDay2027() {
        assertFalse(SeasonalThemeSchedule.isMeadowmarkVisible(LocalDate.of(2026, 12, 31), null))
        assertTrue(SeasonalThemeSchedule.isMeadowmarkVisible(LocalDate.of(2027, 1, 1), null))
        assertTrue(SeasonalThemeSchedule.isMeadowmarkVisible(LocalDate.of(2026, 12, 1),
            social.tbone.nostr.Nip19.npubToHex(SeasonalThemeSchedule.MEADOWMARK_ALLOWLIST_NPUB)))
    }

    @Test fun allowlistIsAccountSpecific() {
        assertFalse(SeasonalThemeSchedule.isMeadowmarkVisible(LocalDate.of(2026, 12, 1), null))
        assertFalse(SeasonalThemeSchedule.isMeadowmarkVisible(LocalDate.of(2026, 12, 1), "00".repeat(32)))
        assertTrue(SeasonalThemeSchedule.isAllowlisted(
            social.tbone.nostr.Nip19.npubToHex(SeasonalThemeSchedule.MEADOWMARK_ALLOWLIST_NPUB)))
    }

    @Test fun christmasSeasonOpensHalloweenAndClosesNewYearsMidnight() {
        assertFalse(SeasonalThemeSchedule.isChristmasVisible(LocalDate.of(2026, 10, 30)))
        assertTrue(SeasonalThemeSchedule.isChristmasVisible(LocalDate.of(2026, 10, 31)))
        assertTrue(SeasonalThemeSchedule.isChristmasVisible(LocalDate.of(2026, 12, 31)))
        assertFalse(SeasonalThemeSchedule.isChristmasVisible(LocalDate.of(2027, 1, 1)))
        assertFalse(SeasonalThemeSchedule.isChristmasVisible(LocalDate.of(2027, 10, 30)))
        assertTrue(SeasonalThemeSchedule.isChristmasVisible(LocalDate.of(2027, 10, 31)))
    }

    @Test fun christmasPromptYearIsSeasonStartYear() {
        assertEquals(2026, SeasonalThemeSchedule.christmasSeasonYear(LocalDate.of(2026, 12, 24)))
        assertEquals(null, SeasonalThemeSchedule.christmasSeasonYear(LocalDate.of(2027, 1, 1)))
    }
}
