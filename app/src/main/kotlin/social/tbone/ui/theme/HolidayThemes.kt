package social.tbone.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** A reversible local overlay; never writes the user's base theme, accent or geometry. */
enum class HolidayStyle(val title: String, val description: String, val dark: Boolean,
    val page: Color, val card: Color, val ink: Color, val accent: Color, val ornament: Color,
) {
    EVERGREEN("Evergreen Terminal", "Pine black · ivory · gold · square lights", true, Color(0xFF09120F), Color(0xFF102019), Color(0xFFF2EBDD), Color(0xFF96D6A5), Color(0xFFD9B66F)),
    CANDLELIT("Candlelit Christmas", "Warm cream · evergreen · holly", false, Color(0xFFF6EFDF), Color(0xFFFFFBF2), Color(0xFF252B24), Color(0xFF215B42), Color(0xFFA73342)),
    RETRO("Retro Christmas", "Pixel ornaments · square lights · coral", true, Color(0xFF101018), Color(0xFF1A1A27), Color(0xFFF4EFE3), Color(0xFF9DE2A2), Color(0xFFEF8E86)),
    SILENT_NIGHT("Silent Night", "Midnight blue · icy silver · stars", true, Color(0xFF0B1424), Color(0xFF152238), Color(0xFFECF2FC), Color(0xFFA9D4F5), Color(0xFFBAC7DE)),
    NORDIC("Nordic Knit", "Cream wool · cranberry · spruce stitches", false, Color(0xFFF3EBDD), Color(0xFFFFFAF1), Color(0xFF2D2725), Color(0xFF8C2838), Color(0xFF315B49));

    val secondaryInk: Color get() = if (dark) Color(0xFFB8C5BC) else Color(0xFF535B50)
    fun scheme(): ColorScheme {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        return base.copy(background = page, surface = card, surfaceVariant = card,
            surfaceContainerLowest = page, surfaceContainerLow = card, surfaceContainer = card,
            surfaceContainerHigh = card, surfaceContainerHighest = card,
            onBackground = ink, onSurface = ink, onSurfaceVariant = secondaryInk,
            primary = accent, onPrimary = page, primaryContainer = card, onPrimaryContainer = ink,
            secondary = accent, onSecondary = page, secondaryContainer = card, onSecondaryContainer = ink,
            tertiary = if (dark) Color(0xFFE8BD78) else Color(0xFF79551C),
            outline = secondaryInk, outlineVariant = if (dark) Color(0xFF425648) else Color(0xFFB1AD9F),
            error = if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A))
    }
    companion object { fun fromPref(value: String?): HolidayStyle? = entries.firstOrNull { it.name == value } }
}

data class HolidayConfig(val style: HolidayStyle? = null, val motion: Boolean = true,
    val snow: Boolean = false, val celebrations: Boolean = true, val promptedYear: Int? = null)

val LocalHolidayStyle = staticCompositionLocalOf<HolidayStyle?> { null }

@Singleton
class HolidaySettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("christmas_theme_v1", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(HolidayConfig(HolidayStyle.fromPref(prefs.getString("style", null)),
        prefs.getBoolean("motion", true), prefs.getBoolean("snow", false), prefs.getBoolean("celebrations", true),
        prefs.getInt("prompted_year", 0).takeIf { it > 0 }))
    val config = mutable.asStateFlow()
    @Synchronized fun select(style: HolidayStyle?) { prefs.edit().putString("style", style?.name).apply(); mutable.value = mutable.value.copy(style = style) }
    @Synchronized fun motion(on: Boolean) { prefs.edit().putBoolean("motion", on).apply(); mutable.value = mutable.value.copy(motion = on) }
    @Synchronized fun snow(on: Boolean) { prefs.edit().putBoolean("snow", on).apply(); mutable.value = mutable.value.copy(snow = on) }
    @Synchronized fun celebrations(on: Boolean) { prefs.edit().putBoolean("celebrations", on).apply(); mutable.value = mutable.value.copy(celebrations = on) }
    /** One prompt per annual Halloween season; dismissal is remembered too. */
    @Synchronized fun markPrompted(year: Int) {
        prefs.edit().putInt("prompted_year", year).apply()
        mutable.value = mutable.value.copy(promptedYear = year)
    }
}

/** One process-local signal after a successful claim; it never changes token state. */
object HolidayCelebrations {
    private val mutable = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events = mutable.asSharedFlow()
    fun acceptedSteak() { mutable.tryEmit(Unit) }
}
