# JPEG vs WebP benchmark results and upload optimization plan

**Run:** GitHub Actions workflow #35, [run page](https://github.com/toddsmith456/T-Bone-/actions/runs/50730559498)
**Source commit:** `4fa97a5f7df5e1929cc955878e260a3cb8e52786`
**Outcome:** workflow passed; both reports validated as JSON with 40 complete points each.
**Test devices:** Android emulator x86_64 on API 29 and API 34 (not physical phones).
**Current product behavior:** unchanged; regular still images are still re-encoded as JPEG and upload defaults were not modified.

## Executive readout

The encoder test now completes and captures all results. Across both emulator APIs, the **content type dominated the file-size result**:

| Fixture | API 34 at same quality hint 80 | Size delta (WebP vs JPEG) | Sampled PSNR delta | Readout |
|---|---:|---:|---:|---|
| Synthetic photo-like | 173,646 B / 187,170 B | +7.8% | +1.10 dB | WebP is 7.8% larger despite +1.10 dB; sizes cross at other quality hints. |
| Synthetic screenshot/UI | 41,396 B / 12,098 B | -70.8% | +1.61 dB | WebP is about 70.8% smaller with +1.61 dB. |
| Bundled full-color landscape | 149,357 B / 47,416 B | -68.3% | +0.10 dB | WebP is about 68.3% smaller at almost equal PSNR. |
| Bundled detailed illustration | 104,069 B / 73,502 B | -29.4% | -0.35 dB | WebP is 29.4% smaller, with a small −0.35 dB PSNR difference. |

### What this supports

- WebP is a strong **size candidate** for the tested screenshot and bundled-art fixtures, but this is still a lossy path and must be checked visually and for recipient/server support.
- The synthetic noisy photo does **not** show a stable WebP size win at matched quality hint. At hint 80 it is larger; at 95 WebP is 7.6% smaller and has +1.10 dB sampled PSNR, but both encoders are then producing much larger files.
- A quality hint is not an equal-quality setting across codecs. Compare outputs at matched visual/perceptual quality, not simply `80` vs `80`.
- WebP encoding was substantially slower on these emulators: at hint 80 on API 34, about 50–101 ms versus 4–10 ms for JPEG depending on fixture. This is emulator timing, not a handset estimate.
- Results are near-identical in size/PSNR on API 29 and 34 for these test inputs; this only suggests this test corpus behaves consistently across those Android platform paths.

## Method and completed checks

- 4 fixtures × 2 encoders × 5 quality hints × 2 APIs = **80 measurement points**.
- Quality hints: 55, 70, 80, 88, 95; 3 encode/decode repetitions per point; report stores median times.
- Captures encoded bytes, sampled RGB PSNR, median encode/decode times, fixture dimensions, device/API metadata.
- Fixtures are deterministic synthetic photo-like texture, synthetic UI screenshot, bundled color landscape, and bundled detailed illustration. **No user images are read or uploaded.**
- Added chunked Logcat output and a strict extractor that reassembles all chunks, checks JSON syntax, expected schema, API, finite numeric metrics, and all 40 points per run.
- Workflow #35 passed; its report branch records the exact source SHA. Local/CI test suite can validate extraction; the report artifact and raw data are preserved below.
- Earlier CI export attempts failed (wrong shell syntax, app-private `run-as` package issue, and a one-line Logcat truncation). Those failures are diagnosed and bypassed by the validated chunked exporter; do not treat their partial files as results.

## API 34 comparison at hint 80

| Fixture | JPEG bytes | WebP bytes | WebP size change | JPEG PSNR | WebP PSNR | JPEG encode / decode ms | WebP encode / decode ms |
|---|---:|---:|---:|---:|---:|---:|---:|
| Synthetic photo-like | 173,646 | 187,170 | +7.8% | 34.58 dB | 35.68 dB | 7.9 / 4.1 | 101.1 / 11.7 |
| Synthetic screenshot/UI | 41,396 | 12,098 | -70.8% | 43.36 dB | 44.98 dB | 4.9 / 3.1 | 50.4 / 3.5 |
| Bundled full-color landscape | 149,357 | 47,416 | -68.3% | 41.81 dB | 41.91 dB | 9.7 / 5.8 | 102.7 / 8.1 |
| Bundled detailed illustration | 104,069 | 73,502 | -29.4% | 34.63 dB | 34.28 dB | 3.9 / 2.2 | 50.1 / 5.2 |

