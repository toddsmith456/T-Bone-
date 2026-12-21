# T-Bone media preparation and compression audit

**Audit date:** 2026-12-15  
**Scope:** the upload preparation code in `app/src/main/kotlin/social/tbone/media/MediaProcessor.kt`, its callers in `ComposeViewModel` and `ProfileEditViewModel`, the upload preferences, and relevant platform/competitor practices. This is a source-code audit, not a handset benchmark; no image corpus or device encoder timing study has yet been run.

## Executive summary

The app's everyday static-image path always decodes and writes a new JPEG. It does **not** compare that JPEG with the source, and without a requested byte cap it has no loop whose purpose is to make the result smaller. Consequently, “compression” currently means *re-encode, rotate from EXIF, strip source metadata, and cap decoded dimensions*—not “guarantee fewer bytes.” A small or already-optimized image, a difficult-to-encode image, or a PNG containing photographic pixels can therefore produce a larger JPEG. The default quality value of 88 is not a size limit and is not comparable between encoders.

The main findings and opportunities:

1. `blossomCompress` defaults to `true`; for static images this selects JPEG quality 88. Turning it off still re-encodes as JPEG at quality 100 and still applies the 2048-pixel decode bound. It is **not** an original-byte mode.
2. Ordinary post images pass no `maxBytes`. The quality-reduction/downscale loop is therefore bypassed. The only quality reduction/downscale-to-fit path is used when a caller supplies a cap (currently profile avatar/banner preparation passes 800 KiB).
3. Animated GIFs at or below an optional cap are copied as GIF, byte-for-byte; an over-cap GIF falls through to static JPEG conversion, losing animation. Generated art explicitly opts into copied PNG, and must remain a special case.
4. Video and audio use Media3/Android encoders. Their successful transcodes can be larger than the source and still be selected. Video uses H.264/MP4 and a requested bitrate cap; audio is opt-in AAC/M4A at a requested 64 kb/s. Encoder output and quality vary by device.
5. The most informative next step is a small, privacy-safe benchmark over representative images and videos, measuring output bytes, visual quality, time, and peak memory on low-, mid-, and high-tier devices. Then choose whether the product promise is “reasonable smaller uploads,” “strict maximum bytes,” “strip metadata,” or a combination; the implementation cannot silently promise all of them for every source.

## Current image behavior, end to end

### Callers and defaults

- The compose upload queue obtains `appSettings.blossomCompress.value` and passes it to image/video preparation. The preference defaults to **on** in `AppSettings`.
- Regular picked images are sent through `prepareImageMedia(..., maxBytes = null, compress = preference)`.
- Profile image preparation calls `prepareImageMedia` with `maxBytes = 800 * 1024` and `compress = true`.
- Generated image art sets `preservePng = true`; it is copied to app cache as PNG rather than sent through JPEG. This preserves crisp one-pixel lettering and transparency.
- GIF detection uses provider MIME or filename extension. When there is no cap, or the source is within the cap, the GIF is copied unchanged. An oversized GIF with a cap proceeds through the static-image path, which outputs JPEG and keeps only a still frame.

### Static image implementation

`prepareImageFile` does the following:

1. Reads EXIF orientation, then reads image bounds without allocating a decoded bitmap.
2. Chooses a power-of-two `inSampleSize` until the decoded width and height are each at most 2048 pixels. This limits memory and resolution; it is not adjusted to the rendered size or requested file size.
3. Decodes the sampled bitmap, applies orientation, and always writes a JPEG.
4. Uses JPEG quality **88** if compression is on, or **100** if it is off.
5. If `maxBytes` was supplied, lowers quality in steps of 8 down to 55; if still too large, tries scaled JPEGs at quality 70 with maximum dimensions descending from 1600 to 400. It fails if it still cannot satisfy the cap.
6. Returns the resulting JPEG and its pixel dimensions. The new JPEG does not retain the original EXIF block; rotation is baked into pixels.

There is no output-vs-input size comparison on the uncapped path. There is also no format-preserving path for ordinary static PNG/WebP/HEIC inputs (except the explicit generated-art `preservePng` option).

### Why the result can be bigger

