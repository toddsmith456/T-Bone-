# Video upload compression benchmark — emulator results

**Latest follow-up:** [workflow #45 metadata and real-content results](video-real-media-followup-results.md), passed on API 29 and 34. The report below preserves the earlier synthetic candidate-profile measurements from workflow #43.

## Earlier synthetic candidate-profile run (#43)

**Run:** [GitHub Actions workflow #43](https://github.com/toddsmith456/T-Bone-/actions/runs/50742675331), commit `a2e8994d4274b8e77bd962d35953b086675e4cce`
**Result:** Passed on Android API 29 and 34 x86_64 emulators. The test measured the current production path plus six benchmark-only candidate transcodes per API, three frames per quality comparison, and a small-source metadata/bypass/remux experiment.
**Production policy:** unchanged. Candidate profiles are instrumentation-only; no upload defaults or compression behavior were switched.

Raw reports: [`video-api29-workflow43.json`](benchmarks/video-api29-workflow43.json) and [`video-api34-workflow43.json`](benchmarks/video-api34-workflow43.json).

### Results at a glance

File-size change is relative to the same fixture’s source; negative means smaller. PSNR is the mean of three sampled RGB frames (min shown in parentheses). It is a diagnostic—not a perceptual-quality score. Times are single emulator measurements, not medians.

| API | Clip | Profile | Output size | Change | Avg total bitrate | Mean PSNR (min) | Prep |
|---|---|---|---:|---:|---:|---:|---:|
| 29 | 1080p motion + AAC | Current (3 Mbps request, 1080p) | 2.01 MB | −63.5% | 3.20 Mbps | 23.9 (23.8) dB | 9.69 s |
| 29 | 1080p motion + AAC | 2 Mbps request, 1080p | 1.51 MB | −72.5% | 2.41 Mbps | 23.5 (23.3) dB | 9.78 s |
| 29 | 1080p motion + AAC | 2 Mbps request, 720p max | 1.36 MB | −75.4% | 2.16 Mbps | 23.5 (23.4) dB | 7.89 s |
| 34 | 1080p motion + AAC | Current (3 Mbps request, 1080p) | 2.61 MB | −52.7% | 4.14 Mbps | 33.5 (32.4) dB | 8.47 s |
| 34 | 1080p motion + AAC | 2 Mbps request, 1080p | 2.61 MB | −52.7% | 4.14 Mbps | 33.5 (32.4) dB | 8.24 s |
| 34 | 1080p motion + AAC | 2 Mbps request, 720p max | 1.42 MB | −74.2% | 2.26 Mbps | 29.4 (29.0) dB | 6.25 s |
| 29 | Portrait 1080×1920 | Current (5 Mbps request, 720×1280 display) | 2.54 MB | −38.0% | 5.07 Mbps | 22.8 (22.4) dB | 7.41 s |
| 29 | Portrait 1080×1920 | 2 Mbps request, original resolution | 1.21 MB | −70.5% | 2.41 Mbps | 24.0 (23.4) dB | 8.59 s |
| 29 | Portrait 1080×1920 | 3 Mbps request, original resolution | 1.56 MB | −62.0% | 3.11 Mbps | 24.3 (24.2) dB | 8.82 s |
| 29 | Portrait 1080×1920 | 2 Mbps request, 720 display-height cap | 1.03 MB | −74.8% | 2.06 Mbps | 21.6 (21.0) dB | 5.62 s |
| 34 | Portrait 1080×1920 | Current (5 Mbps request, 720×1280 display) | 2.53 MB | −38.1% | 5.07 Mbps | 26.8 (26.4) dB | 5.35 s |
| 34 | Portrait 1080×1920 | 2 Mbps request, original resolution | 2.04 MB | −50.2% | 4.07 Mbps | 34.4 (32.9) dB | 6.81 s |
| 34 | Portrait 1080×1920 | 3 Mbps request, original resolution | 2.04 MB | −50.2% | 4.07 Mbps | 34.4 (32.9) dB | 7.09 s |
| 34 | Portrait 1080×1920 | 2 Mbps request, 720 display-height cap | 1.02 MB | −75.1% | 2.04 Mbps | 23.8 (22.5) dB | 4.48 s |

The flat 720p UI fixture did **not** respond to the lower requested bitrate on either API: its output remained 23.4 KB on API 29 and 31.2 KB on API 34, still about 2.8× and 3.7× the 8.5 KB source. The 2 Mbps profile changed neither size nor measured quality for this clip.

### What the profile comparison suggests

- **Resolution reduction was the most consistent size lever.** The 720p maximum-height candidate lowered the moving landscape output by a further ~9% on API 29 and ~45% on API 34 versus each API’s current output. The portrait 720-display-height output was about 1.03 MB on API 29 and 1.02 MB on API 34, around 75% below source. But it reduces portrait display size to only **406×720**, and the three-frame PSNR fell versus the higher-resolution candidates. This is a quality/resolution trade, not an automatic recommendation.
- **Lower bitrate requests were device-dependent.** The 2 Mbps request reduced the API 29 moving clip from 2.01 to 1.51 MB, but did not change the API 34 1080p output. On API 34, portrait 2 Mbps and 3 Mbps requests also produced identical size and PSNR. A requested encoder bitrate is not a reliable output-rate guarantee across codecs/APIs.
- **The lower-resolution profile was faster in these individual emulator runs**, but timings vary and only one run per profile was made. Do not infer a physical-device speedup from this.
- **Tiny-source re-encoding still expands the file.** Neither the 2 Mbps request nor the current profile helps the 8.5 KB UI fixture. A source-aware bypass/alternate path is more promising for that case than lowering its requested bitrate.
- The synthetic motion/flat-pattern fixtures cannot establish perceptual quality. PSNR differences are only a screening signal; inspect representative clips visually and use a perceptual metric before considering a resolution change.

### Small-source bypass and metadata experiment

A synthetic GPS location was injected into the small UI-style MP4, then three paths were measured:

| API | Path | Bytes | Prep time | Synthetic GPS location afterward? | Video probe |
|---|---|---:|---:|---|---|
| 29 | Copy/bypass | 9,444 | 0.34 ms | Yes | Source bytes |
| 29 | Sample-copy remux (no location re-added) | 9,414 | 25.7 ms | **No** | AVC, 1280×720 |
| 29 | Current Media3 transcode | 23,463 | 4.40 s | **Yes** | — |
| 34 | Copy/bypass | 9,452 | 0.49 ms | Yes | Source bytes |
| 34 | Sample-copy remux (no location re-added) | 9,422 | 16.0 ms | **No** | AVC, 1280×720 |
| 34 | Current Media3 transcode | 31,279 | 3.87 s | **Yes** | — |

**Important correction:** the test disproved the assumption that the current Media3 transcode strips location metadata. The synthetic GPS tag survived on both APIs. The remux experiment removed that one tested GPS tag while preserving the AVC video track and dimensions, with nearly no file-size change and much less preparation time. This only checks a synthetic location tag in these MP4 fixtures; it does not establish that remux removes every metadata key or works for all codecs, containers, audio tracks, rotations, or phones. Do not describe current transcoding as metadata-sanitizing until that is fixed and verified.

### Limits and decision gate

For workflow #43, all inputs were deterministic synthetic patterns; it had no camera footage, low-light detail, handheld motion, multi-container/codec set, repeated timing distribution, network/server test, or physical-device measurement. Workflow #45 added one public camera clip and one animated trailer, but those do not amount to broad real-world coverage. Each candidate still has one emulator repetition, requested bitrate can differ from output bitrate, and three-frame PSNR remains diagnostic only. See the [workflow #45 follow-up](video-real-media-followup-results.md) for the expanded results and remaining limits.

Keep the current production compression behavior unchanged pending review. Before choosing a lower-resolution/bitrate profile or adding a source-size-aware bypass, expand the fixture set, repeat on physical devices, compare perceptual quality and visual results, and validate Blossom upload and recipient playback compatibility. Separately, the GPS finding needs an explicit metadata-policy decision and broader tag-removal tests before any path is called “sanitized.”

## Earlier current-profile baseline

The first corrected three-fixture run was [workflow #41](https://github.com/toddsmith456/T-Bone-/actions/runs/50738521980), with raw reports preserved as [`video-api29-workflow41.json`](benchmarks/video-api29-workflow41.json) and [`video-api34-workflow41.json`](benchmarks/video-api34-workflow41.json). It established the current profile’s initial size and orientation behavior. Workflow #43 above reran the baseline alongside candidate profiles and supersedes its timing/quality sample counts.
