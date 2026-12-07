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
- The dock now has a route-scoped Haze source/effect, plus frost tint, grain, reflection, rim, and reduced-transparency styling. Haze's API 31+ path provides backdrop blur; on API 26–30 it falls back to a tinted scrim (not actual blur). The dependency is pinned to Haze 1.0.0 to match this branch's Compose/Kotlin/compileSdk generation; the prior 1.6.10 pin failed CI metadata checks because its Compose 1.8 dependencies require compileSdk 35 while this app uses 34. The compatibility correction is not yet CI-verified. This has not yet been accepted visually.
- Scrollable content on feed, notifications, bookmarks, toolbox, wallet, and update-center routes has dock clearance where the dock overlays it.
- Settings group boundaries use a stronger warm hairline and centered fading brass inlay. The Settings category header is scoped locally to Settings; direct dense-row separators become quiet bark-toned rules, with no brass. Control/security borders remain unchanged.
- The Phase 4 screenshot tests now capture the production landscape viewport with synthetic note rows and an overlaid dock (standard/reduced transparency, day/night), plus separate Birch/brass category-boundary component samples. An API 30 capture is intended to exercise Haze's legacy fallback. These are component compositions, not real `BonyNavHost` route captures.
- Reduce-transparency persistence implementation predates this reopening and remains in scope; its actual route-level accessibility presentation still needs review.

## Verification and acceptance gates

- [x] Run [#94](https://github.com/toddsmith456/T-Bone-/actions/runs/47788721652), commit `2dbc3b390f0846236f2ef15367c2e7a8af2f74f4`: `assembleMeadowmark`, all `testMeadowmarkUnitTest` tests, privacy gate, APK identity/signature/checksum verification, and artifact upload passed. Artifact `T-Bone-Meadowmark-phase-4-2dbc3b390f`, 15,823,087 bytes, digest `sha256:ee197f0997a4a690999a4db32f4baa8536d8a9a571775aecec79b666090b1c67`.
- [x] CI diagnostic branch confirms `assemble=success tests=success privacy=success`; Renewal Phase Four screenshot tests report 2 tests, 0 failures/errors.
- [ ] Inspect corrected exact-commit captures at phone scale for day/night and standard/reduced transparency; compare API 31+ blur and API 30 fallback. Run #94 captures were inspected and exposed a dock measurement defect: two decorative `fillMaxSize()` children expanded the frosted surface across almost the full feed viewport, obscuring the feed. Replaced locally with `matchParentSize()` so those overlays do not affect parent measurement, and added a screenshot-test assertion that the dock remains under 120 dp at xhdpi. CI run [#95](https://github.com/toddsmith456/T-Bone-/actions/runs/47790836100) for `455592a4f1f22d40f61291c6041d5df5c1330f71` failed compilation because `matchParentSize` was mistakenly imported as a top-level function; it is a `BoxScope` member extension. That import has been removed locally; the correction needs a new exact-commit CI screenshot and visual inspection.
- [ ] Verify actual feed `BonyNavHost` composition places the dock over landscape, with scroll clearance and readable controls; component fixtures alone do not satisfy this.
- [ ] Review Settings category hierarchy and dense row rules in actual Settings route; do not over-metallicize rows or weaken sensitive controls.
- [ ] Obtain explicit owner review/acceptance. Push, queued CI, successful build, and screenshots do not constitute acceptance.
- [ ] Full route evidence remains an independent open item in `PHASE-2-ROUTE-AUDIT.md`.

The latest pushed commit is `47765561cd6b2e52d53710a489e94dde70bbad0a`; Meadowmark Beta APK run [#92](https://github.com/toddsmith456/T-Bone-/actions/runs/47787177331) failed at `:app:checkMeadowmarkAarMetadata` before unit tests, because Haze 1.6.10 pulled Compose 1.8/Activity 1.10.1, which require compileSdk 35 while this app uses 34. The CI diagnostic branch records `assemble=failure tests=skipped privacy=success`. Follow-up commit `c996e55a4d7f54efb8513d8acd00af0fc9f00c1d` pins Haze 1.0.0 (Compose 1.7.x), resolving the AAR metadata mismatch, but CI run [#93](https://github.com/toddsmith456/T-Bone-/actions/runs/47788039588) then failed Kotlin compilation: missing `PaddingValues` imports in Bookmarks/Notifications and a composable `Meadowmark.active` read inside `remember` in FeedScreen. Those compile issues are corrected locally but not yet pushed/verified. Run #93 tests were skipped and no APK artifact was produced. API 31/API 30 screenshot behavior still requires CI. Local Kotlin compilation cannot start because this workspace has no Android SDK (`ANDROID_HOME` / `sdk.dir` unset). Owner acceptance remains outstanding.
