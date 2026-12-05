# Meadowmark Phase 6 — Compose & Notifications audit

Scope is `BLUEPRINT.md` v2 §7 and §8, Phase 6: Birch Bark Letter for new notes, replies, quotes, media and polls; Morning Dew notifications with filters. Existing user-facing strings and the compose/publish, signer, upload, privacy, media, poll, notification filtering/read, navigation, and deep-link behavior must remain intact.

## Source baseline and behavior constraints

- `social.tbone.ui.compose.ComposeScreen` contains the toolbar, `BasicTextField`, mention picker, reply/quote context cards, Blossom choices, poll builder, media pickers/uploads, preview dialog, counter, and send action. Existing title and action labels are frozen.
- Compose invariants include publish validation; one-shot exit; staged mention resolution/NIP-08 tags; caret preservation after system pickers; image/video/audio/file uploads and metadata; poll options; required reply target; signer handoff; URL tracking cleanup. Phase 6 changes only surface/material visuals plus the post-publication visual lift; no publish or signing work is moved.
- `NotificationsScreen` includes the always-visible 24-hour summary, filter sheet and type state, refresh, compact/expand-all rows, referenced-note/poll handling, load-more, immediate mark-read, and calendar/steak rows. These flows and the empty-state copy remain unchanged.
- `FlatNotifItem` has no per-row read flag. `NotificationsViewModel` exposes aggregate `hasUnread` and marks items read on entry. Therefore Morning Dew visualizes only the supported aggregate unread state in the title bead/ripple; it does not misrepresent every row as unread.
- Meadowmark material work is in `dev.meadowmark.material`; app-specific screen adaptation stays in `social.tbone.ui.*`. No existing Compose/publish/notification model API was changed.

## Implementation

- `dev.meadowmark.material.LetterPaper.kt` adds the day/night birch paper gradient, deterministic fine fibers, softly shaded deckled edge and quiet highlights; drawing is cached by Compose and does not affect layout or typing bounds. Owner review asked for a more natural finish, so the material is being revised with subtler varied fibers and edge tone before approval.
- `ComposeScreen.kt` places the full-height content on the letter surface, treats existing sub-surfaces and toolbars in birch, gives send a brass finish, and lifts/folds the letter backing only after `Published`. The 280 ms spring visual wait is skipped whenever Meadowmark/system reduced motion is active; non-Meadowmark behavior is unchanged.
- `dev.meadowmark.material.MorningDew.kt` adds leaf-glass card and filter-chip treatments. In response to owner feedback, the dew bead has been moved to a quieter open corner and given soft depth/highlights; chip glass and card reflections have been tuned to feel less flat. Updated CI renders and owner re-review are pending.
- `NotificationsScreen.kt` applies leaf-glass backing around all existing notification row types, glass chips to the existing summary filters, and a refractive aggregate unread bead that ripples away on the existing mark-read state change. The underlying read model and callbacks are unchanged.

## Gates / remaining

- [x] Existing wording and interactions preserved by source-level inspection; `git diff --check` passes.
- [x] Privacy gate: `./scripts/privacy-check.sh` passed all 4 checks.
- Local Gradle assemble remains unavailable in this workspace: plugin resolution failed for `com.google.devtools.ksp:2.0.0-1.0.21` before compilation.
- [x] First CI run (`47469383896`) reached Kotlin compilation and exposed three source issues (draw-cache size shadowing, composable locals captured in the publish coroutine, and a missing `clip` import); all were fixed.
- [x] Follow-up run (`47469710134`) compiled the app and rendered all 12 material screenshots. The suite reported 880 tests: one failure in the existing `HorizonMorphLiveTest` seam assertion, not in the Phase 6 material test. JUnit XML from run `47475112081` pinpointed step 1 / row 1 at expected local horizon 128 px versus stale 108 px after a 20 px re-placement. The post-placement coordinate refresh (`47476809736`) and direct `LazyListState.firstVisibleItemIndex` / `firstVisibleItemScrollOffset` reads (`47478381863`) both reproduced 128 versus 108. Explicit `ObserverModifierNode.observeReads` tracking has now been added around the scroll source so state changes directly invalidate the drawing node even with hardware-layer replay. Runs `47482432058` and `47483025998` stopped at compilation before exercising that fix because dp-to-pixel conversions were inside non-Density builder/draw lambdas; those conversions were hoisted into the draw-cache scope. Run `47483614340` compiled, but the scroll observer invalidated before the parent finished placement (step 0: expected 108 px, observed 95 px). Run `47484541469` confirmed the same stale offset after a post-placement redraw. Run `47489732026` still failed at step 1 (expected 128 px, observed 108 px) after keyed item-offset correction, so the bug remains unresolved. The draw spy now records rootY and the keyed source/list offsets in the failure message to identify whether lookup, invalidation, or anchor adjustment is missing. The horizon test and Phase 6 gate remain failing.
- [x] `ComposeNotificationsMaterialScreenshotTest` renders paper and notification material at day/night × mdpi/xhdpi/xxhdpi. Owner asked for a more natural treatment; Birch fibers/edge tone and Dew glass/beads were refined. The reused-ComposeView harness had emitted the first composition for every variant, so each render now receives a fresh ComposeView; run `47484541469` produced 12 distinct renders and the screenshot test passed. The owner will review the treatments in-app before the next visual round; no approval is implied yet. Phase 5 landscape art is not a substitute.
- [ ] Signed beta assemble, privacy, unit, art, package/signature/checksum verification, and artifact upload; monitor the full CI run.
- [ ] Owner review of the Phase 6 beta before declaring the phase complete.

No Phase 7+ work is in scope.
