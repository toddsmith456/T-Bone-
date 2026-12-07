# Meadowmark Renewal — Phase 4: Glass Dock & Birch/Brass Settings

**Status: REOPENED / NOT ACCEPTED.** The owner rejected the earlier Phase 4 implementation as incomplete after reviewing its actual app composition. That implementation only painted a translucent gradient while the dock sat below the feed viewport over a flat page background; it did not provide convincing backdrop glass. The earlier CI pass, component captures, and changelog entry are historical engineering evidence only—not owner approval. This renewal remains incomplete until the owner reviews the corrected result.

**Branch:** `meadowmark` only. This Renewal Phase 4 is distinct from canonical Blueprint Phase 4 (Feed Chrome & Kit) in `CHANGELOG.md`.

## Requested outcome and preserved scope

1. Make the home-tab dock read as smooth frosted glass over the actual Meadowmark landscape/content, not a flat strip below the feed viewport. Preserve tab selection, labels, flower art, badges, callbacks, hit targets, and system insets.
2. Keep the persisted “reduce dock transparency” preference: enabled must use a materially more opaque dock while preserving readable controls.
3. Replace remaining non-nature-looking Settings group dividers with restrained Birch/bark/brass hierarchy cues. Brass belongs at category/group boundaries; dense row rules should be warm neutral, not metallic. Control outlines and security/error/focus borders remain clear and serious.
4. Meadowmark-off stays pass-through/default. Preserve copy and behavior. Keep share cards unthemed, launcher icon optional in Settings only, and sensitive/private/decoy routes outside decorative treatment.
5. Add scoped production-component evidence, but do not call it complete Settings/feed route evidence. The full `BonyNavHost` screenshot audit remains open.

## Reopened implementation (not yet CI-verified)

- Dock placement is being moved over the feed viewport/landscape for Meadowmark; shared bottom-bar routes also overlay their content. Non-Meadowmark layout remains the prior below-content column.
- The dock now has a route-scoped Haze source/effect, plus frost tint, grain, reflection, rim, and reduced-transparency styling. The new Haze dependency is intended to provide platform blur with a captured-source fallback; API 26–30 and API 31+ behavior still needs CI/device validation. This has not yet been accepted visually.
- Scrollable content on feed, notifications, bookmarks, toolbox, wallet, and update-center routes has dock clearance where the dock overlays it.
- Settings group boundaries use a stronger warm hairline and centered fading brass inlay. The Settings category header is scoped locally to Settings; direct dense-row separators become quiet bark-toned rules, with no brass. Control/security borders remain unchanged.
- The Phase 4 screenshot tests now capture the production landscape viewport with synthetic note rows and an overlaid dock (standard/reduced transparency, day/night), plus separate Birch/brass category-boundary component samples. An API 30 capture is intended to exercise Haze's legacy fallback. These are component compositions, not real `BonyNavHost` route captures.
- Reduce-transparency persistence implementation predates this reopening and remains in scope; its actual route-level accessibility presentation still needs review.

## Verification and acceptance gates

- [ ] Compile/build and all `testMeadowmarkUnitTest` tests pass on CI for the exact reviewed commit.
- [ ] Privacy gate, APK identity/signature/checksum checks, signed artifact upload, and artifact integrity are verified for that commit.
- [ ] Inspect exact-commit captures at phone scale for day/night and standard/reduced transparency; compare API 31+ blur and API 26–30 fallback. Record screenshots and source commit.
- [ ] Verify actual feed `BonyNavHost` composition places the dock over landscape, with scroll clearance and readable controls; component fixtures alone do not satisfy this.
- [ ] Review Settings category hierarchy and dense row rules in actual Settings route; do not over-metallicize rows or weaken sensitive controls.
- [ ] Obtain explicit owner review/acceptance. Push, queued CI, successful build, and screenshots do not constitute acceptance.
- [ ] Full route evidence remains an independent open item in `PHASE-2-ROUTE-AUDIT.md`.

No current commit, CI run, APK, or owner approval is claimed by this audit. Dependency resolution confirms `dev.chrisbanes.haze:haze:1.6.10` is available, but local Kotlin compilation could not start because this workspace has no Android SDK (`ANDROID_HOME` / `sdk.dir` unset). CI remains required.