## Full measurement tables

Units: encoded bytes; sampled PSNR in dB; median encode/decode in milliseconds. These are emulator microbenchmark measurements, not predictions for user devices.

### Android API 29 — Android SDK built for x86_64 / `generic_x86_64`

| Fixture | Codec | Hint | Bytes | PSNR dB | Encode ms | Decode ms |
|---|---|---:|---:|---:|---:|---:|
| Synthetic photo-like | jpeg | 55 | 69,719 | 32.87 | 6.54 | 3.66 |
| Synthetic photo-like | jpeg | 70 | 112,506 | 33.70 | 7.45 | 3.80 |
| Synthetic photo-like | jpeg | 80 | 173,726 | 34.58 | 10.84 | 5.95 |
| Synthetic photo-like | jpeg | 88 | 288,287 | 36.23 | 12.44 | 5.27 |
| Synthetic photo-like | jpeg | 95 | 507,109 | 39.85 | 14.32 | 8.06 |
| Synthetic photo-like | webp-lossy | 55 | 66,922 | 32.82 | 85.35 | 7.16 |
| Synthetic photo-like | webp-lossy | 70 | 114,366 | 33.77 | 92.70 | 8.94 |
| Synthetic photo-like | webp-lossy | 80 | 187,250 | 35.68 | 102.54 | 12.45 |
| Synthetic photo-like | webp-lossy | 88 | 294,054 | 38.34 | 115.31 | 17.15 |
| Synthetic photo-like | webp-lossy | 95 | 468,436 | 40.95 | 132.95 | 23.70 |
| Synthetic screenshot/UI | jpeg | 55 | 32,992 | 38.69 | 5.79 | 3.35 |
| Synthetic screenshot/UI | jpeg | 70 | 37,340 | 42.10 | 6.30 | 3.38 |
| Synthetic screenshot/UI | jpeg | 80 | 41,422 | 43.36 | 5.81 | 3.50 |
| Synthetic screenshot/UI | jpeg | 88 | 47,878 | 44.90 | 6.06 | 3.59 |
| Synthetic screenshot/UI | jpeg | 95 | 59,496 | 46.35 | 5.94 | 3.64 |
| Synthetic screenshot/UI | webp-lossy | 55 | 9,958 | 42.86 | 52.93 | 4.29 |
| Synthetic screenshot/UI | webp-lossy | 70 | 10,816 | 43.12 | 60.10 | 4.44 |
| Synthetic screenshot/UI | webp-lossy | 80 | 12,230 | 44.93 | 54.89 | 4.67 |
| Synthetic screenshot/UI | webp-lossy | 88 | 14,234 | 45.76 | 55.70 | 4.15 |
| Synthetic screenshot/UI | webp-lossy | 95 | 18,536 | 46.14 | 63.76 | 4.24 |
| Bundled full-color landscape | jpeg | 55 | 103,964 | 38.45 | 10.98 | 5.82 |
| Bundled full-color landscape | jpeg | 70 | 124,738 | 40.14 | 11.01 | 6.01 |
| Bundled full-color landscape | jpeg | 80 | 149,437 | 41.81 | 10.41 | 6.28 |
| Bundled full-color landscape | jpeg | 88 | 186,405 | 43.65 | 10.65 | 6.32 |
| Bundled full-color landscape | jpeg | 95 | 269,095 | 46.37 | 11.82 | 7.15 |
| Bundled full-color landscape | webp-lossy | 55 | 35,934 | 39.83 | 108.22 | 9.05 |
| Bundled full-color landscape | webp-lossy | 70 | 40,478 | 40.69 | 108.47 | 9.02 |
| Bundled full-color landscape | webp-lossy | 80 | 47,732 | 41.91 | 111.99 | 9.54 |
| Bundled full-color landscape | webp-lossy | 88 | 59,718 | 43.98 | 111.30 | 9.82 |
| Bundled full-color landscape | webp-lossy | 95 | 86,294 | 47.55 | 115.05 | 9.81 |
| Bundled detailed illustration | jpeg | 55 | 62,352 | 32.44 | 3.93 | 2.41 |
| Bundled detailed illustration | jpeg | 70 | 81,600 | 33.56 | 4.07 | 3.05 |
| Bundled detailed illustration | jpeg | 80 | 104,149 | 34.63 | 4.74 | 2.61 |
| Bundled detailed illustration | jpeg | 88 | 139,999 | 35.76 | 6.76 | 2.66 |
| Bundled detailed illustration | jpeg | 95 | 219,246 | 37.47 | 7.85 | 3.18 |
| Bundled detailed illustration | webp-lossy | 55 | 43,216 | 32.74 | 47.30 | 4.98 |
| Bundled detailed illustration | webp-lossy | 70 | 54,810 | 33.10 | 47.09 | 5.14 |
| Bundled detailed illustration | webp-lossy | 80 | 73,636 | 34.29 | 50.64 | 5.66 |
| Bundled detailed illustration | webp-lossy | 88 | 111,004 | 36.87 | 54.52 | 7.08 |
| Bundled detailed illustration | webp-lossy | 95 | 180,378 | 37.85 | 62.08 | 10.08 |

