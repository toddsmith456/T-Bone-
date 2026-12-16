# Meadowmark Phase 8 — Toolbox I audit

Scope: `BLUEPRINT.md` §8, Phase 8. Toolbox shell, lock gate, encrypted notes and editors, checklists, bookmarks, feed viewer, and toolbox settings receive the Birch & Ivy Toolbox material. Decoy notes remain deliberately unthemed. Preserve existing copy, tool ordering and drag behavior, note/checklist CRUD and encryption, bookmark sync, feed browsing, toolbox PIN/duress semantics, screenshot blocking, and wipe behavior.

## Material implementation

- `dev.meadowmark.material.Toolroom.kt` adds a deeper Birch plank room and Ivy/brass frame for Toolbox plaques and the lock gate.
- Toolbox shell uses Birch plaques and Jewel Garden flower glyphs for tool tiles. Existing titles, subtitles, reorder gestures, badges, and callbacks remain unchanged.
- Toolbox lock retains its four-digit verification, duress path, retry handling, keypad scramble, and auto-lock integration; Meadowmark adds an Ivy frame and brass-styled keys only.
- Notes/checklists retain their encrypted storage and editor behavior; note editing uses the existing cached Birch Letter surface. Note/folder panels use the Birch material.
- Bookmarks use Birch surfaces and the existing Jewel Garden flower art for folder covers; saved-note cards use plaques. Feed viewer and Toolbox settings use the deeper toolroom backing with Birch panels.
- `DecoyNotesScreen`, `DecoyNoteEditorScreen`, and decoy information surfaces are untouched and stay visually mundane.

## Verification status

- [x] Source-level diff review and `git diff --check` pass.
- [x] Extended the Compose/Robolectric material fixture to include Toolbox surfaces at day/night × mdpi/xhdpi/xxhdpi.
- [x] CI run 47565823321 for source commit `509143ece0d3455f2732983b92f7a4ccd8e43676`: signed Meadowmark assemble, complete unit/screenshot tests, and privacy gate succeeded. The first attempt (47564556908) had test-fetch failures from Maven Central HTTP 429 responses; retry passed without source changes.
- [x] CI's Verify identity, signature and checksum step passed (the workflow verifies the expected signer certificate SHA-256, Meadowmark application ID, and rejects nearby-device permissions).
- [x] Signed beta APK artifact uploaded successfully: `T-Bone-Meadowmark-phase-8-509143ece0`, 15 MB, GitHub artifact digest `sha256:f2254d8583743fb7c22db391b5714a814ed145a95738a75b05169e7dc0596142` (90-day Actions retention).
- [x] Privacy/build/test gate status is recorded on `ci-log-meadowmark` for the source commit: assemble=success, tests=success, privacy=success.
