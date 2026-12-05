# Meadowmark Phase 3/4 blueprint audit

Scope checked against `BLUEPRINT.md` v2 §§2–6 and phase table §8, then compared to current source. This is a source audit, not a reading of the changelog. CI run 47393164415 passed the heart/contour correction; the subsequent puffier-cloud shading/contour adjustment still needs its own CI artifact and owner visual review.

## Phase 3 — The Settling

| Blueprint requirement | Source audit | Current continuation |
|---|---|---|
| Cloud and stone are closed contours with matched control points | `NoteContour` had a variable number of lobes/points (bounded by a large maximum), not the blueprint's exact 48. | Uses 12 compact cloud puffs × four samples (48 paired control points), with rounder top/side lobes and stricter bounds. Cloud-volume highlights and cool underside shading are stronger than the prior flat treatment; stone material and its morph contract are unchanged. |
| Per-point morph follows the point's screen Y | `NoteSurfacePainter.buildMorph` weighted by the average of the cloud and stone point Y values. | Changed to a short fixed-point solve using each interpolated point Y against the horizon seam. |
| Strict Horizon material seam, independent of card centre | A ±60 dp mask and live horizon coordinates are present; scroll/layout observation invalidates drawing during crossings. | Preserved, and the contour weight now follows the interpolated point. Existing live-morph test remains the guard. |
| Per-note stable shape and mineral/moss/lichen details | Event id seeds the contour and cached `NoteTexture` paths. | Preserved. Added seamless 128 × 128 generated cloud/stone grain tiles as a separate light texture layer. |
| Offline, seamless texture assets | No packaged texture tiles were wired into the app despite deterministic path detail. | Added `tools/meadowmark/generate_textures.py`; it deterministically writes two 128 px lossless WebP assets (about 15 KB combined) into `drawable-nodpi` (Pillow dependency is pinned in the tool requirements file). App adapter decodes once and provides the bitmaps to the isolated engine. |
| 18 dp gutters, 20 dp note gap; zero layout shift | `MeadowmarkFeed.kt` applies 18 dp horizontal and 10 dp vertical row padding; surface draw does not change measured size. | No change. |
| ≤180 ms settle only on the backing | 180 ms backing-only settle is present in `NoteSurfaceElement`. | No change. |
| Media/quotes stay inside note geometry and crisp | They remain the measured content child; the backing is drawn separately and the quote preview is nested. | No layout/content restructuring. Quote preview styling is part of Phase 4. |
| Screenshot/art gate day/night × 3 densities | `LandscapeScreenshotTest` already loops day/night and mdpi/xhdpi/xxhdpi; before this continuation it did not load packaged texture tiles. | Screenshot fixture now decodes and paints the shipped texture tiles. The CI screenshot test passed; a human visual review of the generated images remains pending. |

## Phase 4 — Feed Chrome & Kit

| Blueprint requirement | Current source coverage |
|---|---|
| Cloud-shelf navigation and transparent/fading top bar | Bottom nav now uses the shared glass surface with the existing Jewel Garden icons; feed top bar gains a soft sky fade. |
| Active feed-tab glass chip | Active tab now gets a petal-tinted rounded surface; labels are unchanged. |
| Rain & Rainbow | Custom rain/ripple/rainbow indicator uses the existing Material pull state and 80 dp threshold; native indicator remains the off-theme fallback. |
| New-notes pill and loading shimmer | Added the existing count phrasing as an overlaid pill and palette-aware skeleton; empty/loading copy was not changed. |
| Reaction/zap presentation | The existing heart remains the like control; quote material treatment, palette-aware zap dialog/field and menu styling are Meadowmark-adapted, with wallet and recipient validation flows retained. |
| Shared component kit | Added glass surface, pill button, field, alert, dropdown, modal sheet, and snackbar host components in `dev.meadowmark.components`. Existing app snackbar hosts route through a theme adapter; five sheet entry points use the shared sheet shell. Default Material components elsewhere still inherit Meadowmark's Material scheme and shapes. |

### Explicitly not claimed

- No phase beyond 4 is in this scope.
- Android system `Toast.makeText` surfaces are platform-owned; they remain platform-rendered. Existing Compose snackbar hosts have the Meadowmark treatment.
- The screenshot outputs have not yet passed a human art review in this continuation.
- CI run 47375721129 passed compilation, unit tests, signing verification, artifact upload, and checksum verification. Local Gradle could not resolve Hilt plugin 2.51.1, so its test invocation never reached compilation.
