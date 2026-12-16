package social.tbone.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class HolidayThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance(); val y = b.luminance()
        return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
    }
    @Test fun allFiveStylesRoundTripAndUnknownDoesNotEnableTheme() {
        assertEquals(5, HolidayStyle.entries.size)
        HolidayStyle.entries.forEach { assertEquals(it, HolidayStyle.fromPref(it.name)) }
        assertNull(HolidayStyle.fromPref(null))
        assertNull(HolidayStyle.fromPref("future-or-corrupt"))
    }
    @Test fun freshInstallDoesNotEnableHolidayOrSnow() {
        val config = HolidayConfig()
        assertNull(config.style)
        assertFalse(config.snow)
        assertNull(config.promptedYear)
    }
    @Test fun normalAndSecondaryTextHaveReadableContrastAcrossBothSurfaces() {
        HolidayStyle.entries.forEach { style ->
            for (surface in listOf(style.page, style.card)) {
                assertTrue("${style.title} body", contrast(style.ink, surface) >= 4.5f)
                assertTrue("${style.title} secondary", contrast(style.secondaryInk, surface) >= 4.5f)
                assertTrue("${style.title} accent text", contrast(style.accent, surface) >= 4.5f)
            }
        }
    }
    @Test fun schemeKeepsErrorDistinctFromPrimaryAndMatchesVisibleTokens() {
        HolidayStyle.entries.forEach { style ->
            val scheme = style.scheme()
            assertEquals(style.page, scheme.background)
            assertEquals(style.card, scheme.surface)
            assertEquals(style.ink, scheme.onSurface)
            assertNotEquals(scheme.error, scheme.primary)
        }
    }
    @Test fun classicThemeBridgeCanSwitchBetweenAllFiveWithoutStaleTokens() {
        HolidayStyle.entries.forEach { style ->
            BonyColors.applyHoliday(style)
            assertEquals(style.page, BonyColors.Bg)
            assertEquals(style.card, BonyColors.Surface)
            assertEquals(style.ink, BonyColors.Text)
            assertEquals(style.accent, BonyColors.Accent)
            assertEquals(style.secondaryInk, BonyColors.TextMute)
        }
        BonyColors.applyMode(social.tbone.settings.ThemeMode.DARK)
        BonyColors.setAccent(null)
    }
    @Test fun motionRequiresForegroundAndRespectsBatteryAndSystemSettings() {
        assertTrue(holidayMotionEnabled(true, true, false, 1f))
        assertFalse(holidayMotionEnabled(false, true, false, 1f))
        assertFalse(holidayMotionEnabled(true, false, false, 1f))
        assertFalse(holidayMotionEnabled(true, true, true, 1f))
        assertFalse(holidayMotionEnabled(true, true, false, 0f))
        assertFalse(holidayMotionEnabled(true, true, false, Float.NaN))
    }
    @Test fun snowyIconHasSafeAliasAndBitmapPreviews() {
        val root = sequenceOf(java.io.File("src/main"), java.io.File("app/src/main")).first { it.isDirectory }
        val manifest = java.io.File(root, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains(".LauncherSnowy"))
        val icons = java.io.File(root, "kotlin/social/tbone/ui/settings/IconSettings.kt").readText()
        assertFalse(icons.contains("R.mipmap.icon_snowy_tbone"))
        assertTrue(icons.contains("R.drawable.icon_snowy_foreground"))
        listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi").forEach {
            assertTrue(java.io.File(root, "res/mipmap-$it/icon_snowy_tbone.png").isFile)
        }
    }
}
