package social.tbone.ui.meadowmark

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.meadowmark.theme.MeadowmarkFonts
import dev.meadowmark.theme.MeadowmarkTheme
import dev.meadowmark.theme.MeadowmarkThemeState
import social.tbone.R
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.JetBrainsMono

/*
 * The adapter between the Meadowmark engine (dev.meadowmark.*, which knows
 * nothing about T-Bone) and the app. This package is the only place that
 * imports from both worlds.
 */

/** Nunito Sans (bundled variable font) — Meadowmark's reading face. */
val MeadowmarkContentFont: FontFamily = FontFamily(
    Font(R.font.nunito_sans_variable, weight = FontWeight.Light),
    Font(R.font.nunito_sans_variable, weight = FontWeight.Normal),
    Font(R.font.nunito_sans_variable, weight = FontWeight.Medium),
    Font(R.font.nunito_sans_variable, weight = FontWeight.SemiBold),
    Font(R.font.nunito_sans_variable, weight = FontWeight.Bold),
)

/** Reading face for content, JetBrains Mono for technical strings and the wordmark. */
val MeadowmarkAppFonts: MeadowmarkFonts = MeadowmarkFonts(
    content = MeadowmarkContentFont,
    technical = JetBrainsMono,
)

/**
 * Wraps the app in the Meadowmark engine and mirrors its palette into the
 * legacy `BonyColors` roles, so every screen that has not been given a
 * dedicated Meadowmark treatment yet still renders in Meadowmark colours.
 *
 * The mirror runs as a SideEffect (same frame), not a LaunchedEffect, so the
 * first Meadowmark frame never shows the previous engine's palette.
 */
@Composable
fun MeadowmarkHost(state: MeadowmarkThemeState, content: @Composable () -> Unit) {
    MeadowmarkTheme(state = state, fonts = MeadowmarkAppFonts) {
        val scheme = MaterialTheme.colorScheme
        SideEffect {
            // Generic Material-scheme → BonyColors mapping (it was written for
            // Youniversal, but it only reads standard M3 roles).
            BonyColors.applyYouniversal(scheme)
        }
        content()
    }
}
