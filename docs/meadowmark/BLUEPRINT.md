# Meadowmark: T-Bone's Third Theme Engine
### Blueprint v2: locked selections, ground rules, architecture, and the 10-phase build plan

> This document **replaces** `SPRINGBONE-BLUEPRINT.md` (v1). v1 and the HTML demos were concept sketches meant to explore layout and motion. Where v1 and v2 disagree, v2 is correct.

---

## 0. What changed from v1

| Your direction | What it changes |
|---|---|
| **The graphics must be much, much better than the demos** | The demos were CSS sketches. The shipped theme uses hand-authored layered vector art, dithered gradients, baked organic textures, a true geometric morph, and GPU shaders where the device supports them. See §4. Every phase also has an art-quality gate. |
| **No cheesy wording. Writing stays exactly the same.** | **Zero changes to existing in-app text.** "Plant it", "harvest", "greenhouse picks", "the morning is quiet" and every other themed phrase from v1 are gone. Nature shows up only through materials, light, and motion. I also dropped the literal gimmicks (eggs for bookmarks, bees for relays, a scarecrow for blocks, a snail for reminders). See §3. |
| **Beautiful, but light, with no rough edges. It has to feel hyper smooth.** | There is now a performance and smoothness contract with hard frame budgets, a degrade ladder, and no layout shift from any effect. See §6. |
| **It has to be its own theme engine, completely separate from T-Bone and Youniversal** | Meadowmark is now a separate engine in its own package (`dev.meadowmark.*`). Its separation is enforced by a unit test. It does **not** add a Youniversal "look", which is what v1 proposed. See §5. |
| **New branch only, a beta APK after every phase, never commit to main, SSH key** | Done: the branch, the side-by-side build variant, branch-only CI, and a push guard are already in place. See §10. |

---

## 1. Locked selections

| Area | Choice | Source |
|---|---|---|
| Name | **Meadowmark** | your pick |
| Sky | **Morning Azure** (`#6FBDF2 → #CFEAFB`) | your pick |
| Notes in the sky | **Classic Puffy** cumulus | your pick |
| Notes in the meadow | **Mossy River Stone** | your pick |
| Icons (top and bottom rows, feed tabs) | **Jewel Garden**: saturated gradient petals with depth | your pick |
| Settings and Toolbox material | **Birch & Ivy** | your pick |
| Notifications | **Morning Dew** | your pick |
| Compose | **Birch Bark Letter** | your pick |
| Pull-to-refresh | **Rain & Rainbow** | your pick |
| Dark mode | **Spring Night** (in scope) | your pick |
| Ambient life | **Balanced** | your pick |
| Thread | Landmark root (refined, see §7) | ⭐ default |
| Morph rule | **Strict Horizon** (new, see §4.3). No cloud pixel ever appears below the horizon. | ⭐ new and recommended |
| Flower mapping | Home = Oxeye Daisy · Write = Buttercup · Notif = Bellflower · Tools = Sunflower · Conf = Hop & vine leaf. Feed tabs: Follows = Forget-me-not · Clock = Morning Glory · Suggested = Bee Balm · Global = Dandelion | ⭐ default |
| Typography | **Nunito Sans** (already bundled, so no APK weight) for content. **JetBrains Mono** stays for technical strings: keys, relay counts, hashes, the `t-bone` wordmark | ⭐ new and recommended |
| Steak leaderboard | Name unchanged. It follows the no-wording-changes rule. | rule |

---

## 2. Ground rules (non-negotiable for every phase)

1. **G1 · Art fidelity.** Everything is authored art, not CSS-style approximation. Each phase ships only after its surfaces pass the art gate in §4.5.
2. **G2 · Copy is frozen.** No existing string changes. The only new strings are the engine name and its few settings, written in the same plain voice as the current settings.
3. **G3 · Smooth and light.** Hard frame budgets. Effects never cause layout shift and never block input. The theme costs nothing when it is off.
4. **G4 · Separate engine.** `dev.meadowmark.*` never imports from `dev.youniversal.*` or `social.tbone.ui.theme.*`. Only a thin adapter layer in the app touches existing code.
5. **G5 · Process.** All work goes to the `meadowmark` branch. Main is never touched. Each completed phase produces a signed beta APK artifact.

---

## 3. Copy and tone policy

**Principle: the scenery is decorative; the interface is professional.** Labels, buttons, and messages read exactly as they do today.

