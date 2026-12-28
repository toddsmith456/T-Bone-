# T-Bone media upload and metadata-removal blueprint

**Status:** implementation under review in T-Bone. GitHub Actions compiled and assembled the beta APK, but the first full unit-test run had one settings-search section-mapping failure. That mapping is corrected in a follow-up commit; the next CI run must pass tests and signature verification before a private artifact is available. No APK artifact has been published yet.
**Date:** 2026-12-15

## 1. Testing and evidence so far

### Named-product implementation research

Inspected Vector's published `crates/vector-core/src/image_prep.rs` and `lib.rs` (repository `VectorPrivacy/Vector`) rather than treating broad metadata-removal search results as evidence. Vector detects formats from bytes, applies bounded decoding, bakes EXIF orientation into pixels and re-encodes static images; for GIF/WebP it strips nonvisual extension/chunk data while preserving animation blocks, subject to size/dimension budgets. Its PNG path retains some color/rendering chunks, so it does not implement the stricter “remove every user-supplied ancillary/profile chunk” contract proposed here. T-Bone's current sanitizer drops those profiles/chunks and may therefore alter color rendering.

Staircase's public site does not document its image metadata-removal implementation; no implementation claim is inferred for it.

### Local image-strip smoke test

Created synthetic fixtures with:

- JPEG EXIF camera make, capture timestamp, orientation, and a JPEG comment.
- PNG text and XMP chunks, plus partial alpha transparency.

Ran an ImageMagick normalize-and-strip pass (`-auto-orient -strip`) and inspected the outputs with Pillow. Result: the JPEG EXIF/comment were absent, EXIF orientation had been baked into the dimensions (80×60 became 60×80), PNG text/XMP were absent, and alpha remained intact. The PNG encoder represented transparency through its output transparency information rather than the original RGBA mode.

**Limit:** This is a smoke test of the re-encode/strip strategy using ImageMagick, not a test of T-Bone's Android `Bitmap.compress` pipeline. It does not establish Android encoder behavior or coverage of every image container.

### Existing T-Bone video benchmark evidence

Previously recorded workflow #45 results are relevant to defaults:

- Sintel 1080p grew from 14,621,705 B to 19,320,710 B (+32.1%) on API 29 and to 24,766,728 B (+69.4%) on API 34 under the existing profile.
- A tall portrait Nexus 5X clip shrank by about 61%, but its minimum sampled PSNR was only about 12.5 dB. The lower-resolution candidates were also measured once, so they are not quality guarantees.
- A synthetic UI/no-audio video grew from 8,496 B to 23,433 B on API 29 and to 31,249 B on API 34.
- Metadata results were key- and path-specific: a synthetic GPS tag survived both bypass and Media3 transcode; Sintel date/make/model markers were absent after transcode. This does not prove general metadata scrubbing.

### Test/build availability

- Installed the Android command-line tools, platform 34, build-tools 34.0.0 and platform-tools in the workspace runner. Local full Gradle attempts were OOM-killed (runner cgroup about 1.94 GiB; Gradle reached roughly 1.3 GiB RSS). In contrast, GitHub Actions successfully compiled beta Kotlin and assembled `app-beta.apk` with the repository's signing secrets. Its first full unit-test run completed 911 tests with one failure: the new Blossom rows used an unregistered SettingsSections section. Corrected the section id from `uploads` to `blossom`; a follow-up CI result is still required.
- Compiled the Android-free sanitizer and policy sources directly with Kotlin 2.0, then ran 12 JUnit tests for JPEG/PNG/WebP/GIF cleanup, animation preservation, ISO-BMFF cleanup and video profiles: all 12 passed. This does not validate Android Bitmap/Exif behavior, Compose compilation, instrumentation or the APK.
- No stable signing keystore is present in the workspace. The beta workflow itself requires four signing secrets and verifies the expected signing fingerprint before uploading its private Actions artifact.
- Vector's focused Rust image-preparation tests could not compile here: installed `rustc` is 1.85.1, while current dependencies require up to Rust 1.89.

These limits do not establish a successful Android build, device validation, signing or artifact publication.

## 2. Proposed product behavior

### Video upload profiles

Keep the selector in the existing Blossom upload-compression settings area. Use one persisted profile with three choices:

| Profile | Default? | Maximum output display height |
| --- | --- | ---: |
| Smallest | Yes | 360p |
| Balanced | No | 480p |
| Higher quality | No | 720p |

A profile is an upper bound, not a requirement to enlarge or re-encode every clip. Sources already at or below the selected cap should pass through unchanged unless a separate size-budget rule explicitly says otherwise. For a transcode, retain it only if it is valid, within the safety ceiling, and smaller than the source. Otherwise retain the original or report a clear failure; never silently discard the user's video.

Use height-aware bitrate requests, preserve aspect ratio and rotation, and retain audio. Treat bitrate as an encoder request, not a guaranteed output. Do not apply T-Post's bridge-only 50 MB budget to ordinary picked uploads. Do not put metadata-removal claims in this profile description: Media3 did not reliably strip all tested video metadata.

### Image upload policy

