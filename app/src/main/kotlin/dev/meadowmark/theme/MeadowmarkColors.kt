// SPDX-License-Identifier: MIT
package dev.meadowmark.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The complete Meadowmark palette for one time of day.
 *
 * Every Meadowmark surface reads from this one object, so day ↔ night is a
 * single interpolation ([lerp]) rather than dozens of independently animated
 * colours. Roles are grouped by where they live in the landscape:
 *
 *  - **Sky / meadow** — the feed scene (top half sky, bottom half meadow).
 *  - **Cloud / stone** — note surfaces above and below the horizon.
 *  - **Ink** — text. One ink family is used on cloud, stone and birch alike,
 *    so text never changes colour as a note crosses the horizon.
 *  - **Birch & ivy / brass** — the material of Settings and the Toolbox.
 *  - **Page / surface / rule** — neutral interface roles for every other screen.
 *
 * Contrast targets (verified by `MeadowmarkPaletteTest`): note ink ≥ 7:1 on
 * cloud and stone; interface text ≥ 7:1 and muted text ≥ 4.5:1 on page and
 * surface; accent ≥ 4.5:1 on page and surface — in both day and night.
 */
@Immutable
public class MeadowmarkColors(
    // sky & meadow
    public val skyHigh: Color,
    public val skyLow: Color,
    public val horizonHaze: Color,
    public val meadowLight: Color,
    public val meadowMid: Color,
    public val meadowDeep: Color,
    public val sun: Color,
    // note surfaces
    public val cloud: Color,
    public val cloudShade: Color,
    public val stone: Color,
    public val stoneMid: Color,
    public val stoneDeep: Color,
    public val moss: Color,
    public val lichen: Color,
    // ink
    public val ink: Color,
    public val inkDim: Color,
    public val inkMute: Color,
    // accent
    public val accent: Color,
    public val onAccent: Color,
    public val accentContainer: Color,
    // materials
    public val birch: Color,
    public val birchShade: Color,
    public val bark: Color,
    public val ivy: Color,
    public val brass: Color,
    public val dew: Color,
    // interface neutrals
    public val page: Color,
    public val surface: Color,
    public val surfaceAlt: Color,
    public val surfaceHigh: Color,
    public val rule: Color,
    public val ruleStrong: Color,
    /** Interface text on page/surface (light at night, unlike [ink], which sits on cloud/stone). */
    public val text: Color,
    public val textDim: Color,
    public val textMute: Color,
    // semantic
    public val danger: Color,
    public val warn: Color,
    public val link: Color,
    /** 0 = full day, 1 = full night. Intermediate only while transitioning. */
    public val night: Float,
) {
    public val isNight: Boolean get() = night >= 0.5f

    /** Returns a copy with a different accent family (the user's swatch choice). */
    public fun withAccent(base: Color): MeadowmarkColors {
        // Night lifts the swatch toward moonlight so it stays legible on indigo.
        val a = if (night <= 0f) base else lerp(base, Color.White, 0.38f * night)
        val container = lerp(a, if (night >= 0.5f) Color.Black else Color.White, 0.82f)
        return copy(accent = a, accentContainer = container, link = a)
    }

    internal fun copy(
        accent: Color = this.accent,
        accentContainer: Color = this.accentContainer,
        link: Color = this.link,
    ): MeadowmarkColors = MeadowmarkColors(
        skyHigh, skyLow, horizonHaze, meadowLight, meadowMid, meadowDeep, sun,
        cloud, cloudShade, stone, stoneMid, stoneDeep, moss, lichen,
        ink, inkDim, inkMute,
        accent, onAccent, accentContainer,
        birch, birchShade, bark, ivy, brass, dew,
        page, surface, surfaceAlt, surfaceHigh, rule, ruleStrong,
        text, textDim, textMute,
        danger, warn, link, night,
    )

    public companion object {
        /** Morning Azure day. */
        public val Day: MeadowmarkColors = MeadowmarkColors(
            skyHigh = Color(0xFF6FBDF2),
            skyLow = Color(0xFFCFEAFB),
            horizonHaze = Color(0xFFEAF6E2),
            meadowLight = Color(0xFF9CCB5A),
            meadowMid = Color(0xFF6FB03C),
            meadowDeep = Color(0xFF4C8A2A),
            sun = Color(0xFFFFE9A8),
            cloud = Color(0xFFFFFFFF),
            cloudShade = Color(0xFFE3EEF9),
            stone = Color(0xFFC9C2B3),
            stoneMid = Color(0xFFA79F8E),
            stoneDeep = Color(0xFF7A7263),
            moss = Color(0xFF6FA34B),
            lichen = Color(0xFFC9D6A3),
            ink = Color(0xFF1F2B1B),
            inkDim = Color(0xFF3E4C38),
            inkMute = Color(0xFF44523E),
            accent = Color(0xFF287A3A),
            onAccent = Color(0xFFFFFFFF),
            accentContainer = Color(0xFFDDF1DF),
            birch = Color(0xFFF1EADC),
            birchShade = Color(0xFFE2D6C0),
            bark = Color(0xFF5D432E),
            ivy = Color(0xFF4F8E3A),
            brass = Color(0xFFB7862F),
            dew = Color(0xFF7FC4EE),
            page = Color(0xFFEDF4F7),
            surface = Color(0xFFFFFFFF),
            surfaceAlt = Color(0xFFE2ECF0),
            surfaceHigh = Color(0xFFD7E3E8),
            rule = Color(0xFFD0DDE3),
            ruleStrong = Color(0xFFAFC1C9),
            text = Color(0xFF1F2B1B),
            textDim = Color(0xFF3E4C38),
            textMute = Color(0xFF5E6B58),
            danger = Color(0xFFB83A2A),
            warn = Color(0xFFA35F12),
            link = Color(0xFF287A3A),
            night = 0f,
        )

        /** Spring Night. */
        public val Night: MeadowmarkColors = MeadowmarkColors(
            skyHigh = Color(0xFF0C1330),
            skyLow = Color(0xFF2A3466),
            horizonHaze = Color(0xFF3A4470),
            meadowLight = Color(0xFF2F5A3A),
            meadowMid = Color(0xFF22462C),
            meadowDeep = Color(0xFF15301E),
            sun = Color(0xFFE8EEFF),
            cloud = Color(0xFFE9EEF8),
            cloudShade = Color(0xFFC9D3E6),
            stone = Color(0xFFC4C8D2),
            stoneMid = Color(0xFF9FA5B3),
            stoneDeep = Color(0xFF6E7586),
            moss = Color(0xFF7FCB8C),
            lichen = Color(0xFFB9D7C2),
            ink = Color(0xFF151B2C),
            inkDim = Color(0xFF323B52),
            inkMute = Color(0xFF3E4760),
            accent = Color(0xFF86D894),
            onAccent = Color(0xFF0D2414),
            accentContainer = Color(0xFF1C3A26),
            birch = Color(0xFF2A2620),
            birchShade = Color(0xFF221E19),
            bark = Color(0xFFCBB79A),
            ivy = Color(0xFF6FB680),
            brass = Color(0xFFD8AE62),
            dew = Color(0xFFA9D8FF),
            page = Color(0xFF0E1426),
            surface = Color(0xFF161E35),
            surfaceAlt = Color(0xFF1C2541),
            surfaceHigh = Color(0xFF243052),
            rule = Color(0xFF2A3556),
            ruleStrong = Color(0xFF3D4B78),
            text = Color(0xFFE6ECF7),
            textDim = Color(0xFFB4BFD6),
            textMute = Color(0xFF8E9AB6),
            danger = Color(0xFFFF8A78),
            warn = Color(0xFFF2B45A),
            link = Color(0xFF86D894),
            night = 1f,
        )

        /** Interpolates every role; [t] = 0 → [a], 1 → [b]. */
        public fun lerp(a: MeadowmarkColors, b: MeadowmarkColors, t: Float): MeadowmarkColors {
            if (t <= 0f) return a
            if (t >= 1f) return b
            fun c(x: Color, y: Color) = lerp(x, y, t)
            return MeadowmarkColors(
                c(a.skyHigh, b.skyHigh), c(a.skyLow, b.skyLow), c(a.horizonHaze, b.horizonHaze),
                c(a.meadowLight, b.meadowLight), c(a.meadowMid, b.meadowMid), c(a.meadowDeep, b.meadowDeep), c(a.sun, b.sun),
                c(a.cloud, b.cloud), c(a.cloudShade, b.cloudShade), c(a.stone, b.stone), c(a.stoneMid, b.stoneMid),
                c(a.stoneDeep, b.stoneDeep), c(a.moss, b.moss), c(a.lichen, b.lichen),
                c(a.ink, b.ink), c(a.inkDim, b.inkDim), c(a.inkMute, b.inkMute),
                c(a.accent, b.accent), c(a.onAccent, b.onAccent), c(a.accentContainer, b.accentContainer),
                c(a.birch, b.birch), c(a.birchShade, b.birchShade), c(a.bark, b.bark), c(a.ivy, b.ivy),
                c(a.brass, b.brass), c(a.dew, b.dew),
                c(a.page, b.page), c(a.surface, b.surface), c(a.surfaceAlt, b.surfaceAlt), c(a.surfaceHigh, b.surfaceHigh),
                c(a.rule, b.rule), c(a.ruleStrong, b.ruleStrong),
                c(a.text, b.text), c(a.textDim, b.textDim), c(a.textMute, b.textMute),
                c(a.danger, b.danger), c(a.warn, b.warn), c(a.link, b.link),
                a.night + (b.night - a.night) * t,
            )
        }
    }
}

/**
 * The accent swatches offered in Settings. Names are plain colour names —
 * shown as the swatch's accessibility label, never as decorative copy.
 */
public enum class MeadowmarkAccent(public val label: String, public val color: Color) {
    MEADOW("Green", Color(0xFF287A3A)),
    CORNFLOWER("Blue", Color(0xFF2F6DB5)),
    VIOLET("Violet", Color(0xFF6A4FB0)),
    ROSE("Rose", Color(0xFFB8406E)),
    POPPY("Red", Color(0xFFB8442F)),
    AMBER("Amber", Color(0xFF8F5C0E)),
    ;

    public companion object {
        public fun fromKey(key: String?): MeadowmarkAccent = entries.firstOrNull { it.name == key } ?: MEADOW
    }
}