### Android API 34 — Android SDK built for x86_64 / `emu64x`

| Fixture | Codec | Hint | Bytes | PSNR dB | Encode ms | Decode ms |
|---|---|---:|---:|---:|---:|---:|
| Synthetic photo-like | jpeg | 55 | 69,639 | 32.87 | 8.22 | 3.45 |
| Synthetic photo-like | jpeg | 70 | 112,426 | 33.70 | 6.86 | 3.78 |
| Synthetic photo-like | jpeg | 80 | 173,646 | 34.58 | 7.90 | 4.05 |
| Synthetic photo-like | jpeg | 88 | 288,207 | 36.23 | 10.33 | 5.07 |
| Synthetic photo-like | jpeg | 95 | 507,029 | 39.85 | 13.89 | 6.44 |
| Synthetic photo-like | webp-lossy | 55 | 66,844 | 32.82 | 79.79 | 7.17 |
| Synthetic photo-like | webp-lossy | 70 | 114,286 | 33.77 | 90.03 | 8.37 |
| Synthetic photo-like | webp-lossy | 80 | 187,170 | 35.68 | 101.05 | 11.69 |
| Synthetic photo-like | webp-lossy | 88 | 293,974 | 38.34 | 113.94 | 16.33 |
| Synthetic photo-like | webp-lossy | 95 | 468,356 | 40.95 | 133.45 | 22.55 |
| Synthetic screenshot/UI | jpeg | 55 | 32,936 | 38.68 | 5.34 | 3.18 |
| Synthetic screenshot/UI | jpeg | 70 | 37,281 | 42.11 | 4.88 | 3.01 |
| Synthetic screenshot/UI | jpeg | 80 | 41,396 | 43.36 | 4.93 | 3.12 |
| Synthetic screenshot/UI | jpeg | 88 | 47,840 | 44.87 | 5.28 | 3.18 |
| Synthetic screenshot/UI | jpeg | 95 | 59,609 | 46.35 | 5.11 | 3.20 |
| Synthetic screenshot/UI | webp-lossy | 55 | 9,844 | 42.88 | 48.52 | 3.26 |
| Synthetic screenshot/UI | webp-lossy | 70 | 10,728 | 43.18 | 51.26 | 3.33 |
| Synthetic screenshot/UI | webp-lossy | 80 | 12,098 | 44.98 | 50.43 | 3.47 |
| Synthetic screenshot/UI | webp-lossy | 88 | 14,142 | 45.75 | 49.38 | 3.09 |
| Synthetic screenshot/UI | webp-lossy | 95 | 18,398 | 46.14 | 55.44 | 3.31 |
| Bundled full-color landscape | jpeg | 55 | 103,884 | 38.45 | 9.33 | 5.45 |
| Bundled full-color landscape | jpeg | 70 | 124,658 | 40.14 | 9.16 | 5.59 |
| Bundled full-color landscape | jpeg | 80 | 149,357 | 41.81 | 9.69 | 5.84 |
| Bundled full-color landscape | jpeg | 88 | 186,325 | 43.65 | 10.22 | 5.95 |
| Bundled full-color landscape | jpeg | 95 | 269,015 | 46.37 | 10.89 | 6.41 |
| Bundled full-color landscape | webp-lossy | 55 | 35,452 | 39.83 | 95.12 | 7.27 |
| Bundled full-color landscape | webp-lossy | 70 | 40,198 | 40.69 | 98.07 | 7.33 |
| Bundled full-color landscape | webp-lossy | 80 | 47,416 | 41.91 | 102.75 | 8.14 |
| Bundled full-color landscape | webp-lossy | 88 | 59,858 | 43.99 | 102.67 | 8.30 |
| Bundled full-color landscape | webp-lossy | 95 | 86,136 | 47.55 | 106.67 | 8.04 |
| Bundled detailed illustration | jpeg | 55 | 62,272 | 32.44 | 3.14 | 1.90 |
| Bundled detailed illustration | jpeg | 70 | 81,520 | 33.56 | 3.44 | 2.04 |
| Bundled detailed illustration | jpeg | 80 | 104,069 | 34.63 | 3.86 | 2.24 |
| Bundled detailed illustration | jpeg | 88 | 139,919 | 35.76 | 4.56 | 2.59 |
| Bundled detailed illustration | jpeg | 95 | 219,166 | 37.47 | 5.62 | 2.96 |
| Bundled detailed illustration | webp-lossy | 55 | 43,194 | 32.84 | 41.94 | 3.71 |
| Bundled detailed illustration | webp-lossy | 70 | 54,754 | 33.13 | 44.48 | 4.25 |
| Bundled detailed illustration | webp-lossy | 80 | 73,502 | 34.28 | 50.09 | 5.16 |
| Bundled detailed illustration | webp-lossy | 88 | 111,054 | 36.87 | 53.71 | 6.42 |
| Bundled detailed illustration | webp-lossy | 95 | 180,336 | 37.85 | 62.27 | 8.76 |

