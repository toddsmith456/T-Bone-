# Meadowmark Renewal — Phase 2 Route/State Evidence Audit

**Branch:** `meadowmark`  
**Status:** CI run [#84](https://github.com/toddsmith456/T-Bone-/actions/runs/47615806547) passed build/tests/privacy/signature/checksum/artifact gates. The 18-image component gallery is in [`review/renewal-phase2/index.html`](../../review/renewal-phase2/index.html). Full `BonyNavHost` route coverage remains open.
**Purpose:** evidence-first continuation of the renewal. This is distinct from the original Blueprint's canonical Phase 2 (“Landscape”), which was previously implemented and logged in `CHANGELOG.md`. No broad visual migration is included here.

## Phase 2 objective and status

Establish a deterministic route/state capture baseline before changing more UI. The new Robolectric gate captures **18 viewport compositions** from production Meadowmark composables: the feed landscape adapter and bottom navigation, feed loading skeleton, Birch room, and actual Appearance controls. It covers day/night, three densities for primary states, a scrolled feed, reduced-motion loading, and enlarged text.

**Important scope boundary:** these are real production component compositions with synthetic, non-personal fixture rows. They are not full `BonyNavHost` screenshots. No account, event, message, key, PIN, or private-note data is used. The current environment provides a JVM/Robolectric CI gate, not a running interactive device session. Therefore the full app-route/state baseline remains open; this phase must not be treated as route-complete or as visual acceptance of screens that have not actually been captured.

## CI capture matrix

Source: `app/src/test/kotlin/dev/meadowmark/PhaseTwoRouteEvidenceScreenshotTest.kt`

| Capture | Day/night | Density | State/a11y | What is real production UI |
|---|---|---|---|---|
| `phase2-feed-loaded-*` | Both | mdpi, xhdpi, xxhdpi | Loaded top-of-feed; notifications badge shown | `MeadowmarkFeedViewport`, landscape, note-surface adapter, `MeadowmarkBottomBar` |
| `phase2-feed-scrolled-*` | Both | xhdpi | Scrolled list start | Same feed adapters with non-zero initial list index |
| `phase2-feed-loading-reduced-motion-*` | Both | xhdpi | Loading, reduced motion | `MeadowmarkFeedLoadingSkeleton` in a still theme state |
| `phase2-settings-appearance-*` | Both | mdpi, xhdpi, xxhdpi | Appearance controls, default text scale | `MeadowmarkAppearanceControls` over the Birch room |
| `phase2-settings-large-text-reduced-motion-*` | Both | xhdpi | 1.3× font scale, reduced motion | Same real Appearance controls and Birch room |

The test writes to `app/build/meadowmark-shots/`; the existing workflow publishes the captures to [`ci-log-meadowmark/shots`](https://github.com/toddsmith456/T-Bone-/tree/ci-log-meadowmark/shots). The fixture text is explicitly illustrative and must not be interpreted as real app content. Initial screenshot inspection caught test-fixture defects (duplicate/overlapping header text, unspecified text color on night samples, missing landscape behind the loading skeleton, a nav shelf overlay unlike the app's column layout, and transparent parent space rendering black). Follow-up evidence commits correct the harness: explicit palette text, landscape behind loading, a weighted viewport followed by the bottom bar, and the host's page background behind transparent regions. These were fixture-only defects, not product-route findings. CI run [#84](https://github.com/toddsmith456/T-Bone-/actions/runs/47615806547) passed, and its 18 captures were copied into the local [Phase 2 gallery](../../review/renewal-phase2/index.html) for review.

## Route inventory and actual full-screen capture status

Inventory source: `app/src/main/kotlin/social/tbone/ui/BonyNavHost.kt`. A “production component capture” means the UI component above was rendered in isolation; it does not satisfy a full-screen route capture.

| Route family | Destinations in the navigation graph | Full real-route capture status | Next required evidence |
|---|---|---|---|
| Entry and feed | `onboarding`, `feed` | **Not captured** (only feed production components in a fixture composition) | Real onboarding and feed with top/bottom chrome, system insets; feed top and scrolled |
| Social | `thread/{eventId}`, `profile/{pubkey}`, `profile_edit`, `follow_lists`, `verify/{pubkey}`, `search`, `hashtag/{tag}` | **Not captured** | Deterministic test account/event fixtures; idle, loaded, scrolled, empty/error where applicable |
| Writing | `compose`, `note_editor`, `checklist_editor`, `folder/{id}`, `notes_info` | **Not captured** | Empty/editing/keyboard-visible/selection states without personal content |
| Preferences and account | `settings`, `account_management`, `relay_management`, `content_filters`, `blossom_settings`, `offline_list/{type}`, `screen_time_settings`, `home_feeds`, `add_account` | **Not captured** (Appearance component only) | Main settings plus representative subroutes; expanded/collapsed, selected, search, dialogs, large text |
| Toolbox | `toolbox`, `toolbox_settings`, `bookmarks`, `bookmarks/{folderId}`, `feed_viewer`, `steak_leaderboard`, `audio_player`, `voice`, `wallet`, `update_center`, `geohash`, `geohash_chat?code={code}`, `calendar`, `calendar_event` | **Not captured** (Phase 1 material sample is not a route) | Empty/populated/loading/error and permission/handoff states as applicable |
| Notifications | `notifications` | **Not captured** | Read/unread, filters, empty/loading, day/night |
| Integrations | `webxdc`, `webxdc_player/{appId}` | **Not captured** | Safe local fixture app and player states; no external network |
| Security and privacy | `pin_setup?duress={duress}` plus lock/signing overlays and gated account flows | **Not captured** | Only synthetic test secrets; normal, error, and confirmation states. Maintain serious/high-clarity presentation. |
| Private/decoy notes | `decoy_notes`, `decoy_note_editor`, `decoy_checklist_editor`, `decoy_folder/{id}`, `decoy_notes_info` | **Intentionally excluded from decorative captures** | Verify no private data in artifact; leave decoy treatment unthemed unless owner explicitly changes that direction |

## Accessibility and state findings

- The 1.3× font-scale capture covers only Appearance controls. It is not a large-text audit of the app.
- Reduced-motion capture covers the feed loading skeleton and theme behavior only; it does not validate every animation or system animator-scale path.
- Blur-supported and blur-fallback paths, focus/pressed/disabled states, keyboard/IME insets, narrow widths, and API 26–32 rendering are **not covered by these captures**.
- Historical boundary: the Phase 1 Settings divider issue was initially a source-level hypothesis. Renewal Phase 4 has now reopened a scoped treatment (brass only at Settings category boundaries; warm neutral row rules), but the actual Settings route is still uncaptured and the owner has not accepted the change. Do not treat its component divider capture as route-level proof.
- A separate, narrow component finding was recorded for the unselected Meadowmark Appearance radio-segment outlines: the #84 night xhdpi capture shows the 1 dp `BonyColors.Rule` outline nearly disappearing against the Birch room. Renewal Phase 3 changes only those inactive outlines to the existing `BonyColors.TextDim` role; palette tests require ≥3:1 contrast against both Birch room tones. Run #87 passed, and post-fix day/night xhdpi component images were reviewed at [`review/renewal-phase3/index.html`](../../review/renewal-phase3/index.html). This is not a full Settings-route finding; full route evidence remains open.
- Existing wording, behavior/callbacks, share-card treatment, security-screen seriousness, optional launcher-icon policy, and the `dev.meadowmark.*` engine boundary remain unchanged.

## Why full-route capture is still blocked

`BonyNavHost` selects onboarding or feed based on startup/account state and obtains route view models through Hilt. Several routes also depend on repositories, navigation arguments, and permission or account state. A fixture-free JVM screenshot cannot honestly claim to render those actual routes. The current unit-test workflow has no interactive emulator session. The next expansion should provide deterministic test-account/repository injection (or an instrumented emulator lane), then drive the actual navigation graph and capture each route/state. Do not replace these with hand-drawn lookalikes and label them real screens.

## Audit acceptance checklist

- [x] Preserve current branch state and keep work on `meadowmark`.
- [x] Add production-component screenshot gate across two palettes, densities, scroll/loading, reduced motion, and large text.
- [x] Use synthetic data only; no private/user data in screenshots.
- [x] Inventory every navigation-graph route family and call out existing visual evidence separately from full-route evidence.
- [x] Spot-check representative day/night, scrolled/loading, large-text and reduced-motion captures; correct test-harness artifacts found during review.
- [ ] Inspect every image at phone scale and record route-level product defects with source + reproduction metadata.
- [x] Publish all 18 gate images to CI diagnostics and copy them into the local review gallery.
- [ ] Establish deterministic test data and actual `BonyNavHost` route-driving coverage.
- [ ] Capture full routes/states in day/night, representative sizes, accessibility configurations, and blur/fallback modes.
- [x] Select one narrow component-level visual fix from the reviewed #84 Appearance evidence; do not generalize it into a full-route finding.
- [x] CI run #84 reached success; build, tests, privacy, signing/identity/checksum verification, and APK artifact upload passed.

**Current conclusion:** the component-evidence gate and route/state map are delivered and CI-verified. The full real-route screenshot audit is **not complete**. One explicitly scoped, component-evidence-based Phase 3 fix is underway; broad UI migration remains out of scope until deterministic route-driving and full-screen evidence exist.
