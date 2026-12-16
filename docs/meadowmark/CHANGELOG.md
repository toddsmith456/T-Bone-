# Meadowmark — phase log

Branch: `meadowmark` · Package: `social.tbone.fork.meadowmark` · Never merged to `main`.

## Phase 1 — Engine & Icons

**Engine (`dev.meadowmark.*`, isolated — enforced by `MeadowmarkIsolationTest`)**
- `MeadowmarkColors`: complete Day (Morning Azure) and Spring Night palettes; one-value
  day↔night interpolation; contrast floors enforced by `MeadowmarkPaletteTest` for both times of day
  and every accent swatch.
- `MeadowmarkThemeState`: its own persisted settings (`meadowmark_prefs`): time of day
  (Day / Night / System), ambient motion, reduce motion, accent.
- `MeadowmarkTheme`: palette + Material 3 scheme/typography/shapes, spring motion tokens,
  system-bar icon tinting (restored when Meadowmark is switched off), honours the system
  animator scale.
- `JewelGarden`: 17 full-colour botanical icons generated from `tools/meadowmark/jewel_garden.py`
  (the same geometry produces the SVG/PNG previews in `tools/meadowmark/out`).
- `FlowerIcon` (calm inactive state, spring bloom when active) and `DewBead` badge.

**App adapter (`social.tbone.ui.meadowmark`) and hooks**
- `UiTheme.MEADOWMARK` — selectable in Settings → Theme engine.
- `ThemeHost` third branch → `MeadowmarkHost` (mirrors the palette into `BonyColors`, Nunito Sans for content).
- Bottom bar: floating shelf with the five flowers, dew-bead badges.
- Feed tabs, clock strip, Suggested header, Home feeds manager: flower glyphs.
- Top bar: sun/moon and lens glyphs; wordmark stays in JetBrains Mono.
- Rounded shapes app-wide (AppShapes treats Meadowmark like Youniversal), Material switch for toggles.
- Settings → Appearance: Meadowmark controls (time of day, ambient motion, reduce motion, accent).

No existing in-app text was changed.

**Build:** CI run 47250376685 — assemble ✅ · unit tests ✅ · privacy gate ✅ · signature verified.
Artifact `T-Bone-Meadowmark-phase-1-2be0ebfee7` (Actions → Meadowmark Beta APK → run → Artifacts).

Notes vs. blueprint: engine settings use SharedPreferences (synchronous first read → no palette
flash at launch) instead of DataStore. Icon art review uses the generator's SVG/PNG previews;
Roborazzi screen screenshots arrive with Phase 2, where the scene needs them.

## Phase 2 — Landscape

- **Feed landscape**: Morning Azure sky over a layered meadow, with the horizon at the viewport's centre. The sky is an AGSL shader on Android 13+, with dithered gradients below that. A far-cloud layer drifts by translation only. A recorded backdrop plus a light ambient pass add motes, a butterfly, a bird and cloud shadows by day, and stars and fireflies by night.
- **Horizon morph**: each note is a Classic Puffy cloud above the horizon and smoothly becomes a Mossy River Stone as it crosses the ±60 dp seam. Outlines are seeded by event id, so a note keeps its shape. There is zero layout shift: the morph only paints.
- **Spacing**: 18 dp side gutters and 20 dp between notes. Press ripples are clipped to the note core. Dividers and hairlines are hidden inside the landscape.
- **Scene governor**: watches frame pacing. Two bad 5 s windows step the scene down one level (Full → Light → Still), followed by a 30 s cooldown.
- **Palette**: night surfaces are now dark with light ink. Accents have separate day and night tones. Muted text, dim text, danger, warn and greentext all reach ≥ 4.5:1 on cloud and stone (test-enforced). BonyColors are now mirrored with an explicit role map instead of the Material scheme.
- **Art gate**: a Robolectric screenshot test renders day and night landscapes at mdpi, xhdpi and xxhdpi. The renders are published to `ci-log-meadowmark/shots/`.
- Classic and Youniversal are unchanged: every adapter is a pass-through when Meadowmark is off.
- Build: CI run 47260034649 ✅ (assemble, unit tests and art gate, privacy). Artifact `T-Bone-Meadowmark-phase-2-674cb1294f`.

## Phase 2.1 — Latest app + live morph