| Element | v1 (removed) | v2 |
|---|---|---|
| Compose send button | "PLANT IT 🌱" | Existing label, unchanged |
| Compose progress | "SPROUTING / BUDDING / IN BLOOM" | None. The existing character counter, restyled |
| Notifications empty state | "the morning is quiet" | Existing text, unchanged |
| Profile stats | notes/plants, followers/bees | Existing labels, unchanged |
| Blossom servers | "greenhouse picks" | Existing labels, unchanged |
| Search history | "where the bees went" | Existing labels, unchanged |
| Duress PIN | gate "withers to autumn" | Identical to normal behavior. Security surfaces get no theatrics. |
| Bookmarks / relays / blocks | eggs, bees, scarecrow, nettles | Refined material treatments (§7) |

Security and privacy screens (PIN, duress, stealth, keys, wallet handoff) keep their current serious presentation. They get the Meadowmark materials and nothing playful.

---

## 4. Art direction and rendering fidelity

### 4.1 Why the demos looked the way they did
The demos were built from CSS circles, gradients, and SVG primitives because the preview has no network or asset pipeline. They were good for proving layout, spacing, and the morph timing. They are **not** the art. The real build replaces every element with the techniques below.

### 4.2 The render stack (feed)

| Layer | Technique | Fallback (API 26–32) |
|---|---|---|
| Sky | AGSL `RuntimeShader` vertical gradient with **blue-noise dithering** (removes the gradient banding visible on many OLED panels) plus a soft sun bloom | Pre-rendered dithered bitmap, rendered once per size |
| Far clouds | fbm-noise cumulus baked into an off-screen bitmap **once**, then drifted with a translate only (no per-frame noise) | Same (baking is CPU) |
| Horizon and meadow | Layered vector hills with 3 depth tones, atmospheric haze at the horizon, and a hand-shaped grass silhouette along the horizon edge (2 parallax layers) | Same |
| Ambient (Balanced) | ≤ 1 bird pass every ~20 s, 1 butterfly, ≤ 12 pollen motes from a preallocated pool | Same, or off under Reduce motion |
| Note surfaces | **Geometric morph** (§4.3) with baked organic textures, moss and lichen, and contact shadows | Same, with an alpha-dissolve seam instead of the shader seam |
| Text and content | Never transformed, blurred, or recolored by the morph. Always crisp. | — |

**Texture pipeline:** granite, moss, lichen, birch bark, and ivy are generated **procedurally offline** (no licensing issues). They are tuned by hand, baked as seamless tiles of ≤ 256 px in lossless WebP, and the whole set stays under ~400 KB. Clouds use radial-gradient volume shading and a soft underside tone. They are not flat white.

**Icons (Jewel Garden):** each flower is authored as a multi-layer `ImageVector` (petals, inner shading, specular highlight, center) on a 24-unit grid, with pixel-hinting checked at mdpi through xxxhdpi. Active state is full saturation plus a gentle spring scale from 1.00 to 1.06. Inactive state uses the same art at reduced saturation and contrast, so the bar stays colorful but calm.

### 4.3 The cloud→stone morph, done properly

- **True geometry morph.** Cloud and stone contours are both closed Catmull-Rom splines with **48 matched control points**, so the outline flows from one shape to the other. Nothing pops or crossfades between unrelated shapes.
- **Strict Horizon (new).** In v1 a whole card morphed based on its center, so a tall card could still show a cloud below the horizon. In v2, **each control point morphs based on its own screen Y**, and the surface material is masked with a soft ±60 dp seam at the horizon line. The part of a card above the horizon is cloud, and the part below is stone, **at every pixel**. A long note crossing the line becomes cloud on top and stone underneath, with the seam sliding smoothly as you scroll. This meets your requirement that clouds only ever appear on the blue part, with no exceptions.
- **Zero layout shift.** Card bounds, padding, and text never change. Only the backing surface morphs, so scrolling stays perfectly stable.
- **Per-note character.** Stone rotation (±1.5°), lump pattern, and moss placement are seeded from the event id, so each note is consistent every time you see it.
- **Settle micro-motion.** When a card fully crosses into the meadow, a ≤ 180 ms critically damped settle runs. There is no squash and no cartoon bounce. An optional, very soft haptic tick is off by default.
- **Seam.** On API 33+, an AGSL noise-threshold dissolve makes the cloud *condense* into stone. On older devices a smooth alpha seam is used.

### 4.4 Spring Night (dark)
Deep twilight indigo sky with dithered stars and a moon with real limb darkening. Notes become **moonlit clouds**: silver-white with cool shading, readable ink. Stones are pale moonstone with **faintly luminous moss**. Fireflies replace butterflies, at Balanced density. Birch & Ivy becomes a lantern-lit birch interior. Switching between day and night runs a 900 ms sky transition. **Every phase builds day and night together**, so night is never a retrofit.

