# Video upload transcode benchmark — initial emulator results

**Run:** [GitHub Actions workflow #39](https://github.com/toddsmith456/T-Bone-/actions/runs/50736451626)
**Source commit:** `5ad5a21195dd323f5ab1d7532ba0192182ba7b18`
**Result:** the instrumentation completed and exercised the actual `MediaProcessor.prepareVideoMedia(..., compress = true)` transcode path on API 29 and API 34 x86_64 emulators.
**Upload settings:** unchanged; this run measured the current profile only.

## Fixture results

File-size change is `(output / source) - 1`; negative means smaller. Preparation time includes copying/inspection/transcoding on the emulator. Each clip was run once per API, so times are directional rather than stable medians.

| API | Synthetic clip | Source → output | Size change | Prepare time | Notes |
|---|---|---:|---:|---:|---|
| 29 | 720p flat UI, no audio | 8,496 B → 23,433 B | **+175.8%** | 4.68 s | H.264/MP4 transcode; the tiny static source grew to about 2.8× its original size. |
| 34 | 720p flat UI, no audio | 8,496 B → 31,249 B | **+267.8%** | 3.99 s | H.264/MP4 transcode; grew to about 3.7× source. |
| 29 | 1080p moving pattern + AAC tone | 5,513,994 B → 2,014,146 B | **−63.5%** | 9.65 s | About 5.0 s duration; audio track remained AAC. |
| 34 | 1080p moving pattern + AAC tone | 5,513,994 B → 2,607,691 B | **−52.7%** | 8.10 s | About 5.0 s duration; audio track remained AAC. |
| 29 | Portrait 1080×1920 moving pattern | 4,090,451 B → 2,536,543 B | **−38.0%** | 5.89 s | Transcode ran; the initial report did not record rotation/display geometry, so its raw output dimensions are not enough to certify the displayed orientation. |
| 34 | Portrait 1080×1920 moving pattern | 4,090,451 B → 2,532,733 B | **−38.1%** | 5.22 s | Same orientation-reporting limitation. |

## What we can conclude now

- The current H.264/MP4 profile can substantially reduce a high-bitrate moving 1080p source: about **53–63%** smaller on these emulator runs. It took about **1.6–1.9× the clip duration** to prepare that five-second fixture.
- It does **not** ensure a smaller result. The highly static 720p fixture was only 8.5 KB to start with and expanded by roughly **2.8–3.7×** after transcoding. This exposes the product trade-off in the current policy: successful transcodes are kept even when larger, partly to ensure a normalized, metadata-stripped upload.
- API 29 and API 34 produced different output sizes for the same moving fixture (2.01 MB vs 2.61 MB). Emulator codec paths are not interchangeable, and neither result predicts a physical phone.
- The test clips are generated H.264 patterns, not representative camera footage. The single-frame sampled PSNR in this first report is **not decision-grade**: the first harness version did not include rotation metadata in its comparison, and one frame cannot characterize motion artifacts. A follow-up harness now records display dimensions/rotation and uses nearest-frame, orientation-normalized comparison. Treat the PSNR values in run #39 as diagnostic only.

## Current video behavior measured

With the existing Blossom compression preference enabled, the app transcodes to H.264/MP4. Videos taller than 1280 displayed pixels are downscaled to a 1280-pixel displayed height; shorter clips are re-encoded at their existing resolution. The app requests a height-tiered bitrate (0.8, 1.5, 3, or 5 Mbps) and AAC audio. A successful transcode is used even if it expands the source; a failed transcode falls back to the original.

## Next benchmark/decision gate

1. Verify the corrected orientation-aware frame metric and output display dimensions on both APIs; repeat the run after Gradle dependency resolution is available.
2. Add source clips that are not merely synthetic patterns—privacy-safe, locally held, representative clips spanning 720p/1080p, high motion, low light, and screen recording—and add a 4K case only where the emulator/device can decode it reliably.
3. Repeat transcodes on physical low- and mid/high-tier phones. Record thermal state, memory, encode time, dimensions, effective bitrate, and quality at several timestamps.
4. Compare current profile against candidate bitrate/resolution profiles using visual review and a perceptual metric. Confirm server limits, H.264/AAC playback, rotation, and metadata stripping.
5. Only then decide whether to keep “always transcode when enabled,” add a smaller-file policy, or expose video quality/data-saver settings. Do not claim compression guarantees until source-vs-output behavior is explicit.

The subsequent workflow #40 did not produce a video result: it stopped during Gradle plugin resolution before instrumentation ran. It was an infrastructure/dependency-fetch failure, not a benchmark result. The corrected test is being rerun.