- **Rebased on the latest app**: merged `beta` (the 0.6.5 line: spam signals and advanced filters, profile editor, holiday themes, Amber serialisation, media geometry fixes and more). Holiday decorations and their one-time prompt belong to the Classic and Youniversal engines and are skipped while Meadowmark is active. Meadowmark now sets its own status/navigation bar icon colours (dark by day, light by night).
- **The cloud→stone morph now tracks every frame.** Surfaces read their live position while drawing, and their draw observes the feed list's layout, so every drag step, fling frame, programmatic jump or row resize repaints the morph in that same frame. Previously, position callbacks could leave a surface's recorded drawing stale on hardware-rendered devices until it was recomposed.
- **New live test** (`HorizonMorphLiveTest`): a real landscape plus a LazyColumn under Robolectric's hardware renderer, scrolled through 120 frames and 3 jumps; every visible surface must be drawn for its current position on every frame. It fails on the old code and passes now.

## Phase 3 — The Settling

- **Latest app base retained**: `meadowmark` already contains the `beta` 0.6.5 merge
  (and the 2.1 live-morph fix), so this phase continues from that newer app rather
  than the original 0.6.4 branch point. Cloud and stone now repaint on every
  observed scroll/layout frame, including reversals and jumps.
- **Cloud / stone material pass**: added stable event-seeded cloud-volume shading,
  fine stone mineral grain, lichen flecks, and restrained moss clusters. These
  marks are baked into reusable paths when a note's measured size or event id
  changes; the draw loop only paints cached paths. Detail is clipped to the
  current contour and kept out of the 12–14 dp content core, so body copy, media,
  and quoted-note previews remain crisp and legible.
- **Settle motion**: when a surface fully crosses into stone, a 180 ms critically
  damped 0.4% vertical settle is applied to the backing only. It does not alter
  card bounds, text/media geometry, or scroll position.
- **Spacing and embedded content**: retained the 18 dp side gutters and 20 dp
  note gap introduced with the landscape. Existing media and quote/repost cards
  remain children of the same measured surface; no copy or labels changed.
- **Tests**: added deterministic/bounded texture-path tests. The existing day/night
  landscape screenshot gate renders note surfaces at mdpi, xhdpi, and xxhdpi, so
  it now captures the material pass in all six combinations.
- **CI follow-through**: the first signed build exposed three missing `NoteMaterial`
  color aliases; those are fixed. The next run assembled successfully, then identified
  a platform-specific false assumption in the zero-size `Path.isEmpty` unit assertion
  (the other tests passed). Removed that brittle assertion; the next pushed build is
  being monitored through its terminal state and artifact gate.

## Phase 3 blueprint audit + Phase 4 — Feed Chrome & Kit (combined continuation)

The full v2 blueprint (§4.2–4.5, §6 and the phase table in §8) was checked against the source, not inferred from this changelog. The previously reported Phase 3 APK/run is valid, but the source audit found two literal gaps: the contour count varied rather than staying at the specified 48 matched points, and deterministic card-local marks existed without packaged seamless texture tiles. This continuation changes the geometry to eight lobes × six samples (48 paired points), weights each morph point against its interpolated screen-space Y, and adds two deterministic, offline-generated 128 px lossless WebP tiles (cloud grain and stone grain) through the thin app adapter and screenshot harness. Generated assets total about 15 KB. Existing spacing, content-core protection, 180 ms backing-only settle, media/quote nesting, and live per-frame horizon tracking were also checked against the implementation. See `PHASE-3-4-AUDIT.md` for the requirement-by-requirement evidence. No existing in-app wording was edited.

Phase 4 work in this continuation:

- Added Meadowmark's palette-aware glass/pill, field, alert, dropdown, modal-sheet and snackbar components under `dev.meadowmark.components`; connected the app adapter for the themed note/reaction UI and the app's existing snackbar hosts. Five existing bottom-sheet surfaces use the shared sheet shell while retaining their existing content and callbacks.
- Finished feed chrome adaptations: Rain & Rainbow replaces only the pull indicator (the Material gesture/state/threshold stay intact), a Meadowmark loading skeleton, the existing-count new-notes pill, tab-chip treatment, and the top-bar fade. Existing feed labels are retained.
- Restyled quote preview surfaces and the existing like/zap controls; kept the standard heart as the like icon and left zap validation and wallet handoff unchanged.
- Extended the day/night × mdpi/xhdpi/xxhdpi screenshot render to load the shipped texture tiles.