### 4.5 Art gate (checked every phase)
- Screenshot tests (Roborazzi on the JVM) render every new surface in day and night at 3 densities. CI pushes them to a log branch, and I inspect them before tagging the phase.
- Checklist: no banding · no aliasing on curves · no muddy icons at mdpi · text contrast ≥ 4.5:1 everywhere (target ≥ 7:1 for body text) · no texture seams · consistent light direction (top-left sun in all art).
- You do the final art review on a real device with each phase APK.

---

## 5. Engine architecture: the third engine

```
dev.meadowmark.theme      Tokens (day/night), MeadowmarkTheme(), MeadowmarkThemeState,
                          typography, shapes, motion springs, own DataStore ("meadowmark_prefs")
dev.meadowmark.scene      Sky, meadow, horizon, ambient. Caching, shader + fallback paths
dev.meadowmark.morph      Contour generator, per-vertex morph, seam mask, texture brushes
dev.meadowmark.material   Birch, ivy, stone, moss, dew, letter-paper surfaces (Modifier-level)
dev.meadowmark.icons      Jewel Garden ImageVectors
dev.meadowmark.components Buttons, toggles, sliders, chips, sheets, dialogs, menus, toasts, fields

social.tbone.ui.meadowmark   ← the ONLY place that knows both worlds (adapters per screen)
```

**Separation contract (enforced):** a unit test, `MeadowmarkIsolationTest`, scans `dev/meadowmark/**` and fails the build if any file imports `dev.youniversal` or `social.tbone`. The engine could be lifted into its own module unchanged.

**Hooks into existing code (the complete list):**
1. `UiTheme` gets a third value: `MEADOWMARK("meadowmark", "Meadowmark", …)`.
2. `ThemeHost` gets a third branch that wraps content in `MeadowmarkTheme`.
3. A bridge mirrors Meadowmark tokens into `BonyColors`/`BonyType`, so the 200+ legacy reads look correct immediately. This is the same strategy Youniversal already uses, implemented as an adapter in the Meadowmark layer.
4. Per-screen: `if (LocalMeadowmark.current.active) MeadowmarkX(...) else <existing>`. The existing UI is left untouched.

**State (own persistence):** day / night / follow system · ambient level (Off / Sparse / Balanced / Lush) · Reduce motion (it also follows the system animator scale and Battery Saver) · accent (default Meadow Green `#3E9B4F`).

---

## 6. Performance and smoothness contract

| Budget | Target |
|---|---|
| Feed frame time, mid-range (Pixel 6a class) at 90/120 Hz | p95 ≤ 7 ms UI thread, 0 janky frames over a 30 s fling test |
| Low-end (API 26–28, 60 Hz) | p95 ≤ 14 ms, with automatic step-down |
| Allocations during scroll | **0** in draw (preallocated `Path`s, brushes, particle pools) |
| Morph work | Only for visible cards, ~5 cards × 48 points per frame |
| Scene | Background layers cached as bitmaps. Per-frame work is limited to translations. |
| APK size added | ≤ 1.5 MB total, all phases |
| Cold-start impact | ≤ 30 ms (scene baked lazily after first frame) |
| Cost when Meadowmark is off | Zero: no allocations, no composition |

**Smoothness rules:** all motion uses spring specs from one motion-token set, with no linear tweens. Every animation is interruptible and starts from its current velocity. Nothing animates on input-critical paths. Predictive back is supported. Feed→thread uses a shared-element transition: the card's surface carries over into the thread header (available with Compose 1.7, already in the BOM).

**Degrade ladder (automatic, using JankStats):** Full → shader effects off → ambient off → morph seam simplified → static scene. It steps down after sustained jank, never mid-gesture, and remembers the result per device.

---

## 7. Every screen and every tab

**Sky and meadow screens** (the scene is the background and notes morph). Home and all custom feed tabs · Hashtag · Profile notes · Feed viewer · Search results.

