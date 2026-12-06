# Meadowmark Renewal — Phase 1 Visual Audit & Birch Art Direction

**Status: Birch sample and art-gate test implemented; CI run #80 built and uploaded a signed APK; screenshot visual review and full-route evidence remain open.**
**Branch:** `meadowmark`  
**Implementation:** focused Birch material refinement only. Feed glass, broad divider migration, and unrelated routes are untouched. This checkout is based on the latest `meadowmark` branch tip; existing user working-tree changes remain isolated in the original dirty checkout.

## Phase 1 result

The latest `meadowmark` branch was inspected for routes, Meadowmark-aware UI/material entry points, divider usage, and available screenshots. A route/state inventory and source-backed issue register are below; the screenshot atlas is at [`../../review/renewal-phase1/index.html`](../../review/renewal-phase1/index.html).

The atlas distinguishes legacy reference images from the new focused Settings/Toolbox sample. A Robolectric art-gate test emits 12 Birch captures (Settings and Toolbox × day/night × mdpi/xhdpi/xxhdpi) to the Meadowmark CI screenshot folder. Phase 1 CI run [#80](https://github.com/toddsmith456/T-Bone-/actions/runs/47609266860) completed successfully: build, unit tests, privacy gate, APK identity/signature/checksum verification, and artifact upload passed. The CI screenshot folder contains generated images, but they have not yet had owner visual review. Full app-route and interaction-state screenshots remain an explicit audit gap; the art-gate images validate material composition only, not complete screens.

## Initial issue register

The material findings have focused source fixes in this phase. Screenshot-backed visual verification is pending CI output. The Settings divider and full-route findings remain audit items, not silently accepted defects.

| ID | Severity | Route / state | Finding | Evidence / reproduction | Proposed direction |
|---|---|---|---|---|---|
| MM-V01 | Major | Settings and other `birchIvyRoom` surfaces; day/night, long scroll | The prior room drew a repeated board grid every 116 dp with lenticel marks, producing the plank-wall effect the selected Birch direction rules out. Replaced in this phase by a continuous veneer gradient, fine deterministic non-tiled grain, and soft directional light. | `app/src/main/kotlin/dev/meadowmark/material/BirchIvy.kt` and the `phase1-birch-settings-*` image set; inspect generated screenshots at all palette/density combinations. Full real Settings route check remains pending. | Resolved in source for the sample. Confirm grain is visible-but-quiet and controls remain legible; keep text/control regions calm and sufficiently opaque. |
| MM-V02 | Major | Toolbox room; day/night, long scroll | The prior Toolbox backdrop repeated board seams and brass highlights. It now uses the same continuous Birch veneer, with only a subtle tonal variation for Toolbox depth; the frame brass cue is reduced. | `app/src/main/kotlin/dev/meadowmark/material/Toolroom.kt` and `phase1-birch-toolbox-*`; inspect generated screenshots and verify the family match. | Implemented in the sample; visual verification is pending CI images. |
| MM-V03 | Major | Settings main and subroutes; default/selected/expanded | The Settings source contains many standalone 1 dp `BonyColors.Rule` separators and `BonyColors.Rule` outlines, including multiple section boundaries; account management also uses stock `HorizontalDivider()` twice. These are likely leftover neutral/original-theme rules and make Settings the primary divider migration hotspot. Audit each occurrence to distinguish section separators from control borders before deciding what becomes brass. | `SettingsScreen.kt` has separator boxes at lines 241, 370, 430–584, 617, 632, 673, 821, 889, 1059, 1166, 1521, 1644–1903, and others; `AccountManagementScreen.kt:147,156`; `RelayManagementScreen.kt:340,436`; `ContentFiltersScreen.kt:162,525,628`; `OfflineListScreen.kt:130,337,481`. | Replace only meaningful group boundaries with a fine, low-alpha brass inlay; use spacing or a quiet neutral rule inside dense lists. Do not turn every row outline metallic. Keep semantic/error/focus outlines independent. |
| MM-V04 | Minor / owner-direction confirmation | Compose letter material; day/night | The available Compose letter screenshots show a very quiet, nearly featureless paper field at full-screen scale. The fine fibers/edge treatment are subtle enough that the Birch character may disappear at ordinary viewing size. This is a material-quality observation, not a contrast defect. | Copied legacy references at `review/renewal-phase1/references/compose-letter-{day,night}-xxhdpi.png`; `LetterPaper.kt` remains unchanged in Phase 1. | The new room sample applies this treatment; the independent letter-sheet material remains a later audit/migration candidate. |
| MM-V05 | Major audit gap | Feed, Settings, Toolbox, overlays, all states | The checked-in review images do not represent complete app screens. Existing Phase 6 Compose and notification fixtures are schematic material demonstrations; Phase 5 images cover landscape/feed-card material but not real feed chrome or the bottom bar. Current screenshot evidence therefore cannot validate route consistency, clipping, contrast behind controls, or interaction states. | `review/phase5/`, `review/phase6/`; screenshot fixture source `ComposeNotificationsMaterialScreenshotTest.kt`. | Generate deterministic full-route captures before any broad material migration. Include route/state metadata and pair every issue with a source screenshot and a verification screenshot. |
| MM-V06 | Major audit gap | Feed top/bottom chrome; day/night, top/scrolled | No current screenshot evidence covers the feed top bar, bottom navigation, scroll-under treatment, system insets, badge overlap, or backgrounds behind glass. | Route implementation is in `ui/meadowmark/MeadowmarkFeedChrome.kt` and `MeadowmarkNav.kt`; no corresponding real-screen baseline found in `review/`. | Capture a baseline of both bars at top and scrolled positions, under both palettes. Include scroll-under content and insets before Phase 2. |
| MM-V07 | Major audit gap | Focus, disabled, loading, empty, error, large text | The available image set does not show the requested component states or accessibility configurations. This is an evidence gap, not a claim those states are absent. | No real-route state captures in existing review atlas. | Include state-specific fixtures where practical; capture runtime-only states from a deterministic app session. Record text scale, width, density, palette, and fallback mode. |
| MM-V08 | Resolved; minor visual / accessibility | Settings → Meadowmark Appearance; unselected time-of-day and ambient-motion segments, day/night | In the #84 xhdpi Appearance component captures, the unselected 1 dp segment outlines nearly disappear against the Birch room—most clearly at night. This reduced the visual boundary between adjacent radio choices, even though labels remained readable. The baseline is a production-component composition, not a full Settings route. | Before: `review/renewal-phase2/shots/phase2-settings-appearance-night-xhdpi.png` and matching day capture. After: `review/renewal-phase3/index.html`, day/night xhdpi. | Renewal Phase 3 changes only the inactive segment outline to the already-mapped `BonyColors.TextDim`; active accent, labels, callbacks, geometry and other screens are unchanged. Palette tests enforce at least 3:1 against both Birch tones. Run #87 passed and post-fix component images were visually reviewed. Full Settings route coverage remains open. |

**Intentional exclusions / protected treatments:** share cards remain regular and unthemed; PIN, duress, stealth, signer, account-key, wallet, and recovery surfaces retain calm professional presentation; the optional Meadowmark launcher art remains only in Settings' alternative-icons area and never becomes the default. The separate `dev.meadowmark.*` engine boundary is not in scope for visual refactoring.

## Route and surface inventory

Route identifiers are taken from `app/src/main/kotlin/social/tbone/ui/BonyNavHost.kt` and the screen/component sources in `app/src/main/kotlin`. “Capture pending” means no full-screen Meadowmark baseline with route/state metadata was found in `review/`; it does **not** mean the route is missing or visually defective. Static inventory is broad; the unresolved capture gate prevents claiming visual inspection of every row.

| Area | Routes / screen families to inventory | Shared surfaces / overlays | Capture status |
|---|---|---|---|
| Entry and primary navigation | `onboarding`, `feed`, `notifications`, `settings`, `profile/{pubkey}`, `toolbox`, `steak_leaderboard` | Meadowmark host, system bars, feed top chrome, tab strip, bottom navigation, snackbar | Pending full-route captures |
| Social browsing | `thread/{eventId}`, `search`, `hashtag/{tag}`, `profile_edit`, `follow_lists`, `home_feeds`, `feed_viewer` | Note card and variants, poll, quote, media, action menu, new-notes pill, empty/loading/error | Pending |
| Writing and notes | `compose`, `notes`, `note_editor`, `checklist_editor`, `folder/{id}`, `notes_info`, `bookmarks`, `bookmarks/{folderId}` | Editor toolbar, attachment/mention pickers, note preview, folder menus/dialogs, selection and drag states | Pending |
| Preferences and account | `settings`, `content_filters`, `blossom_settings`, `offline_list/{type}`, `screen_time_settings`, `account_management`, `relay_management`, `add_account` | Settings search, category/row groups, expanded sections, accent sheet, dialogs, account switcher | Pending; highest divider priority |
| Toolbox and utilities | `audio_player`, `voice`, `wallet`, `update_center`, `toolbox_settings`, `geohash`, `geohash_chat`, `calendar`, `calendar_event`, `feed_viewer`, `steak_leaderboard` | Audio queue/about, record/permission/error states, wallet handoff, update status, geohash channel/chat, date/time/repeat/reminder pickers | Pending |
| Identity and security | `verify/{pubkey}`, `pin_setup`, screen-time lock, toolbox lock, signing overlay; startup/account gates | PIN keypad/setup/duress, signer progress/confirmation/error, sensitive account values, recovery/security dialogs | Pending; visual review only, keep serious and high-clarity |
| Conditional/private notes | `decoy_notes`, decoy note/checklist editor, decoy folder, decoy info | Private/stealth note menus and editors | Inventory only; exclude from decorative Meadowmark migration unless confirmed themed and appropriate; never expose private data in screenshots |
| Media and transient UI | image/video viewer, AI media veil/reveal, reaction picker, account switcher, wallet handoff, notification filter/summary, global dialogs/sheets/snackbars | Fullscreen, sheet, popup, confirmation, focus, dismissed/pressed states | Pending |

### Cross-product state matrix

For each applicable route/component, record at minimum: idle/loaded, scrolled, selected, pressed/focused, disabled, loading, empty, error, keyboard-visible, and dialog/sheet open. Capture day and Spring Night. At representative widths/densities, also test large font scale, reduced motion, Meadowmark off-state isolation, and (once implemented) blur-supported, blur-fallback, and stronger-transparency modes. Exclude inapplicable states explicitly rather than silently omitting them.

## Birch art direction — sample brief

The owner-selected direction is **Reimagined Birch**: a refinement of the existing botanical identity, not a rebrand. The palette already provides a coherent birch base (`birch`, `birchShade`, `bark`) for day and night. The next material sample should keep those colors but change their execution.

- **Room/backdrop:** continuous warm birch-paper/veneer impression; soft directional light; fine, faint, varied grain with no obvious repeat tile. No board grid, plank ends, prominent knots, or wallpaper effect.
- **Raised plaque/card:** calm opaque-enough birch field with a little elevation and restrained botanical/ivy detail. Let layout, not ornament, do most of the grouping.
- **Inset field/paper sheet:** clear separation from the backdrop, modest edge definition, and quiet texture. Text-entry/control areas should be nearly texture-free.
- **Brass:** reserve for a few hierarchy boundaries and purposeful details. Do not parallel every seam or outline every row.
- **Day/night:** same material identity, separately tuned for legibility and perceived depth. Preserve the existing palette and contrast floors; do not infer contrast from texture.
- **Reduced detail:** ensure no grain, linework, or motion is required to understand hierarchy or state.

### Sample approval state

The owner has already selected the Reimagined Birch direction. This phase now renders a focused Settings/Toolbox material sample in both palettes and three densities. CI screenshots will be used for visual verification; the existing letter-paper images remain legacy references and are not approval samples.

## Completion checklist

- [x] Checked current branch and working tree before work; kept existing edits and untracked `review/` content intact.
- [x] Enumerated primary `BonyNavHost` routes, conditional/private surfaces, shared components, and state categories for audit.
- [x] Created initial source-backed issue register and Reimagined Birch art-direction brief.
- [x] Added focused Settings/Toolbox Birch material samples and deterministic screenshot test (2 surfaces × 2 palettes × 3 densities).
- [x] Created an atlas separating legacy references from new phase sample output.
- [ ] Full Meadowmark route/state screenshot baseline at representative width/density in day and night.
- [ ] Screenshot-backed, route/state-complete defect atlas; every finding has screenshot and repro notes.
- [x] CI art-gate screenshots generated and published by run #80 to `ci-log-meadowmark/shots/`.
- [ ] CI Birch screenshots inspected at phone scale and linked in the atlas.
- [ ] Full real-route/day-night/state baseline and route-level defect screenshots.
- [ ] Verify Settings divider findings on rendered full Settings screens and classify group vs. dense-list rules.
- [ ] Verify suspected divider findings on rendered Settings screens and classify hierarchy vs. dense-list rules.

**Exit gate:** signed artifact and CI technical gates passed in run #80; complete visual acceptance remains pending. Local Gradle cannot resolve Hilt `2.51.1`, so CI is the authoritative runner. The 12-image art-gate output is published, but owner phone-scale review and the full app-route/state capture baseline are still open. No broad migration begins until those evidence gaps are addressed.
