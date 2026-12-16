# Meadowmark Phase 7 — Settings audit

Scope: `BLUEPRINT.md` §7, Phase 7. Settings uses Birch & Ivy materials without changing existing copy, settings values, navigation callbacks, account/relay protocols, lock/privacy guarantees, or onboarding decisions. Included surfaces: main Settings and its categories; accounts/security/PIN; relays; Blossom; content filters and screen time; offline lists; home-feed manager; onboarding.

## Material implementation

- `dev.meadowmark.material.BirchIvy.kt` provides a deterministic, low-contrast birch-plank room backing with subtle lenticels and an outlined Birch plaque for interactive panels. Drawing is modifier-only; it adds no layout size, state, or per-frame animation.
- Meadowmark Settings, account/relay/Blossom/filter/screen-time/offline-list screens, home-feed manager, PIN setup/lock, and onboarding now use the Birch room backdrop. Interactive panel surfaces in Settings and its manager/filter/onboarding surfaces use the plaque material. Non-Meadowmark branches keep their former Bony/M3 backgrounds.
- Meadowmark Settings toggles now use Birch thumbs and brass tracks, with night/day-aware Meadowmark token colors. Settings values, row semantics, PIN behavior, relays, home-feed ordering/visibility rules, filters, onboarding copy and actions are unchanged.
- Owner-requested Phase 6 refinements are included: removed the decorative bead/highlight from each notification card while retaining card glass; made the summary strip transparent in Meadowmark and placed its content above the regular Meadowmark landscape; increased the dark Birch paper tokens slightly without changing day tokens.

## Verification status

- [x] Source-level diff review and `git diff --check` pass.
- [x] Extended the existing Compose/Robolectric visual fixture to render Birch & Ivy Settings at day/night × mdpi/xhdpi/xxhdpi.
- [x] CI run `47559124119` on commit `fb4bec9c73d36a46aadfd761724e030458c689f0` passed signed Meadowmark assembly, unit tests (including the Settings/material screenshot variants), privacy, package identity, signature and checksum verification, and artifact upload.
- [x] Final signed artifact: `T-Bone-Meadowmark-wip-fb4bec9c73`, 15 MB; SHA-256 `cecc673231cddb1896c87fcfc876f51e090662fa980c8b6f040d548248994fc4`. The run completed successfully with one uploaded artifact.

Local Gradle compile was attempted with `bash gradlew :app:compileDebugKotlin` but could not resolve the Hilt Gradle plugin from configured repositories before source compilation. CI is therefore the authoritative build gate. Any failed gate will be diagnosed and fixed, with the follow-up run monitored through terminal completion.