- **Re-encoding is not a monotonic size operation.** A source already encoded efficiently at a lower quality may be expanded when re-encoded at JPEG 88 or 100.
- **No target means no size search.** With `maxBytes == null`, the size loop exits after the first JPEG write, regardless of whether it is larger than the input.
- **The source codec may be a better fit.** A flat-color or line-art PNG can be smaller and cleaner as PNG/WebP than as JPEG. JPEG adds ringing and can also encode this content inefficiently. Conversely, a PNG that contains a photograph can be much larger than JPEG, so the source extension alone cannot predict the result.
- **Size and resolution are different.** Re-encoding may reduce dimensions to 2048 or less, while a small original image may simply be expanded in bytes at the same pixel size. A smaller compressed file also does not imply a smaller decoded bitmap heap allocation; that is driven mainly by width × height × bytes per pixel.
- **“Quality 88” is only an encoder hint.** It is not a promised perceptual score or byte target, and values from JPEG, WebP, AVIF, or different device encoders are not directly comparable.
- **Static alpha is not retained by JPEG.** Ordinary transparent PNGs go through the JPEG path; callers that require transparency/lossless edges must use a suitable path. Generated art already uses the PNG exception.

The 800 KiB profile path has a true cap and tries quality and dimensions, but ordinary feed-post uploads do not. The cap is therefore not evidence that everyday images will shrink.

## Video, audio, and other media

### Video

When video compression is enabled, `Media3 Transformer` attempts an H.264/AAC MP4 transcode. Videos taller than 1280 display pixels are downscaled; smaller videos are re-encoded at their existing display height. The code requests a video bitrate of 5 Mb/s at height ≥1200, 3 Mb/s at ≥700, 1.5 Mb/s at ≥400, and 0.8 Mb/s below that. The encoder can adjust or fail depending on device support. A non-empty successful output is used when it remains within the 500 MiB safety ceiling and is not over 40× the source; it is not required to be smaller than the source. A failed/unsupported transcode falls back to a copied original. With the compression preference off, the video is copied unchanged. The 500 MiB value is a local safety ceiling, not a promise about a particular Blossom server's limit.

### Audio

Audio compression has its own opt-in preference (defaults off), but the general media-compression preference also enables it unless the user explicitly selects “preserve original audio.” When transcoding succeeds, audio becomes AAC in M4A at a requested 64 kb/s. Successful output is used even if it is larger. If transcoding fails, the staged original is used. “Preserve original audio” bypasses both compression preferences and keeps the source bytes.

### Other files and generated images

Arbitrary files are copied without re-encoding, with a 500 MiB safety ceiling. Generated art intentionally keeps lossless PNG. These behaviors should not be changed as part of a generic “shrink uploads” patch.

## Comparison with platform guidance and other approaches

| Approach | Useful properties | Costs / caveats | Fit for T-Bone |
|---|---|---|---|
| **Current JPEG re-encode** | Broad decoder support; can bake orientation and remove source metadata; straightforward upload MIME | No guarantee of byte savings; alpha/lossless graphics do poorly; quality 88 is a fixed guess | Keep as compatibility fallback, but size-compare and measure it |
| **WebP lossy for photos / lossless WebP for graphics** | Android has broad WebP decode support; can cover both lossy and lossless needs; Android guidance reports typical savings versus JPEG/PNG in its examples | Encoder behavior and quality remain content-dependent; transparent/lossless requirements need correct mode; server/CDN/client compatibility must be checked | Strong candidate for a device-supported alternate when the Blossom ecosystem accepts `image/webp`; benchmark before defaulting |
| **AVIF for photos** | Potentially better bytes at a similar visual target | Android 12+ decodes AVIF; platform AVIF encoding is available from Android 14 through MediaCodec, not `Bitmap.compress`; device behavior and generation compatibility vary | Candidate for an opt-in/negotiated or server-side path, not a universal immediate replacement |
| **Keep original if encoded candidate is larger** | Avoids byte expansion and avoids unnecessary generational loss | Original may retain EXIF/location metadata, transparency, animation, or a codec the receiving client cannot handle; may violate a strict cap | Only safe after a product decision and explicit metadata/format rules; otherwise try another encoder or surface “no size reduction” |
| **Target-byte encoder loop** | Can enforce an avatar/server byte cap; quality and dimensions can be searched | Repeated encodes cost CPU/time; quality/size tradeoff is content-specific; current 800 KiB path can fail for pathological sources | Keep for hard caps, but use bounded search and test edge cases |
| **Server-side adaptive negotiation** | Centralized tuning, device-independent outputs, can choose based on recipient support | Requires upload-service/CDN/client support and cache/MIME correctness; adds infrastructure | Best long-term if the media delivery stack can negotiate format safely |

