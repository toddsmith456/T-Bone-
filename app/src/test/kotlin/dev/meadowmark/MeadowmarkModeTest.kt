package dev.meadowmark

import androidx.compose.animation.core.TweenSpec
import dev.meadowmark.theme.MeadowmarkMode
import dev.meadowmark.theme.MeadowmarkMotion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeadowmarkModeTest {
    @Test fun dayAndNightOverrideTheSystem() {
        assertFalse(MeadowmarkMode.DAY.resolveNight(systemDark = true))
        assertTrue(MeadowmarkMode.NIGHT.resolveNight(systemDark = false))
    }

    @Test fun systemModeTracksBothSystemAppearances() {
        assertFalse(MeadowmarkMode.SYSTEM.resolveNight(systemDark = false))
        assertTrue(MeadowmarkMode.SYSTEM.resolveNight(systemDark = true))
    }

    @Test fun skyTransitionIsExactlyNineHundredMilliseconds() {
        val spec = MeadowmarkMotion.sky<Float>()
        assertTrue(spec is TweenSpec<*>)
        assertTrue((spec as TweenSpec<Float>).durationMillis == 900)
    }
}