## Best way to optimize uploads

### 1. Decide what “best” means before choosing a codec

Set explicit priorities for each class of media: (a) max bytes / transfer time, (b) minimum visual quality, (c) latency and battery, (d) format reach, and (e) metadata/privacy handling. They conflict. A single “quality 88” default cannot optimize all five.

A practical policy is lexicographic: **preserve correctness and receiver compatibility first; meet a minimum quality floor second; meet a byte budget third; minimize encode latency fourth.** Make quality/size user-adjustable only if product requirements call for it.

### 2. Preserve the existing safety/correctness rules

- Keep EXIF orientation handling and metadata stripping explicit, and test that privacy behavior remains intentional.
- Keep alpha/lossless artwork and generated text art out of a lossy JPEG/WebP path; preserve transparency and crisp edges.
- Never silently flatten an animated GIF to a still image. Preserve animation or show a clear unsupported/convert choice.
- Always set MIME type and filename extension from the bytes actually encoded. Do not label WebP as JPEG.
- Retain JPEG as the compatibility fallback until actual Blossom server uploads and recipient clients have been verified for WebP.
- Preserve the current dimension safety bound while separately deciding whether 2048 px is needed for typical feed display. Resolution reduction often saves more than changing codecs.

### 3. Improve the encoder decision, not just its quality number

For a static image, normalize orientation and decode safely, then create candidates appropriate to the source class. Compare output bytes against the source and among candidates. Select only a candidate that satisfies the chosen quality floor, byte ceiling, and compatibility requirements. Avoid re-encoding if it expands the file unless metadata stripping, resizing, or format normalization is an explicit product requirement. For hard byte caps, use a bounded search (quality first, then a measured downscale step) and return a visible failure/oversize state if the cap cannot be met.

