// SPDX-License-Identifier: MIT
package dev.meadowmark.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Time of day. [SYSTEM] follows the device's dark-theme setting. */
public enum class MeadowmarkMode(public val label: String) {
    DAY("Day"),
    NIGHT("Night"),
    SYSTEM("System"),
    ;

    public fun resolveNight(systemDark: Boolean): Boolean = when (this) {
        DAY -> false
        NIGHT -> true
        SYSTEM -> systemDark
    }
}

/** How much ambient life the landscape shows. */
public enum class MeadowmarkAmbient(public val label: String) {
    OFF("Off"),
    SPARSE("Sparse"),
    BALANCED("Balanced"),
    LUSH("Lush"),
}

/**
 * Meadowmark's own persisted settings — completely separate from every other
 * theme engine's storage.
 *
 * Backed by SharedPreferences rather than DataStore on purpose: the values are
 * read synchronously in the constructor, so the very first frame is already
 * drawn in the right palette (no flash from a default palette while an async
 * store loads). Each value is mirrored into snapshot state, so a change
 * recomposes exactly the readers of that value.
 */
@Stable
public class MeadowmarkThemeState(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    public var mode: MeadowmarkMode by mutableStateOf(readEnum(KEY_MODE, MeadowmarkMode.SYSTEM))
        private set

    public var ambient: MeadowmarkAmbient by mutableStateOf(readEnum(KEY_AMBIENT, MeadowmarkAmbient.BALANCED))
        private set

    /** User's Reduce motion switch. The system animator scale is honoured separately. */
    public var reduceMotion: Boolean by mutableStateOf(prefs.getBoolean(KEY_REDUCE_MOTION, false))
        private set

    public var accent: MeadowmarkAccent by mutableStateOf(MeadowmarkAccent.fromKey(prefs.getString(KEY_ACCENT, null)))
        private set

    public fun updateMode(value: MeadowmarkMode) {
        mode = value
        prefs.edit().putString(KEY_MODE, value.name).apply()
    }

    public fun updateAmbient(value: MeadowmarkAmbient) {
        ambient = value
        prefs.edit().putString(KEY_AMBIENT, value.name).apply()
    }

    public fun updateReduceMotion(value: Boolean) {
        reduceMotion = value
        prefs.edit().putBoolean(KEY_REDUCE_MOTION, value).apply()
    }

    public fun updateAccent(value: MeadowmarkAccent) {
        accent = value
        prefs.edit().putString(KEY_ACCENT, value.name).apply()
    }

    private inline fun <reified E : Enum<E>> readEnum(key: String, default: E): E {
        val name = prefs.getString(key, null) ?: return default
        return enumValues<E>().firstOrNull { it.name == name } ?: default
    }

    public companion object {
        public const val PREFS: String = "meadowmark_prefs"
        private const val KEY_MODE = "mode"
        private const val KEY_AMBIENT = "ambient"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_ACCENT = "accent"
    }
}
