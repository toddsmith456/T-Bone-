# Video compression follow-up: metadata and real-content fixtures

**Run:** [GitHub Actions workflow #45](https://github.com/toddsmith456/T-Bone-/actions/runs/50746707561)  
**Commit:** `49534bc1d654dfde93f79a3fe5e2abbc40962dee`  
**Result:** Passed on Android API 29 and 34 x86_64 emulators (20m 9s total). Measured five fixtures, the existing profile, eleven candidate transcodes per API, three quality samples per output, a GPS test, and a date/make/model marker test. No production upload defaults or compression behavior were changed.

Raw reports: [`video-api29-workflow45.json`](benchmarks/video-api29-workflow45.json) and [`video-api34-workflow45.json`](benchmarks/video-api34-workflow45.json). Media source attribution and licenses are in [`app/src/androidTest/assets/media-benchmark/README.md`](../app/src/androidTest/assets/media-benchmark/README.md).

## Real-content results

Size change is relative to the source. The candidate rates below are encoder *requests*; actual total average bitrate is measured from output bytes and duration and includes the container/audio. Preparation/quality values are single-run emulator observations.

| Fixture | API | Profile | Source → output | Size change | Prep | Three sampled PSNR values (dB)* |
|---|---:|---|---:|---:|---:|---:|
| Sintel 1080p H.264/AAC, 52 s | 29 | Current, 1080p | 14.62 → 19.32 MB | **+32.1%** | 73.3 s | 100, 35.95, 100 |
| Same | 29 | 2 Mbps request, 1080p | 14.62 → 13.42 MB | −8.2% | 72.7 s | 100, 33.46, 100 |
| Same | 29 | 2 Mbps request, 720p cap | 14.62 → 12.93 MB | −11.6% | 55.4 s | 100, 36.06, 100 |
| Same | 34 | Current, 1080p | 14.62 → 24.77 MB | **+69.4%** | 55.5 s | 100, 39.55, 100 |
| Same | 34 | 2 Mbps request, 1080p | 14.62 → 24.77 MB | **+69.4%** | 55.3 s | 100, 39.55, 100 |
| Same | 34 | 2 Mbps request, 720p cap | 14.62 → 13.46 MB | −7.9% | 39.4 s | 100, 38.44, 100 |
| Nexus 5X portrait camera, VP9, 4.47 s | 29 | Current, 720×1280 display | 7.99 → 3.11 MB | −61.1% | 6.45 s | 19.80, 14.88, 12.57 |
| Same | 29 | 2 Mbps request, original resolution | 7.99 → 1.29 MB | −83.8% | 8.16 s | 19.76, 14.90, 12.59 |
| Same | 29 | 2 Mbps request, 720 display-height cap | 7.99 → 1.20 MB | −84.9% | 5.04 s | 19.87, 14.96, 12.60 |
| Same | 29 | 3 Mbps request, original resolution | 7.99 → 1.87 MB | −76.7% | 8.15 s | 19.74, 14.88, 12.57 |
| Same | 34 | Current, 720×1280 display | 7.99 → 3.05 MB | −61.8% | 5.15 s | 19.84, 14.88, 12.54 |
| Same | 34 | 2 Mbps request, original resolution | 7.99 → 2.49 MB | −68.9% | 6.51 s | 19.75, 14.88, 12.54 |
| Same | 34 | 2 Mbps request, 720 display-height cap | 7.99 → 1.25 MB | −84.3% | 4.09 s | 19.91, 14.96, 12.58 |
| Same | 34 | 3 Mbps request, original resolution | 7.99 → 2.49 MB | −68.9% | 6.46 s | 19.75, 14.88, 12.54 |


oindent *For Sintel the first and last samples were byte-identical after decode, scoring 100 dB; the arithmetic mean is therefore misleading. Read the three values individually, especially the midpoint/minimum. PSNR is diagnostic only, not a perceptual-quality rating. For the camera clip, the low minima (~12.5 dB) are a reason to inspect actual frames before considering aggressive settings; do not treat this synthetic-alignment metric as a verdict on visible quality.

### What these real-content results say

- **Screening a real camera codec path worked:** the portrait Nexus 5X clip was VP9/WebM in 1080×1920; the app converted it to AVC/MP4 with portrait display orientation preserved. The current profile produced a 720×1280 display output and was about 62% smaller. The benchmark-only 2 Mbps / 720-display-height candidate was about 1.2–1.25 MB, ~84–85% smaller, but rendered at only **406×720**. Quality needs visual review before treating that as acceptable.
- **Already-compressed 1080p media can expand.** The Sintel source’s total average bitrate was ~2.24 Mbps. At the current 1080p profile it grew 32% on API 29 and 69% on API 34. The 2 Mbps request did not prevent the API 34 expansion; reducing to 720p did produce a smaller file on both APIs, but this is a resolution trade-off.
- **Results are codec/API-specific.** The same bitrate request could yield very different outputs: the API 34 Sintel 2 Mbps request matched the 3 Mbps/current output size, while the API 29 result was smaller. Treat the rate as a request, not a cross-device guarantee.
- **Preparation is significant for long clips:** one 52-second trailer transcode took about 39–73 seconds. For these emulator runs the 720p variant was faster, but this is one run per profile and not a phone-performance estimate.

## Metadata tests

The small-source experiment injected a known GPS location. The current Media3 transcode **preserved GPS on both APIs**, while the sample-copy remux omitted it. Bypass also retained it. For the 9.4 KB source, pass-through copying was ~0.5 ms and size-neutral; remux took ~11–30 ms and yielded a file about 30 bytes smaller; transcode took ~3.2–4.7 s and expanded it to about 23–31 KB.

A second source contained three deterministic QuickTime markers: capture date (`©day`), camera make (`©mak`), and model (`©mod`). All three were present in source and byte-copy output. **The current Media3 transcode and sample-copy remux both omitted those three marker strings** on both APIs. The remux took ~0.60–0.69 s on the 52-second source and reduced bytes by only ~5.7–6.0 KB. The synthetic GPS result shows that behavior is tag-specific: do not claim that transcoding either always strips or always preserves metadata. The metadata suite does not cover every MP4 atom, arbitrary user-data fields, other containers, or every device implementation.

The test does not yet prove remuxed audio playback/duration compatibility across physical devices. The measured transcoded Sintel output retained an AAC audio track and source duration on both APIs; further playback/compatibility coverage is still needed.

## Scope and limitations

This follow-up adds two openly licensed real-content fixtures: a 52-second animated H.264/AAC trailer and a 4.47-second portrait Nexus 5X camera clip (VP9, no audio), alongside three generated clips. This is better coverage than patterns alone, but it is **not** a broad camera corpus: no low-light, handheld, long 4K, 60 fps, or multiple-device camera tests. No personal media or network upload was used. All timings and profile outputs were measured once on x86_64 emulators; physical-device repetition and thermal/memory effects are still unmeasured.

**Decision:** leave production behavior unchanged. Next review the real-content frames visually, add longer/more varied consented or openly licensed camera sources, repeat on physical lower-/mid-tier phones, and validate server/client playback. Separately, treat metadata behavior as key-specific and complete the compatibility/audio checks before choosing bypass/remux behavior.
