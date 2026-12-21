# Video upload transcode benchmark — emulator results

**Latest verified run:** [GitHub Actions workflow #41](https://github.com/toddsmith456/T-Bone-/actions/runs/50738521980)
**Commit:** `0640e0b0a9eb5b3b2f2524002f3f149d41bd713a`
**Result:** Passed on Android API 29 and API 34 x86_64 emulators. All three synthetic fixtures used the real `MediaProcessor.prepareVideoMedia(..., compress = true)` transcode path. The run took 14m 32s end-to-end, including CI setup/emulator work; individual preparation times are listed below.
**Policy:** No upload-format defaults or compression behavior were changed.

The raw reports are preserved in `docs/benchmarks/video-api29-workflow41.json` and `docs/benchmarks/video-api34-workflow41.json`.

## Results

File-size change is `(output / source) - 1`; negative means smaller. Preparation is a single measurement per fixture and includes the measured media preparation operation, not a stable median. The estimated total average bitrate is derived from total file size and duration; container overhead is included.

| API | Synthetic clip | Source → output | Size change | Total avg bitrate, source → output | Prep time | Sampled PSNR* |
|---|---|---:|---:|---:|---:|---:|
| 29 | 720p flat UI, no audio | 8,496 B → 23,433 B | **+175.8%** | 17 → 47 kbps | 6.94 s | 42.0 dB |
| 34 | 720p flat UI, no audio | 8,496 B → 31,249 B | **+267.8%** | 17 → 62 kbps | 4.98 s | 40.8 dB |
| 29 | 1080p moving pattern + AAC tone | 5,513,994 B → 2,014,146 B | **−63.5%** | 8,785 → 3,200 kbps | 11.95 s | 23.7 dB |
| 34 | 1080p moving pattern + AAC tone | 5,513,994 B → 2,607,691 B | **−52.7%** | 8,785 → 4,143 kbps | 10.50 s | 33.1 dB |
| 29 | Portrait 1080×1920 moving pattern, no audio | 4,090,451 B → 2,536,543 B | **−38.0%** | 8,181 → 5,073 kbps | 7.72 s | 22.5 dB |
| 34 | Portrait 1080×1920 moving pattern, no audio | 4,090,451 B → 2,532,733 B | **−38.1%** | 8,181 → 5,065 kbps | 6.56 s | 26.5 dB |


oindent *Single RGB frame near 1.5 seconds, aligned to the nearest source frame, with rotation normalized and source scaled to output display dimensions. Diagnostic only: not a perceptual-quality score and not representative of quality over time.

## Findings and interpretation

- **Moving 1080p:** the current transcode reduced size by 53–63% in these synthetic cases. Per-clip preparation was about 10.5–12.0 seconds for a five-second source (about 2.1–2.4× source duration).
- **Static UI/screen-recording style:** the 8.5 KB source expanded to 2.8× (API 29) or 3.7× (API 34). This is a concrete counterexample to any blanket “compression makes files smaller” claim. Re-encoding an already tiny/efficient source has a substantial size penalty.
- **Portrait orientation:** source display geometry was 1080×1920; prepared display geometry was **720×1280** on both APIs. The encoded output is stored as 1280×720 with a 90° rotation tag, yielding the correct portrait display dimensions. The benchmark now distinguishes stored dimensions from display dimensions.
- **API variation:** the same moving fixture produced a 2.01 MB output on API 29 versus 2.61 MB on API 34, and the one-frame PSNR differed materially. Emulator codec behavior varies; these results do not establish how physical devices behave.
- The workflow passed, but only one transcode repetition per clip was performed. Preparation timings are directional, not reliable device-level performance estimates.

## Limits / not yet measured

All inputs are deterministic, synthetic H.264 patterns, including a synthetic AAC tone. There is no camera footage, real screen recording, low-light detail, handheld motion, multiple codec/container coverage, repeated timing distribution, network upload, server validation, or physical-device measurement. Single-frame PSNR is useful for catching gross regressions but is not a perceptual-quality judgment. Benchmarking on physical low- and mid/high-tier phones, across more representative media, remains follow-up work.

## Current behavior and decision gate

The measured app path used the existing H.264/MP4 preparation profile. With the existing compression preference enabled, videos taller than 1280 displayed pixels are downscaled to a 1280-pixel displayed height; shorter clips are re-encoded at their existing resolution. The app requests a height-tiered video bitrate (0.8, 1.5, 3, or 5 Mbps) and AAC audio. A successful transcode is used even if the file grows; if transcoding fails, the original is used.

Keep this behavior unchanged pending review. Before any policy/default change, add privacy-safe representative camera/screen clips, repeat measurements on physical devices, assess quality across multiple timestamps (preferably with perceptual and visual review), measure repeated preparation-time distributions, and verify server size/codec/playback/rotation compatibility. Then compare the present profile with alternatives such as source-size-aware skip/fallback or configurable quality. The benchmark does not justify changing upload defaults by itself.