| Surface | Treatment |
|---|---|
| Bottom bar | A frosted cloud shelf with soft white translucency and blur (RenderEffect on API 31+, a tinted panel on older devices). 5 Jewel Garden flowers. The unread badge is a small dew bead and the update badge is a leaf bud. Labels unchanged. |
| Top bar | Wordmark unchanged. The brightness, search, and account glyphs are redrawn in Jewel style. The relay count stays plain text with a small status bead. It sits on a transparent sky with a soft fade where content scrolls under it. |
| Feed tab strip | Flower chips with existing tab names. The active chip gets a subtle petal-tinted glass pill. |
| Thread | The root note is a landmark. When it sits in the sky it is a larger cloud, and once it settles it becomes a broad flat stone. Replies follow the same Strict Horizon rule. Reply depth uses a fine ivy thread line instead of indentation bars. |
| Profile | Banner sits in a sky vignette. The avatar ring is a fine floral wreath in the accent tone. The tab strip uses flower chips, and the stats keep their existing labels. The word-fingerprint is shown as three smooth river stones. |
| Search | Field on a frosted glass pill. Results use the scene and morph. |
| Compose (Birch Bark Letter) | A full-height writing surface in real birch-bark paper texture with a deckled edge and a soft curl at the corners. Existing toolbar and buttons are restyled as birch-and-brass controls. On send, the letter folds once and lifts away (≤ 450 ms, skippable). Labels unchanged. |
| Notifications (Morning Dew) | Each notification sits on a leaf-glass card. Unread items carry a dew bead with real refraction highlights, and reading it absorbs the bead with a ripple. Filters are glass chips. Text unchanged. |
| Settings (Birch & Ivy) | Pale birch planks with natural lenticels and ivy growing along the section edges, seeded and never covering controls. Sections are carved headers. Toggles are brass and birch, sliders are polished twigs, and fields are inset birch. Every sub-screen is included: accounts, security, PIN, relays, Blossom, filters, screen time, offline lists, home feeds, update center, about. |
| Toolbox | Same Birch & Ivy material in a deeper shade. Tools are birch plaques with Jewel glyphs. The lock gate is an ivy-framed panel with a brass keypad and normal behavior. |
| Notes, checklists | Letter-paper editor (sibling of the compose surface). Folders are bound birch covers. |
| Bookmarks | Pressed-botanical album: each folder cover carries a pressed-flower motif, and saved notes are paper cards. |
| Audio, voice | Media surfaces on frosted glass over birch. The waveform is a fine grass silhouette. |
| Geohash chat | Moss-and-stone map texture behind the channel list. Chat bubbles are small stones. |
| Calendar | Birch grid. Event markers are small Jewel blossoms in the event color. |
| Wallet | Clean birch-and-brass ledger. Amounts are tabular monospace. The zap confirmation is a single soft golden shimmer. |
| Update center, steak leaderboard, follow lists, verify | Birch & Ivy material, text unchanged. |
| Decoy notes | **Deliberately unthemed.** They must look like a mundane notes app, so theming them would weaken the disguise. |
| Dialogs, sheets, menus, toasts | Organic-radius glass panels (cloud-white by day, moon-glass by night). Buttons are polished stone pills. |
| Pull-to-refresh | Rain & Rainbow: fine rain streaks plus a ripple on the horizon, then a translucent rainbow arc that fades as new notes arrive. ≤ 1.2 s, and it never blocks scrolling. |
| Onboarding, share cards, launcher icons | Scene-backed onboarding with existing text. Share cards get a Meadowmark frame. Optional launcher icons are added. |

---

## 8. The 10 phases (each one ends with a signed beta APK)

| # | Phase | Scope | What you can try in that APK |
|---|---|---|---|
| **1** | **Engine & Icons** | `dev.meadowmark.theme` (day + night tokens, state, own DataStore), `UiTheme.MEADOWMARK`, ThemeHost branch, BonyColors bridge, isolation test, Roborazzi harness, full **Jewel Garden** icon set (bottom bar, top bar, feed tabs) | Pick Meadowmark in Settings. The whole app adopts the Meadowmark palette and typography, and the flower navigation goes live. |
| **2** | **Landscape** | Sky/meadow renderer (shader + fallback), dithered gradients, horizon at center, far clouds, sun/moon, grass edge, Balanced ambient, caching, degrade ladder, Reduce motion | The living scene behind every feed |
| **3** | **The Settling** | Cloud/stone surfaces, per-vertex morph, Strict Horizon seam, textures, moss and lichen, spacing (18 dp side gutters, 20 dp between notes), settle motion, media and quotes inside cards | The signature effect, end to end |
| **4** | **Feed Chrome & Kit** | Cloud-shelf bottom bar, top bar, tab strip, Rain & Rainbow, new-notes pill, loading shimmer, reaction/zap visuals, plus the full **component kit** (dialogs, sheets, menus, toasts, fields, buttons) | The feed is finished, and every popup in the app looks native to Meadowmark |
| **5** | **Social Surfaces** | Thread (with shared-element transition), profile, profile edit, search, hashtag, follow lists, verify, account switcher, media viewer, signing overlay | Everything reachable from a note |
| **6** | **Compose & Notifications** | Birch Bark Letter (reply, quote, media, polls) and Morning Dew notifications with filters | Write and Notif tabs complete |
| **7** | **Settings** | Birch & Ivy material system, then every settings sub-screen, PIN/lock, relays, home feeds manager, onboarding | Conf tab complete |
| **8** | **Toolbox I** | Toolbox shell, lock gate, encrypted notes, editors, checklists, bookmarks, feed viewer, toolbox settings | Toolbox core complete |
| **9** | **Toolbox II & Brand** | Audio, voice, geohash, calendar, wallet, update center, steak leaderboard, share cards, launcher icons | Every screen themed |
| **10** | **Spring Night & Finish** | Night effects (stars, moon, fireflies, luminous moss), 900 ms sky transition, follow-system mode, full contrast/a11y audit, low-end perf pass, Baseline Profile update | Release-candidate quality |

