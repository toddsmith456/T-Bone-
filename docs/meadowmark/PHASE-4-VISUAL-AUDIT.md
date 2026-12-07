# Meadowmark Renewal — Phase 4: Glass Dock & Birch/Brass Settings

**Status: REOPENED / NOT ACCEPTED.** The owner rejected the earlier Phase 4 implementation as incomplete after reviewing the actual app composition. Its translucent gradient sat below the feed viewport over a flat page background and did not provide convincing glass. That earlier CI pass and its screenshots are historical only, not owner approval. After the owner reported that artifact from CI #97 force-closes immediately on the latest Android, the Haze 1.0.0 integration was removed as a cautious compatibility rollback. The new candidate passes CI #98, but no crash stacktrace or device reproduction is available, so the root cause and fix remain unconfirmed pending a fresh artifact launch test. The owner has not accepted Phase 4, and full real-route visual evidence remains missing.

**Branch:** `meadowmark` only. This Renewal Phase 4 is separate from canonical Blueprint Phase 4 (Feed Chrome & Kit) in `CHANGELOG.md`.

## Requested outcome and preserved constraints

1. Float the Meadowmark home-tab dock over the landscape/content with a genuine frosted material; preserve selection, labels, flower art, badges, callbacks, hit targets, and system insets.
2. Preserve the persisted “reduce dock transparency” preference; the enabled version is materially more opaque.
3. Make Settings group/category boundaries read as Birch/bark/brass. Reserve brass for hierarchy; dense row separators stay warm-neutral. Keep control/security/error/focus borders clear.
4. Meadowmark-off remains pass-through/default. Preserve existing copy and behavior. Share cards remain regular/unthemed; the launcher icon stays optional in Settings. Sensitive/private/decoy routes receive no new decorative treatment.
5. Component evidence is not full `BonyNavHost` route evidence. Keep that distinction explicit.

## Implementation and visual review

- Latest candidate source: `1b63a355caba3ef1d168b960c6d5ac3c63838419` (`[meadowmark apk] Drop Haze runtime pending Android crash check`), pushed to `meadowmark`; CI #98 passed. The home feed and shared bottom-bar routes place the Meadowmark dock over screen content; non-Meadowmark shared dock layout remains below content.
- The latest candidate removes Haze and all Haze source/child modifiers from the production app and component screenshot fixture. The dock keeps its translucent tint, grain, reflection, rim, reduced-transparency styling, and floating placement, but no backdrop blur. This is a defensive response to the reported immediate crash, not a confirmed diagnosis; launch on the reported device/OS is still required to verify the crash is gone.
- A screenshot regression assertion keeps the dock under 120 dp in the xhdpi component sample. The first attempt at this fix used a wrong top-level import and failed CI #95; the import was removed, then the corrected commit passed CI #96.
- Scroll clearance was added for the feed, notifications, bookmarks, toolbox, wallet, and update-center list/scroll surfaces covered by these dock overlays.
- Settings parent/category dividers now use a warm hairline with a centered fading brass cue. Targeted dense row separators in the main Settings screen use a subtle bark-toned neutral, without brass. Other-route/subroute dividers and control/security borders were not blanket-restyled.
- Exact-commit xhdpi component captures from CI #96 were inspected: day/night standard and reduced-transparency dock, API 30 sample, and day/night Settings hierarchy samples. The dock is content-height at the bottom of the synthetic landscape composition rather than a full-screen panel. The tint shows the page beneath it; reduced-transparency is more opaque. Brass reads as a group cue rather than a row treatment. These are synthetic production-component compositions, not real app-route screenshots. The new no-Haze candidate still requires its own CI captures and owner-device launch check.
- The actual Settings route/accessibility presentation and complete `BonyNavHost` feed route have not been visually captured. The component evidence therefore does not establish route-level acceptance.

## CI evidence for exact tested commit

- [x] Run [#96](https://github.com/toddsmith456/T-Bone-/actions/runs/47791692982), commit `079ac1043c8bb857c4ef2d2749e8cd1d752ca96e`: `assembleMeadowmark`, `testMeadowmarkUnitTest`, privacy gate, APK identity/signature/checksum verification, and artifact upload all passed.
- [x] CI diagnostic branch records `assemble=success tests=success privacy=success`; `RenewalPhaseFourVisualScreenshotTest` reports 2 tests, 0 failures, 0 errors.
- [x] Signed artifact `T-Bone-Meadowmark-wip-079ac1043c`, 15,823,087 bytes, Actions artifact digest `sha256:aa5f613b7c5f6ca6453ee9208958d190f7a95155cd6e6d7d286bd67c420661b8`.
- [x] The run includes screenshot outputs for the component cases listed above. No full-route screenshot is included.
- [x] After the reported launch crash, commit `1b63a355caba3ef1d168b960c6d5ac3c63838419` passed [CI #98](https://github.com/toddsmith456/T-Bone-/actions/runs/47858845310): `assemble=success tests=success privacy=success`, signed APK identity/signature/checksum verification and artifact upload succeeded. Candidate artifact `T-Bone-Meadowmark-wip-1b63a355ca` (15.1 MB; Actions archive digest `sha256:9921750e6f12dcb3ca2024213e8643aa4d5d4accd2c52ccbfdcff37448ba13c7`). This removes Haze but has not yet been launched on the owner's device.
- [ ] Confirm the new APK opens on the reported current-Android device before treating the crash as fixed.
- [ ] Obtain explicit owner visual review/acceptance. CI success, component captures, pushes, or commits do not imply acceptance.

## Remaining gaps

- [ ] Capture and inspect the actual feed `BonyNavHost` composition on-device/emulator, confirming dock position, landscape backdrop, control readability, and scroll clearance. Component fixtures alone do not satisfy this.
- [ ] Inspect the actual Settings route/category hierarchy, dense row rules, collapsed/expanded states, and reduced-transparency preference in real route composition.
- [ ] Consider broader API/device/accessibility coverage beyond the API 33/30 component screenshots; the full route/state audit remains open in `PHASE-2-ROUTE-AUDIT.md`.
- [ ] Obtain explicit owner review before marking Renewal Phase 4 accepted or complete.

## CI correction history

Run [#92](https://github.com/toddsmith456/T-Bone-/actions/runs/47787177331) failed AAR metadata validation because Haze 1.6.10 brought Compose 1.8 / Activity 1.10.1 requiring compileSdk 35. Run [#93](https://github.com/toddsmith456/T-Bone-/actions/runs/47788039588) used a compatible Haze version and reached Kotlin compilation, then failed on missing `PaddingValues` imports and a composable state read inside `remember`. Run [#94](https://github.com/toddsmith456/T-Bone-/actions/runs/47788721652) passed all CI gates but its screenshot review found decorative `fillMaxSize()` children had expanded the dock surface over almost the full viewport. Run [#95](https://github.com/toddsmith456/T-Bone-/actions/runs/47790836100) failed on the erroneous `matchParentSize` import. Those issues were corrected before #96. The previous successful Renewal Phase 4 run #90 remains historical evidence only and was explicitly rejected by the owner.

**Local limitation:** this workspace has no Android SDK (`ANDROID_HOME` / `sdk.dir` unset), so local Kotlin compilation was unavailable. CI #96 is the build/test evidence for the exact tested commit.
