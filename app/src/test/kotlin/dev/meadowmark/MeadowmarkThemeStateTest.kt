package dev.meadowmark

import android.content.Context
import org.robolectric.RuntimeEnvironment
import dev.meadowmark.theme.MeadowmarkThemeState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MeadowmarkThemeStateTest {
    @Test
    fun reduceTransparencyDefaultsOffAndPersists() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences(MeadowmarkThemeState.PREFS, Context.MODE_PRIVATE)
        val hadValue = prefs.contains("reduce_transparency")
        val oldValue = prefs.getBoolean("reduce_transparency", false)
        prefs.edit().remove("reduce_transparency").commit()

        try {
            val state = MeadowmarkThemeState(context)
            assertFalse(state.reduceTransparency)

            state.updateReduceTransparency(true)
            assertTrue(state.reduceTransparency)
            assertTrue(MeadowmarkThemeState(context).reduceTransparency)

            state.updateReduceTransparency(false)
            assertFalse(MeadowmarkThemeState(context).reduceTransparency)
        } finally {
            if (hadValue) prefs.edit().putBoolean("reduce_transparency", oldValue).commit()
            else prefs.edit().remove("reduce_transparency").commit()
        }
    }
}
