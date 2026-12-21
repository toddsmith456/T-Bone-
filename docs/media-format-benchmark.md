# JPEG vs WebP on-device benchmark

## What this measures

`app/src/androidTest/kotlin/social/tbone/media/ImageFormatBenchmarkTest.kt` runs Android's native bitmap encoders on the device/emulator under instrumentation. It compares JPEG and lossy WebP at quality hints 55, 70, 80, 88, and 95 across four opaque fixtures:

- deterministic photo-like gradient/texture/noise (synthetic; not a camera photo),
- screenshot-like flat UI shapes and text,
- the bundled full-color Venice illustration,
- the bundled detailed clockwork illustration.

For every fixture / format / quality it records encoded bytes, median encode and decode time over three repetitions, and sampled RGB PSNR against the input. The source images are synthetic or shipped app art; no user media is read or sent over the network. The test writes `files/media-format-benchmark.json` in the app sandbox and emits the JSON through size-bounded `TboneMediaBench` Logcat chunks. The CI extractor reassembles the chunks and rejects missing/corrupt reports rather than silently accepting partial JSON.

PSNR is included as a reproducible signal, **not** as a perceptual-quality verdict. The benchmark uses a sampled pixel grid for speed and does not yet measure SSIM, Butteraugli, peak memory, battery, output upload time, transparent-image behavior, or repeated-generation loss. A single Android emulator's codec is only a smoke-test baseline—not a substitute for physical device coverage or a consented camera-photo corpus.

## Run locally

Connect an Android device or emulator, enable USB debugging, then run from the repository root:

```bash
./gradlew :app:connectedDebugAndroidTest \\
  -Pandroid.testInstrumentationRunnerArguments.class=social.tbone.media.ImageFormatBenchmarkTest \\
  --no-configuration-cache
```

Pull the JSON report from the debug app sandbox:

```bash
adb shell run-as social.tbone.fork.debug cat files/media-format-benchmark.json > media-format-benchmark.json
```

For reliable timing, use a physical device, disable battery saver, close background-heavy apps, run on a stable thermal state, and repeat after the device cools. Keep API level, manufacturer/model, device mode, and run date with each result. Compare JPEG and WebP at similar PSNR, and inspect screenshots at 100% zoom; do **not** compare equal quality numbers as if they meant equal quality across codecs.

## CI smoke benchmark

The beta branch's **Feed geometry regression** workflow runs the image benchmark on Android API 29 and API 34 x86_64 emulators, followed by the video upload benchmark on both APIs, when a pushed commit message contains `[media benchmark]`. A `[feed regression]` run executes the existing feed tests plus the image benchmark on API 29. The workflow clears Logcat before each test, reassembles bounded JSON chunks, and validates the report before uploading. Workflow #35 passed and produced the complete image reports at [`media-format-benchmark-results.md`](media-format-benchmark-results.md), with raw JSON in [`benchmarks/`](benchmarks/). These are emulator smoke measurements, not phone-performance claims.

## Decision gate

Do not change the default upload format based on the emulator alone. Gather at least one recent lower-tier and one mid/high-tier physical Android device, add an opt-in anonymized set of representative camera photos/screenshots/transparent images (or use locally held, consented fixtures), evaluate a perceptual metric plus human visual review, and test actual MIME/format acceptance in Blossom servers and recipient clients. Then decide whether the tradeoff supports WebP by default, a compatibility fallback, or a server-side negotiated path.
