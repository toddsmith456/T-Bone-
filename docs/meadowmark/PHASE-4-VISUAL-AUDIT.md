# Meadowmark Renewal — Phase 4: Glass Dock & Birch/Brass Settings

**Status:** implementation and component evidence added; CI and post-fix screenshot review pending. Full `BonyNavHost` route audit remains open.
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

- [ ] CI build and all `testMeadowmarkUnitTest` tests pass.
- [ ] Privacy, signing/identity/checksum, and artifact-upload gates pass for the implementation commit.
- [ ] Inspect `phase4-dock-and-settings-divider-*` captures at phone scale. Confirm glass remains readable and distinguishable in both palettes; verify reduce-transparency mode is clearly stronger.
- [ ] Confirm the bronze inlay reads as a small hierarchy cue—not a metallic treatment on every row.
- [ ] Preserve the full real-route audit gap; these captures validate components only.

**Route-evidence boundary:** no actual `BonyNavHost` Settings route or complete home/feed route is captured in this phase. Do not represent the composition captures as full-screen route evidence or use them to claim route-complete acceptance.