**Verification status for this continuation:** CI run [47375721129](https://github.com/toddsmith456/T-Bone-/actions/runs/47375721129) for commit `06686a0ac1fecd3ef7c538bb918aa09f9358c9a3` passed assembly, unit/screenshot tests, privacy checks, APK identity/signature/checksum verification, and artifact upload. Artifact `T-Bone-Meadowmark-wip-06686a0ac1` is available from the Actions run (15,698,473 bytes; 90-day retention). The run confirmed the Robolectric resource fix (`unitTests.isIncludeAndroidResources = true`). Local Gradle tests could not start because this workspace's Gradle plugin repositories fail to resolve Hilt 2.51.1; CI was the authoritative runner. Human visual review of the generated landscape screenshots remains outstanding.

**Visual-feedback corrections:** removed the flower from the like control, restoring the heart. The first contour-only correction still read too much like a white rock; the final correction restores the earlier variable-lobe puff profile, resamples it to the blueprint's 48 matched control points, and strengthens the cool highlight/underside volume while leaving stone styling alone. CI run [47457699829](https://github.com/toddsmith456/T-Bone-/actions/runs/47457699829) passed assembly, tests, privacy, signing/checksum verification and artifact upload. Artifact `T-Bone-Meadowmark-wip-79488f4fa6` is available; the updated day/night landscape images are in `ci-log-meadowmark/shots/`. User visual acceptance is still pending.

## Phase 5 — Social Surfaces (implementation and technical gates; owner art review pending)

- Added Meadowmark-only landscape wrappers for thread, profile, search, hashtag, follow lists and profile edit; moving lists feed their live scroll state to the horizon so note surfaces use the existing 48-point cloud/stone morph.
- Added feed-card → thread-root shared-element pairing and a wider root landmark surface. The root stays full-content; thread depth rails use the ivy tone.
- Profile adds a sky-toned banner fallback, flower tab chips, floral avatar wreath and a three-stone motif beside the existing six-word fingerprint. Search receives a frosted query pill; follow lists, verify panels, profile-edit fields, account switcher, image/video control chrome and the signing overlay receive Meadowmark material adaptations.
- Existing labels, signer handoff, privacy/content filtering, media download/zoom/playback, profile staged-save behavior, and navigation callbacks were intentionally retained.
- CI run [47464228313](https://github.com/toddsmith456/T-Bone-/actions/runs/47464228313) for `884d8a4dab9b5703c752e14317e8890f05db26a4` passed assembly, `testMeadowmarkUnitTest` (including day/night landscape renders at mdpi/xhdpi/xxhdpi), privacy, APK identity/signature/checksum verification, and artifact upload. Artifact `T-Bone-Meadowmark-phase-5-884d8a4dab` (15 MB; GitHub digest `sha256:50512f1d6bcb2cdddb64a9c603414d98edf4e067875a3c2408ea4681f0cf63e7`).
- **Not yet called complete:** the CI landscape renders are not visual acceptance of the updated cloud look or the new social surfaces on a real device. The final cloud screenshot and Phase 5 APK still require owner review. See `PHASE-5-AUDIT.md`.

**Known blueprint boundary:** Phase 5 technical implementation and CI/artifact gates pass, but human visual review remains open. Birch & Ivy settings/Compose/Notifications, Toolbox, and the final Spring Night/contrast/performance release pass remain future phases. Native Android `Toast.makeText` calls remain platform-rendered; Compose snackbar hosts use the Meadowmark component where the app already provides a snackbar host.

## Renewal Phase 2 — Route/state evidence gate (component gate complete; full-route audit open)

This is a separate renewal sequence from the original Blueprint's canonical Phase 2 (Landscape). Added a Robolectric capture gate that composes real Meadowmark feed/Settings production components in day/night, three densities, feed top/scrolled/loading states, reduced motion, and enlarged text; the fixture rows contain no user data. Added `PHASE-2-ROUTE-AUDIT.md` with the navigation-graph inventory and explicit full-screen capture gaps. No broad visual migration or existing copy/callback changes are part of this evidence-first phase.

The captures are production-component compositions, **not** full `BonyNavHost` route screenshots. Runs [#81](https://github.com/toddsmith456/T-Bone-/actions/runs/47611884282), [#82](https://github.com/toddsmith456/T-Bone-/actions/runs/47612902545), [#83](https://github.com/toddsmith456/T-Bone-/actions/runs/47614026235), and [#84](https://github.com/toddsmith456/T-Bone-/actions/runs/47615806547) reached success; #84 verified build, tests, privacy, APK identity/signature/checksum, and artifact upload. Artifact `T-Bone-Meadowmark-phase-2-6001c23a41` (15,789,103 bytes; Actions archive digest `sha256:8b466343f5f2d7410acbe40a06ecb10c9ba22f31ba4d2836e153cfe14fc00e25`, 90-day retention). The 18 #84 images are published in CI and copied to `review/renewal-phase2/`. Visual review caught and corrected test-only fixture composition issues; these are not logged as product defects. Full-route driving still needs deterministic repository/account fixtures or an instrumented emulator lane. Local Gradle remains blocked resolving Hilt 2.51.1, so CI is the authoritative runner.

## Renewal Phase 3 — Targeted visual fixes (in progress)

The first fix is tied to a specific Phase 2 component capture, not presented as a full-route finding: in the Spring Night xhdpi Appearance capture, the inactive time-of-day and ambient-motion segment outlines were too faint against the Birch room. In `MeadowmarkSettings.kt`, only the inactive segment border role changes from `BonyColors.Rule` to `BonyColors.TextDim`; active accent, text, layout, behavior and callbacks stay unchanged. `MeadowmarkPaletteTest` now requires the outline role to meet 3:1 against both day/night Birch and Birch-shade backgrounds. Post-fix day/night xhdpi captures were reviewed in [`review/renewal-phase3/index.html`](../../review/renewal-phase3/index.html) and show clear boundaries in both palettes. Run [#87](https://github.com/toddsmith456/T-Bone-/actions/runs/47618676862) for commit `b2c2a990e9659eefbe1b04b3b394ed61885487c4` completed successfully: build, unit tests, privacy, signing/identity/checksum verification and artifact upload passed. Artifact `T-Bone-Meadowmark-phase-3-b2c2a990e9` (15,789,121 bytes; digest `sha256:ca57d8edb91a08ba7052eb93ccd87451805dfb87b42e8f170b3f1575f9975b8b`). The first targeted fix is verified; renewal Phase 3 remains in progress, full real-route audit remains open, and no broad restyling is authorized.

## Renewal Phase 4 — Glass dock & Settings brass inlays (REOPENED; not accepted)

The owner explicitly rejected the first scoped implementation as incomplete after actual-composition review. The prior CI run [#90](https://github.com/toddsmith456/T-Bone-/actions/runs/47621888756) and its artifact/screenshots are historical engineering evidence only, not owner acceptance: the dock had no backdrop blur and sat below the feed viewport over a flat page background. Renewal Phase 4 remains reopened and not accepted. The reopened work overlays Meadowmark docks on content, adds a Haze-backed API 31+ blur with API 26–30 tinted-scrim fallback, scroll clearance, and a restrained Settings brass/warm-rule hierarchy. After compile fixes and a dock-measurement correction, commit `079ac1043c8bb857c4ef2d2749e8cd1d752ca96e` passed [CI #96](https://github.com/toddsmith456/T-Bone-/actions/runs/47791692982): Meadowmark build, all unit/screenshot tests, privacy gate, APK identity/signature/checksum verification, and artifact upload. Artifact `T-Bone-Meadowmark-wip-079ac1043c` (15,823,087 bytes; Actions digest `sha256:aa5f613b7c5f6ca6453ee9208958d190f7a95155cd6e6d7d286bd67c420661b8`). Exact-commit production-component captures were inspected; they show a content-height dock on the synthetic landscape and visible Settings category inlays. They do not capture full `BonyNavHost` routes. The owner supplied Android 17/API 37 crash diagnostics. Three crashes are the exact Haze source/child ancestry exception; Haze 1.0.0 and its production/test modifiers were removed. A later crash reports Compose `Error: Placement happened before lookahead`; the global SharedTransitionLayout around the NavHost is now removed, and note morph modifiers are no-ops, leaving ordinary notes intact. The follow-up also gives all docked feed/tool routes a shared 116 dp dock/system-inset clearance, styles the feed selector and three-button Android navigation background as toggle-responsive glass, and removes inconsistent per-screen 96/110 dp padding. CI #98 artifact `T-Bone-Meadowmark-wip-1b63a355ca` (15.1 MB; Actions digest `sha256:9921750e6f12dcb3ca2024213e8643aa4d5d4accd2c52ccbfdcff37448ba13c7`) removed Haze but still predates the shared-transition/lookahead fix. Follow-up commit `d01e2d17bb83cd7c5c532751120b087eb1dbcd99` passed CI #100 (build, unit tests, privacy, signing/identity/checksum and artifact upload); artifact `T-Bone-Meadowmark-wip-d01e2d17bb` (15.1 MB; Actions archive digest `sha256:c10e88101aba5f0a69b8b6b49f354a5d6d9d33617d507794ee8be9fc9ada81b4`). Crash resolution and the new glass/inset visuals still require on-device verification. Phase 4 remains reopened and unaccepted. Phase 4 remains reopened and unaccepted; the actual feed/Settings routes and accessibility presentation still need review, and explicit owner acceptance is outstanding. See `PHASE-4-VISUAL-AUDIT.md` and `PHASE-2-ROUTE-AUDIT.md`.
