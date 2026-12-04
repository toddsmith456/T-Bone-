# Meadowmark — phase log

Branch: `meadowmark` · Package: `social.tbone.fork.meadowmark` · Never merged to `main`.

## Phase 1 — Engine & Icons

**Engine (`dev.meadowmark.*`, isolated — enforced by `MeadowmarkIsolationTest`)**
- `MeadowmarkColors`: complete Day (Morning Azure) and Spring Night palettes; one-value
  day↔night interpolation; contrast floors enforced by `MeadowmarkPaletteTest` for both times of day
  and every accent swatch.
- `MeadowmarkThemeState`: its own persisted settings (`meadowmark_prefs`): time of day
  (Day / Night / System), ambient motion, reduce motion, accent.
- `MeadowmarkTheme`: palette + Material 3 scheme/typography/shapes, spring motion tokens,
  system-bar icon tinting (restored when Meadowmark is switched off), honours the system
  animator scale.
- `JewelGarden`: 17 full-colour botanical icons generated from `tools/meadowmark/jewel_garden.py`
  (the same geometry produces the SVG/PNG previews in `tools/meadowmark/out`).
- `FlowerIcon` (calm inactive state, spring bloom when active) and `DewBead` badge.

**App adapter (`social.tbone.ui.meadowmark`) and hooks**
- `UiTheme.MEADOWMARK` — selectable in Settings → Theme engine.
- `ThemeHost` third branch → `MeadowmarkHost` (mirrors the palette into `BonyColors`, Nunito Sans for content).
- Bottom bar: floating shelf with the five flowers, dew-bead badges.
- Feed tabs, clock strip, Suggested header, Home feeds manager: flower glyphs.
- Top bar: sun/moon and lens glyphs; wordmark stays in JetBrains Mono.
- Rounded shapes app-wide (AppShapes treats Meadowmark like Youniversal), Material switch for toggles.
- Settings → Appearance: Meadowmark controls (time of day, ambient motion, reduce motion, accent).

No existing in-app text was changed.

**Build:** CI run 47250376685 — assemble ✅ · unit tests ✅ · privacy gate ✅ · signature verified.
Artifact `T-Bone-Meadowmark-phase-1-2be0ebfee7` (Actions → Meadowmark Beta APK → run → Artifacts).

Notes vs. blueprint: engine settings use SharedPreferences (synchronous first read → no palette
flash at launch) instead of DataStore. Icon art review uses the generator's SVG/PNG previews;
Roborazzi screen screenshots arrive with Phase 2, where the scene needs them.