1. **Privacy removal is a separate operation from size/quality compression.** The default image path strips supported embedded metadata whether or not the person selects a more compressed output.
2. **JPEG remains the default for opaque photographic images.** Preserve alpha for transparent images (PNG or WebP as appropriate); keep the optional WebP preference if product scope retains it. Do not silently flatten transparency.
3. **Normalize orientation before removing its source tag.** Read the orientation, apply it to pixels, then produce an output with normal orientation and no source EXIF.
4. **Bound input before decoding.** Detect format from magic bytes, read dimensions before pixel allocation, enforce byte, width/height, and total-pixel ceilings, then use sampled/bounded decoding on a worker dispatcher. Avoid loading arbitrarily large source files wholly into memory when the decoder can stream.
5. **Re-encode static raster images into a fresh output.** This is the strongest straightforward default for JPEG/PNG/WebP: source EXIF, GPS, IPTC, XMP, comments, thumbnails, and appended source data are not copied by the app. If a source format cannot be decoded and safely normalized, fail closed rather than falling back to original bytes.
6. **Preserve animation without preserving metadata.** For GIF and animated WebP, use tested container-aware stripping that keeps frame data, timing, disposal, and loop behavior while dropping comment/metadata application blocks. If safe cleanup cannot be verified, show an error; do not copy an unclean animation through the current GIF exception.
7. **Audit the finished bytes.** Parse the output—not just the source—and reject/redo it if a recognized source metadata block remains. Report actual output MIME/extension from the resulting file.

“Every bit” needs a precise contract. Output formats necessarily contain structural fields such as dimensions and color model; blindly deleting those would corrupt the file. For a strict privacy mode, normalize colors to sRGB and strip embedded ICC/color-profile and ancillary descriptive chunks too, accepting that some displays may render colors differently. The contract should be: **no supported user-supplied embedded metadata is emitted in a successfully prepared image**, with format structure and pixel content necessarily retained. This is not a guarantee against visible identifying content, steganography in pixels, or metadata added by a remote host after upload.

### Video and audio metadata

Do not treat image re-encoding as a universal media sanitizer. Add independent validators for MP4/container metadata and audio tags. The video path needs post-transcode inspection/removal of location and user-data atoms (or a safe remux that omits them), followed by verification. Audio requires format-aware stripping of ID3/Vorbis/MP4 tags. If an input/container cannot be made clean and verified, fail closed with an explicit explanation. Existing T-Bone results show that a successful Media3 transcode alone is insufficient.

## 3. Architecture changes

- Add a small Android-free media policy layer for profile selection, limits, and output-selection decisions; keep Android decoding/transcoding in `MediaProcessor`.
- Add a `PreparedMedia` sanitation result carrying actual MIME/extension, output size/dimensions, and a sanitation status/report (for example, metadata removed, source unchanged, or unsupported). Do not infer success from “a transcode ran.”
- Route every image upload entry point through the same preparation boundary: compose image upload, profile avatar/banner, and generated/PNG-preserving art. Review the current raw-copy branches for generated PNG and animated GIF so none bypass privacy cleanup unnoticed.
- Keep the UI selector and persisted setting in Blossom settings. Default video profile to Smallest; keep audio compression independent. Provide actionable failures rather than silently sending originals when a strict cleanup cannot be completed.
- Preserve original bytes only when the selected media policy explicitly permits it. Make privacy sanitation the default invariant; compression may be bypassed, sanitation may not.

## 4. Test plan and acceptance criteria

### Pure policy tests

- Three video profiles map to 360p/480p/720p, persisted defaults/migrations resolve to 360p, and unknown profile values fall back safely.
- No upscaling; aspect/rotation rules; valid smaller transcode selection; larger/empty/corrupt transcode fallback behavior; safety ceiling behavior.

### Image sanitizer fixtures

Build fixtures with unique marker values for:

- JPEG: EXIF GPS, make/model, serial/maker note, dates, orientation, embedded thumbnail, XMP, IPTC, COM/comment, MPF/Motion Photo payload, and bytes after EOI.
- PNG: eXIf, tEXt/zTXt/iTXt, XMP, tIME, unknown ancillary chunks, pHYs, and transparency.
- WebP: EXIF/XMP/ICCP chunks and extended-header flags.
- GIF and animated WebP: comments/application metadata, loop and timing blocks, multiple frames, and trailing bytes.
- HEIC/AVIF where Android can decode; corrupt, truncated, spoofed-extension, oversized-dimension, and decompression-bomb inputs.

Assert output format matches actual bytes; no declared supported metadata markers survive; output is upright; alpha/animation behavior matches policy; dimensions/size obey chosen budgets; and sanitizer errors never trigger a silent raw upload. Verify representative outputs with a test-only metadata inspector (ExifTool when available) in addition to internal parser tests.

### Device/instrumentation validation

On API 29 and API 34 plus at least one physical device, run the same seeded fixtures through the exact upload preparation code. Check actual prepared files and server-received bytes; compare playback/orientation, alpha, animation, output size, preparation time, and video frame quality. Repeat candidate video profiles on multiple source types; single-run emulator PSNR/bitrate observations remain diagnostic only.

## 5. Rollout sequence

1. Implement and test image cleanup as a shared upload boundary, including explicit handling for GIF, generated PNG, and unsupported types.
2. Implement the three user-picked video profiles with Smallest selected initially; preserve original-on-larger-result behavior and retain the 500 MB safety ceiling.
3. Add video/audio metadata sanitation as separate, test-gated work; keep claims conservative until real fixtures pass on supported APIs/devices.
4. Build a beta APK only after SDK/signing are available, verify signature/version and install/playback/upload behavior, then gather device feedback before changing the defaults again.
