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
- [ ] Compile, complete unit and screenshot tests, privacy gate, signed package identity/signature/checksum verification, and artifact upload in CI. Keep Phase 8 open until all gates and the signed artifact upload pass.