**Order rationale:** phases 1–3 are the core (engine, scene, morph). Phase 4 builds the shared component kit early, so phases 5–9 go faster and stay visually consistent.

**Every phase follows the same loop:** build → screenshot tests (day/night × 3 densities) → art gate → perf check → commit tagged `[meadowmark apk] Phase N` → CI builds the signed APK → I report the artifact link and what to test.

**MANDATORY BUILD FOLLOW-THROUGH — ALWAYS MONITOR BUILDS TILL COMPLETION.** A push or queued/running check is not a completed phase. For every CI build, stay with the run until it reaches a terminal state (success or failure); check the build, privacy gate, unit tests, screenshot/art gate, signing/identity verification, and artifact upload. If any step fails, inspect CI diagnostics, make and push the needed fix, then monitor the follow-up run all the way to completion. Repeat until the signed APK artifact is successfully uploaded and verified, or report the precise blocker and do not claim the phase/artifact is complete. Never leave a build running unattended or tell the user it is done based only on a successful push or assemble step.

---

## 9. Risks

| Risk | Mitigation |
|---|---|
| Art quality judged only on device | JVM screenshots each phase plus your device review. Shader paths are verified on device. |
| Shader differences across GPUs | Shaders only on API 33+, with a pixel-identical-intent fallback. The degrade ladder covers the rest. |
| Strict Horizon on very tall notes | Seam math is per-vertex and independent of card height. Tested with 2,000-character notes. |
| Bridge gaps (legacy screens look off) | Phase 1 audits every `BonyColors` read. Unthemed screens still get correct palette and contrast. |
| Upstream main moves on | Periodic **merge from main into meadowmark** (never the reverse) so the branch stays current |

---

## 10. Branch, CI, and key protocol

- **Branch:** `meadowmark` (created locally from `Release 0.6.4`).
- **Build variant:** `meadowmark` build type, package **`social.tbone.fork.meadowmark`**, app label **"T-bone Meadowmark"**. It installs **next to** your release and beta builds, so your daily driver is never touched. The in-app updater is disabled in this variant so it can never be replaced. You will need to sign in separately on it.
- **CI:** `.github/workflows/meadowmark-beta.yml` runs **only** on pushes to `meadowmark` whose commit message contains `[meadowmark apk]`. It reuses your existing signing secrets, verifies the signing certificate and package name, runs the privacy gate and unit tests, and uploads `T-Bone-Meadowmark-phase-N-<sha>.apk` plus SHA256SUMS as an Actions artifact (90-day retention). It **never** creates a GitHub Release and never triggers Zapstore. Diagnostics go to a `ci-log-meadowmark` branch, so I can read build failures over SSH.
- **Main protection:** a local `pre-push` hook rejects any push that isn't `refs/heads/meadowmark`. Because a write deploy key can technically push to any branch, **I recommend adding a branch protection rule on `main`**. GitHub then enforces the rule itself, independent of the hook.
- **Key:** an ed25519 deploy key, generated for this repo only. The private key stays in this workspace. Only the public key is shared.

---

## 11. Defaults I'm proceeding with unless you object
1. Strict Horizon morph (§4.3)
2. Nunito Sans content + JetBrains Mono technical strings
3. Side-by-side package `social.tbone.fork.meadowmark`
4. Decoy notes stay deliberately unthemed
5. Day and night built together each phase; Phase 10 adds night effects and the final polish pass