**Competitor source caveat:** A Signal Android issue includes a user-reported example of an 8.34 MB photo becoming 1.13 MB and a maintainer statement that Signal transcodes media. This is evidence that another messenger may choose broad transcoding, not a controlled quality comparison or a universal Signal size rule. I did not verify the commonly repeated fixed Telegram/Signal quality-and-dimension figures against primary implementation sources, so this report deliberately does not repeat them as facts. Telegram's public Android source repository is linked below for further code-level review.

## Recommended next steps

### Option A — low-risk corrective patch (recommended first)

1. Clarify the preference wording: currently “compression off” still means JPEG quality 100 and the 2048-pixel bound, not original bytes. Either rename it to describe re-encoding/metadata stripping, or change semantics deliberately.
2. Add a size/quality guard for ordinary images: compare candidate bytes with source size and do not claim a reduction unless the candidate is smaller. Define separately what happens when metadata stripping, format normalization, or the 2048 px cap is the reason to keep a larger result.
3. Preserve the generated-art PNG and supported GIF paths; explicitly test transparency, animation, orientation, and EXIF behavior.
4. For capped images, retain a strict cap and add a clear failure/oversize message rather than silently choosing a larger artifact.

### Option B — benchmarked WebP path

Create a representative, locally sourced test corpus (photos, screenshots, line art, transparent PNG, already-small JPEG, noisy low-light photo). Compare JPEG and WebP at matched visual quality, measure bytes/time/peak memory on several Android API/device tiers, and inspect output format acceptance by Blossom servers and clients. Make WebP conditional on proven interoperability; retain JPEG fallback.

### Option C — AVIF experimentation

Prototype AVIF encoding only on supported Android/API/codec combinations, and compare it with the JPEG/WebP corpus at matched perceptual quality. Keep the current JPEG path as fallback. Consider server-side AVIF generation/negotiation if it avoids expanding the APK and makes outputs consistent.

### Option D — video/audio UX and limits

Instrument requested versus actual output bitrate, dimensions, duration, elapsed transcode time, and output/input byte ratio (without uploading media content or personal metadata). If the product promise is “smaller,” add a source-vs-output policy plus a user-visible quality/size control; if the promise is “standardize and strip metadata,” document that successful transcoding may be larger. The current code implements the latter for successful video/audio transcodes.

**Recommended decision:** start with Option A and a benchmark gate for Option B. Do not switch every upload to a new format until real Blossom-server and receiver compatibility has been tested.

**Delivery note:** the requested beta is a signed APK Actions artifact for private testing only; it is not a public GitHub release.

## References

- Android `Bitmap.CompressFormat` API: https://developer.android.com/reference/android/graphics/Bitmap.CompressFormat
- Android image-size guidance (quality tradeoffs, PNG/JPEG/WebP/AVIF): https://developer.android.com/develop/ui/views/graphics/reduce-image-sizes
- Android efficient bitmap loading and sampling: https://developer.android.com/topic/performance/graphics/load-bitmap
- Android supported media formats (platform/API availability): https://developer.android.com/media/platform/supported-formats
- Media3 Transformer customization and encoder settings: https://developer.android.com/media/media3/transformer/customization
- Signal Android primary-source repository: https://github.com/signalapp/Signal-Android
- Signal Android issue with maintainer notes on current media transcoding and a user-reported file-size example: https://github.com/signalapp/Signal-Android/issues/14898
- Telegram Android primary-source repository: https://github.com/DrKLO/Telegram

## Benchmark follow-up

A native Android instrumentation harness was added at `app/src/androidTest/kotlin/social/tbone/media/ImageFormatBenchmarkTest.kt`. Workflow #35 ran the harness on API 29 and API 34 x86_64 emulators, producing 80 complete JPEG/WebP measurements. Full results and an optimization plan are in [`docs/media-format-benchmark-results.md`](media-format-benchmark-results.md); raw reports are in [`docs/benchmarks/`](benchmarks/). The emulator data shows large WebP byte savings on the synthetic screenshot and bundled landscape artwork, but little/no stable savings on noisy photo-like content and much slower WebP encoding in this emulator environment. This is a smoke baseline, not physical-phone evidence; no default format change is recommended until representative phone, visual-quality, and Blossom/client compatibility testing is complete.

## Source files audited

- `app/src/main/kotlin/social/tbone/media/MediaProcessor.kt`
- `app/src/main/kotlin/social/tbone/media/VideoUploadPolicy.kt`
- `app/src/main/kotlin/social/tbone/ui/compose/ComposeViewModel.kt`
- `app/src/main/kotlin/social/tbone/ui/profile/ProfileEditViewModel.kt`
- `app/src/main/kotlin/social/tbone/settings/AppSettings.kt`
