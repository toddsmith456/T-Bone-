# Meadowmark Phase 9 — Toolbox II & Brand audit

Scope: `BLUEPRINT.md` §8, Phase 9. Theme audio, voice, geohash, calendar, wallet, update center, steak leaderboard, share cards, and the Meadowmark launcher icon. Preserve all existing copy, navigation/callbacks, data and event behavior, audio bytes/metadata, voice privacy notices/anonymization, geohash relay/cache behavior, calendar encryption/recurrence/reminders, wallet handoff/security, updater verification, and leaderboard subscriptions/actions.

## Material implementation

- Audio and voice now sit on the Birch & Ivy toolroom with a frosted media plate; the decorative audio trace is a restrained grass silhouette and does not read or alter audio data.
- Geohash channel/chat backdrops use a low-contrast moss-and-stone terrain with deterministic contour lines; chat bubbles use rounded stone material.
- Calendar and event editor use Birch & Ivy; day cells have a subtle birch grain and dates with events receive a pressed Jewel-style flower marker in the active theme accent.
- Wallet settings use a Birch ledger/plaque treatment. Address and amount values remain selectable/functional and use tabular monospace; the existing zap handoff action receives a quiet brass glint.
- Update center and steak leaderboard use the Birch & Ivy room and plaque materials.
- Share cards receive an outer Birch-and-Ivy frame only when generated from active Meadowmark UI. The existing card typography, content, T-Bone identity, event information, media/video slot geometry, and non-Meadowmark rendering remain unchanged.
- Added Meadowmark build-variant adaptive and density-specific launcher icons. Base/release icons are untouched.

## Verification status

- [x] Source-level diff review started; all phase work is confined to theme materials, UI rendering, share-card frame, screenshot fixture, launcher resources, and this audit.
- [x] Screenshot fixture extended for Phase 9 materials at day/night × mdpi/xhdpi/xxhdpi.
- [ ] `git diff --check`, compile, complete unit/screenshot suite, privacy gate, signed package identity/signature/checksum verification, and artifact upload in CI. Keep Phase 9 open until all gates pass and the signed artifact is verified and uploaded.