Based on this run, a reasonable **experiment**, not yet a production default, is: test WebP first for screenshot/UI and opaque illustration-like content; keep JPEG as primary candidate for photos; select by measured output and a quality/size floor, with JPEG fallback. Do not rely on heuristic content classification alone: run both candidates only where the added time/energy is acceptable, or make the selection user-configurable.

### 4. Measure the real product path before rollout

Before changing defaults, run the same corpus on at least one recent low/mid-tier physical Android phone and one modern mid/high-tier phone, plus the supported API range. Repeat each case after thermal stabilization, record cold and warm timings, peak memory, battery/energy if available, and app/UI latency. Use device model, API, encoder implementation and run date in the report. Emulator timing is not device timing.

Build a privacy-safe representative corpus with consent: camera photos (daylight, low-light/noise, foliage/detail, portraits), screenshots/text/UI, line art, transparent PNG, already-compressed JPEG/WebP, and rotated/metadata-bearing images. Keep fixtures local, remove personal identifiers, and never upload them to CI. Include multiple resolutions and source formats.

Use a perceptual metric (for example SSIM plus a validated perceptual metric such as Butteraugli where feasible) and a blinded human review at normal and 100% viewing sizes. PSNR is a signal only; this report’s PSNR is sampled every 16th pixel and can miss localized artifacts.

### 5. Check interoperability and user outcomes

Test actual upload and retrieval through the Blossom servers used by the app, including server MIME validation, advertised size limits, cache keys, thumbnails, and retrieval by recipient clients on older Android/iOS/web clients. Verify metadata and alpha/animation policy end-to-end. Test retries, cancellation, large images, decode failures, and out-of-memory pressure. Measure total perceived time including encode + upload, not just encoder CPU time.

### 6. Roll out safely

1. Keep JPEG defaults unchanged during the compatibility experiment.
2. Gate any new format behind a remote/local feature flag and retain a tested JPEG fallback.
3. Start with internal beta and a small, opt-in cohort; log only aggregate format, byte ratio, duration, device/API and failures—never image contents or identifying metadata.
4. Use explicit stop conditions: incompatible MIME/receiver failures, material visual regressions, memory/ANR increase, or encode latency above the product budget.
5. Expand only after results across the physical-device matrix meet the agreed byte/quality/latency targets. Then update the preference label and docs to accurately describe “compress,” “resize,” and “preserve original.”

## Decision

**Do not switch all uploads to WebP based on these results.** The tested WebP encoder clearly improves bytes on the screenshot and landscape-art fixtures, but does not consistently reduce noisy-photo bytes and is much slower on the emulator. Keep JPEG as current default, retain the special lossless/animated cases, and proceed to a physical-device + real-server compatibility phase. If that phase confirms support and performance, a content-class-aware candidate selection or explicit WebP opt-in is the best next production experiment.

## Limitations / what remains

- Only two x86_64 emulator API levels were run; no physical phone models or chipset encoders.
- No real camera-image corpus, no consented user corpus, and no network upload/server/client interoperability test.
- No SSIM/Butteraugli/human visual review, peak memory, power, or thermal-throttling analysis.
- Three repetitions and a single synthetic/bundled corpus per API; timing should be treated as directional.
- The benchmark compares `Bitmap.compress` and does not test camera capture pipelines, metadata preservation, color profiles, HDR, or transcoding through the actual upload service.

## Raw machine-readable results

- [`jpeg-webp-api29-workflow-35.json`](benchmarks/jpeg-webp-api29-workflow-35.json)
- [`jpeg-webp-api34-workflow-35.json`](benchmarks/jpeg-webp-api34-workflow-35.json)
- Workflow artifact: [feed-geometry-reports from run #35](https://github.com/toddsmith456/T-Bone-/actions/runs/50730559498)
- Benchmark design: [`media-format-benchmark.md`](media-format-benchmark.md)
- Existing source audit: [`media-compression-audit-2026-12-15.md`](media-compression-audit-2026-12-15.md)
