# Meadowmark Phase 9 — Toolbox II & Brand audit

Scope: `BLUEPRINT.md` §8, Phase 9. Theme audio, voice, geohash, calendar, wallet, update center, steak leaderboard, share cards, and the Meadowmark launcher icon. Preserve all existing copy, navigation/callbacks, data and event behavior, audio bytes/metadata, voice privacy notices/anonymization, geohash relay/cache behavior, calendar encryption/recurrence/reminders, wallet handoff/security, updater verification, and leaderboard subscriptions/actions.

## Material implementation

- Audio and voice now sit on the Birch & Ivy toolroom with a frosted media plate; the decorative audio trace is a restrained grass silhouette and does not read or alter audio data.
- Geohash channel/chat backdrops use a low-contrast moss-and-stone terrain with deterministic contour lines; chat bubbles use rounded stone material.
- Calendar and event editor use Birch & Ivy; day cells have a subtle birch grain and dates with events receive a pressed Jewel-style flower marker in the active theme accent.
- Wallet settings use a Birch ledger/plaque treatment. Address and amount values remain selectable/functional and use tabular monospace; the existing zap handoff action receives a quiet brass glint.
- Update center and steak leaderboard use the Birch & Ivy room and plaque materials.
- Correction carried into Phase 10: share cards use the regular, unthemed T-Bone rendering in every theme. The Meadowmark-only frame and theme-dependent card styling have been removed; card content, identity, media/video geometry, and regular rendering remain intact.
- Correction carried into Phase 10: Meadowmark launcher art is an optional, disabled-by-default alias offered in Settings' alternative launcher icon choices. The standard Meadowmark launcher alias continues to use the regular T-Bone icon.

## Verification status

- [x] Source-level review and `git diff --check` pass; all phase work is confined to theme materials, UI rendering, share-card frame, screenshot fixture, launcher resources, and this audit.
- [x] Screenshot fixture covers Phase 9 materials at day/night × mdpi/xhdpi/xxhdpi; share-card renderer also has day/night bitmap captures.
- [x] Signed CI build and complete unit/screenshot suite passed on retry run [47575806885](https://github.com/toddsmith456/T-Bone-/actions/runs/47575806885), built from the Phase 9 source tree at `124752ab421980b2f284c741c110fd5156cbb4d2` (retry commit `0dd335ae25b42330d4d0a755662a83fbee4f2226`). CI diagnostics record `assemble=success tests=success privacy=success`.
- [x] Privacy gate passed in CI; local `bash scripts/privacy-check.sh` also passed.
- [x] CI's Verify identity, signature and checksum step passed, verifying the expected signer certificate, Meadowmark application ID, and permission constraints.
- [x] Signed beta artifact uploaded: `T-Bone-Meadowmark-phase-9-0dd335ae25`, 15 MB, GitHub artifact digest `sha256:32b537227b25cb1d6218753e2527048d013a9d573aaa6a79bd636152bc9cff8f` (90-day Actions retention).
- [x] The first CI attempt, 47574797780, assembled successfully and passed privacy but Robolectric test setup received Maven Central HTTP 429 responses; retry 47575806885 passed without source changes.
- Note: Local Gradle compile could not resolve the configured Hilt Gradle plugin from repositories; CI completed the Meadowmark compile and build successfully.
