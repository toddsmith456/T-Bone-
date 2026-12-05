# Meadowmark Phase 10 — Spring Night & Finish audit

Scope: `BLUEPRINT.md` §4.4–4.5, §8 Phase 10, and the user corrections to Phase 9. Day/night scene effects, 900 ms transition, follow-system mode, accessibility, low-end performance, Baseline Profile, screenshots/art gate, privacy gate, signed build and artifact verification.

## Implemented in source

- Set Meadowmark's sky/palette transition to an exact 900 ms tween. The existing Day / Night / System mode is retained; System remains the default and resolves against Android's dark-theme setting.
- Kept the existing deterministic night sky (stars and moon), fireflies in the ambient pass, and reduced-intensity night palette; added a subtle moonlit moss highlight using a second cached-path draw rather than a blur/layer cost.
- Preserved the existing low-end scene governor (Full → Light → Still after sustained jank, never auto-escalating) and added Meadowmark theme/scene/morph entries to the Baseline Profile.
- Raised the Meadowmark time-of-day and ambient radio controls to a 48 dp minimum touch height and added focused unit coverage for System resolution and the 900 ms animation contract. Existing palette tests enforce WCAG contrast floors for both settled palettes and accent choices; existing day/night landscape screenshot fixtures render mdpi, xhdpi and xxhdpi.
- Reverted the Phase 9 share-card theme frame. Share cards now always use the regular T-Bone appearance and cannot be themed by Meadowmark.
- Renamed the Meadowmark flavor launcher resources to `icon_meadowmark_launcher*`, so they no longer replace the flavor's regular `ic_launcher*` assets. Added a disabled-by-default `LauncherMeadowmark` alias only in the Meadowmark flavor manifest and exposed it only as an optional choice in Settings' existing alternative launcher icons controls. The normal default remains `LauncherTBone`.

## Verification status

- [x] `git diff --check` passed for the phase source changes.
- [x] Meadowmark flavor XML parsed successfully; source checks confirmed the flavor no longer contains overriding `ic_launcher*` resources and the optional assets exist.
- [x] Local `bash scripts/privacy-check.sh` passed.
- [ ] Local Gradle tests/build did not start: dependency resolution failed before source compilation because Hilt Gradle plugin `com.google.dagger:hilt-android-gradle-plugin:2.51.1` could not be resolved from configured repositories.
- [ ] Signed CI, screenshot artifacts, identity/signature/checksum verification, and artifact upload remain **pending**. The Phase 10 commit is local but could not be pushed: this workspace has no GitHub connector, `gh` CLI, configured credential helper, or SSH authentication agent; the configured GitHub SSH push returned `Permission denied (publickey)`.

Do not treat Phase 10 as complete until the commit is pushed on `meadowmark`, its CI reaches terminal success, day/night screenshots are reviewed, and the signed artifact gates are verified.
