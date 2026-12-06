# Meadowmark Phase 10 — Spring Night & Finish audit

Scope: `BLUEPRINT.md` §4.4–4.5, §8 Phase 10, and the Phase 9 corrections requested by the user. Day/night effects, a 900 ms transition, follow-system mode, accessibility, low-end performance, Baseline Profile, screenshots/art, privacy, signed build, and artifact verification.

## Implementation

- Set the sky/palette transition to an exact 900 ms tween. The existing Day / Night / System mode is retained; System remains the default and resolves against Android's dark-theme setting.
- Kept the deterministic night sky (stars and moon), fireflies in the ambient pass, and night palette; added a subtle moonlit moss highlight using a second path draw rather than a blur/layer cost.
- Preserved the existing low-end scene governor (Full → Light → Still after sustained jank, never auto-escalating) and added Meadowmark theme/scene/morph entries to the Baseline Profile.
- Raised Meadowmark time-of-day and ambient radio controls to a 48 dp minimum touch height and added focused unit coverage for System resolution and the 900 ms animation contract. Added a deterministic scene-governor test that feeds display-paced frames plus sustained 200 ms stalls and verifies the Full → Light degradation occurs only after two bad 5-second windows. Existing palette tests enforce contrast floors for both settled palettes and accent choices.
- Restored regular, unthemed T-Bone share cards; removed the Meadowmark-only frame and theme inputs. Updated the screenshot fixture to capture the regular share card.
- Renamed Meadowmark launcher art to `icon_meadowmark_launcher*`, so it no longer overrides the regular `ic_launcher*` resources. Added `LauncherMeadowmark` only in the Meadowmark build-type manifest, disabled by default, and exposed it only as an optional Settings launcher-icon choice. `LauncherTBone` remains the default.

## Verification

- [x] Source diff and XML checks pass; share-card signature has no Meadowmark theme parameters.
- [x] Privacy gate passed in CI.
- [x] Assembly and the complete Meadowmark unit/screenshot suite, including the new synthetic low-end frame-jank governor test, passed in final run [47587320674](https://github.com/toddsmith456/T-Bone-/actions/runs/47587320674), head `32c3115e731f690a4d7d51f0e65e3ce7f204b063`. CI log records `assemble=success tests=success privacy=success`; test log ends `BUILD SUCCESSFUL`.
- [x] Day/night landscape screenshots were generated at mdpi, xhdpi and xxhdpi and published under [`ci-log-meadowmark/shots`](https://github.com/toddsmith456/T-Bone-/tree/ci-log-meadowmark/shots). Inspected the xxhdpi day and night images: note text remains legible, card morphing and horizons are intact, and the night scene reads clearly.
- [x] CI identity, package, permission, signature and checksum verification passed (required before the artifact upload step).
- [x] Signed artifact uploaded: `T-Bone-Meadowmark-phase-10-32c3115e73`, 15,787,534 bytes, artifact digest `sha256:b8530e62081879787f5bc403f9939400960383a136c5211fc6cb0f3b268b9103` (90-day retention; expires 2027-03-06).
- [x] Earlier CI failures were corrected: run `47584867623` found that the app's Meadowmark selector is `BuildConfig.BUILD_TYPE`, not `BuildConfig.FLAVOR`; run `47585162490` found stale day/night style arguments in the share-card screenshot fixture. Final runs `47586180061` and `47587320674` both passed; the latest also includes the performance-governor regression test.
- Note: The CI performance gate is a deterministic governor degradation test plus the app's existing automatic scene step-down and updated Baseline Profile; no physical low-end-device frame-time trace was available. A physical-device art review remains subject to the user's own final preview. Local Gradle could not resolve the Hilt Gradle plugin in this workspace; CI performed the authoritative build and test run.
