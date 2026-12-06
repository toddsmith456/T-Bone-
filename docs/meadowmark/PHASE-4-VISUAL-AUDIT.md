# Meadowmark Renewal — Phase 4: Glass Dock & Birch/Brass Settings

**Status:** implementation, component evidence, CI gates, and visual review complete for the scoped components. Full `BonyNavHost` route audit remains open.
**Branch:** `meadowmark` only. This renewal phase is separate from canonical Blueprint Phase 4 (Feed Chrome & Kit) in `CHANGELOG.md`.

## Scope

1. Refine only Meadowmark's shared home-tab dock into a smoother, translucent glass surface. Preserve tab selection, flower art, labels, badges, hit targets, insets, shadow, callbacks, and the broader `MeadowmarkGlassSurface` kit.
2. Add a persisted **reduce dock transparency** accessibility preference. The default remains the softer glass treatment; enabled uses a substantially more opaque fill. The existing copy is not changed.
3. Give meaningful boundaries between parent Settings groups a restrained, centered bronze inlay. Keep dense row separators, control outlines, focus/error/security borders, and dividers in other routes neutral and unchanged. Non-Meadowmark themes keep the original neutral separator color.
4. Add contrast and persistence tests plus component screenshots in day/night and standard/reduced-transparency states. The fixture is a production-component composition, not a full Settings or `BonyNavHost` route.

## Implementation notes

- The dock uses its own translucent material rather than changing the shared glass surface used elsewhere. Day/night alpha stops and a fine upper sheen/rim create a smoother reflected-glass read. The accessibility preference selects a more opaque treatment.
- `MeadowmarkThemeState` persists the preference under its existing Meadowmark-only settings store and exposes it through `MeadowmarkEnvironment`.
- `MeadowmarkSettingsDivider` decorates only section-level boundaries in `SettingsScreen.kt`; per-row rules remain neutral. The bronze inlay is contrast-checked against both Birch tones in day and night.
- No share cards, launcher behavior, private/decoy routes, security semantics, labels, callbacks, or other engines are changed.

## Evidence and acceptance

- [x] CI run [#90](https://github.com/toddsmith456/T-Bone-/actions/runs/47621888756) for commit `d6ecaa870e158ee5f0ce7412ac53a4a1f8fe8fad` passed build, all `testMeadowmarkUnitTest` tests (including preference persistence, inlay contrast, and four screenshot states), privacy, identity/signature/checksum, and artifact upload.
- [x] Signed artifact `T-Bone-Meadowmark-phase-4-d6ecaa870e` uploaded (15,788,325 bytes; digest `sha256:d89e09a580911331433060d309c49afb53e2eec07f9c8663392cba708dde9f76`).
- [x] Inspected day/night standard-glass and reduced-transparency xhdpi captures at phone scale; the dock remains readable, and the opaque mode is stronger. The large-text Appearance composition shows the new preference and accent swatches in the scrollable viewport. Gallery: [`review/renewal-phase4/index.html`](../../review/renewal-phase4/index.html).
- [x] Confirmed the bronze inlay is a short hierarchy cue; interior row dividers and control outlines remain neutral.
- [x] Preserved the full real-route audit gap; these captures validate components only.

Local Gradle remains blocked resolving Hilt Gradle plugin `2.51.1`; CI was authoritative.

**Route-evidence boundary:** no actual `BonyNavHost` Settings route or complete home/feed route is captured in this phase. Do not represent the composition captures as full-screen route evidence or use them to claim route-complete acceptance.
