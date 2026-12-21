package social.tbone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Measures current upload preparation and isolated candidate profiles on synthetic MP4 fixtures. */
@RunWith(AndroidJUnit4::class)
class VideoTranscodeBenchmarkTest {
    @Test
    fun benchmarkCurrentAndCandidateH264UploadProfiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixtures = listOf(
            Fixture("ui-720p-no-audio", "ui-720p.mp4", "720p flat UI-style screen recording, no audio"),
            Fixture("motion-1080p-audio", "motion-1080p-audio.mp4", "1080p moving test pattern with a synthetic AAC tone"),
            Fixture("portrait-1080x1920-no-audio", "portrait-1080x1920.mp4", "portrait 1080x1920 moving test pattern, no audio"),
            Fixture("sintel-1080p-audio-real-content", "sintel-trailer-1080p.mp4", "52-second CC BY 3.0 Sintel trailer; 1080p H.264 with AAC audio"),
            Fixture("labrador-portrait-camera-vp9", "labradorescence-portrait.webm", "public CC BY-SA 4.0 1080x1920 Nexus 5X camera footage, VP9, no audio"),
        )
        val currentPoints = JSONArray()
        val candidatePoints = JSONArray()
        val metadataExperiments = JSONArray()

        for (fixture in fixtures) {
            val copiedAsset = copyAsset(context, fixture.asset)
            val input = if (fixture.trimDurationMs != null) {
                val trimmed = File(context.cacheDir, "video-benchmark-trimmed-${UUID.randomUUID()}.mp4")
                remuxMp4(
                    source = copiedAsset,
                    destination = trimmed,
                    location = null,
                    maximumDurationUs = fixture.trimDurationMs * 1_000L,
                )
                copiedAsset.delete()
                trimmed
            } else copiedAsset
            try {
                val sourceInfo = probe(input)
                if (fixture.name == "sintel-1080p-audio-real-content") {
                    val markers = testMetadataMarkerPresence(input)
                    for (key in listOf("capture_date", "camera_make", "camera_model")) {
                        assertTrue("Sintel fixture is missing the injected $key tag", markers.getBoolean(key))
                    }
                }
                val prepared = measureCurrentProfile(context, input)
                try {
                    val outputInfo = probe(prepared.file)
                    currentPoints.put(
                        measurementJson(
                            fixture = fixture,
                            profileName = "current-production-profile",
                            input = input,
                            output = prepared.file,
                            sourceInfo = sourceInfo,
                            outputInfo = outputInfo,
                            prepareMs = prepared.prepareMs,
                            usedTranscode = prepared.file.name.startsWith("tbone_video_comp_"),
                            quality = sampledPsnr(input, prepared.file, sourceInfo, outputInfo),
                        ),
                    )
                } finally {
                    prepared.file.delete()
                }

                for (profile in candidateProfiles(sourceInfo.displayHeight)) {
                    val started = SystemClock.elapsedRealtimeNanos()
                    val output = checkNotNull(
                        withContext(Dispatchers.Main) {
                            MediaProcessor.transcodeVideoForBenchmark(
                                context = context,
                                uri = Uri.fromFile(input),
                                sourceDisplayHeight = sourceInfo.displayHeight,
                                maximumDisplayHeight = profile.maximumDisplayHeight,
                                targetBitrateBps = profile.targetBitrateBps,
                            )
                        },
                    ) { "Candidate ${profile.name} returned no output for ${fixture.name}" }
                    val prepareMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                    try {
                        val outputInfo = probe(output)
                        candidatePoints.put(
                            measurementJson(
                                fixture = fixture,
                                profileName = profile.name,
                                input = input,
                                output = output,
                                sourceInfo = sourceInfo,
                                outputInfo = outputInfo,
                                prepareMs = prepareMs,
                                usedTranscode = true,
                                quality = sampledPsnr(input, output, sourceInfo, outputInfo),
                            ).put("target_bitrate_bps", profile.targetBitrateBps)
                                .put("maximum_display_height", profile.maximumDisplayHeight),
                        )
                    } finally {
                        output.delete()
                    }
                }

                if (fixture.name == "ui-720p-no-audio") {
                    metadataExperiments.put(runSmallSourceMetadataExperiment(context, input))
                }
                if (fixture.name == "sintel-1080p-audio-real-content") {
                    metadataExperiments.put(runMarkerRemuxExperiment(input))
                }
            } finally {
                input.delete()
            }
        }

        val report = JSONObject()
            .put("schema", SCHEMA)
            .put("started_at_epoch_ms", System.currentTimeMillis())
            .put("device_manufacturer", Build.MANUFACTURER)
            .put("device_model", Build.MODEL)
            .put("device", Build.DEVICE)
            .put("android_api", Build.VERSION.SDK_INT)
            .put("transcode_repetitions", 1)
            .put("quality_metric_note", "Three sampled RGB PSNR frames near 0.5s, midpoint, and 0.5s before end; nearest source frame; rotation normalized and source resized to output display dimensions. Mean/min are diagnostics, not perceptual-quality scores.")
            .put("fixtures_note", "Three deterministic synthetic clips plus two openly licensed real-content fixtures (52-second Sintel trailer and portrait Nexus 5X footage); no user media or network upload. The Sintel source has deterministic test date/make/model tags. Candidate profiles are benchmark-only; production upload policy is unchanged. See the fixture README for attribution and licenses.")
            .put("points", currentPoints)
            .put("candidate_points", candidatePoints)
            .put("small_source_metadata_experiments", metadataExperiments)

        val reportFile = File(context.filesDir, REPORT_FILENAME)
        reportFile.writeText(report.toString(2))
        emitReportChunks(report.toString())
        Log.i(TAG, "Full video benchmark report written to ${reportFile.absolutePath}")
        assertEquals("all synthetic and real-content video fixtures should be measured", fixtures.size, currentPoints.length())
        assertEquals("candidate profile matrix should be measured", expectedCandidateCount(sourceHeights = listOf(720, 1080, 1920, 1080, 1920)), candidatePoints.length())
        assertEquals("metadata experiments should cover GPS and date/make/model tags", 2, metadataExperiments.length())
        assertTrue("benchmark should produce a nonempty report", currentPoints.length() > 0)
    }

    private suspend fun measureCurrentProfile(context: Context, input: File): TimedFile {
        val started = SystemClock.elapsedRealtimeNanos()
        val prepared = checkNotNull(
            withContext(Dispatchers.Main) {
                MediaProcessor.prepareVideoMedia(context, Uri.fromFile(input), compress = true)
            },
        ) { "Current video preparation returned no result for ${input.name}" }
        return TimedFile(prepared.file, (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0)
    }

    private fun candidateProfiles(sourceDisplayHeight: Int): List<CandidateProfile> = buildList {
        add(CandidateProfile("2mbps-original-resolution", sourceDisplayHeight.coerceAtLeast(1), 2_000_000))
        if (sourceDisplayHeight > 720) {
            add(CandidateProfile("2mbps-720p-display-height-cap", 720, 2_000_000))
        }
        // Portrait's current tier is 5 Mbps; measure the intermediate 3 Mbps choice too.
        if (sourceDisplayHeight > 1280) {
            add(CandidateProfile("3mbps-original-resolution", sourceDisplayHeight, 3_000_000))
        }
    }

    private fun expectedCandidateCount(sourceHeights: List<Int>): Int =
        sourceHeights.sumOf { candidateProfiles(it).size }

    private fun measurementJson(
        fixture: Fixture,
        profileName: String,
        input: File,
        output: File,
        sourceInfo: VideoInfo,
        outputInfo: VideoInfo,
        prepareMs: Double,
        usedTranscode: Boolean,
        quality: QualityResult,
    ): JSONObject {
        val ratio = output.length().toDouble() / input.length().coerceAtLeast(1L)
        return JSONObject()
            .put("fixture", fixture.name)
            .put("fixture_note", fixture.note)
            .put("profile", profileName)
            .put("source_bytes", input.length())
            .put("source_duration_ms", sourceInfo.durationMs)
            .put("source_width", sourceInfo.width)
            .put("source_height", sourceInfo.height)
            .put("source_display_width", sourceInfo.displayWidth)
            .put("source_display_height", sourceInfo.displayHeight)
            .put("source_rotation_degrees", sourceInfo.rotationDegrees)
            .put("source_total_avg_bitrate_bps", averageBitrate(input.length(), sourceInfo.durationMs))
            .put("source_video_mime", sourceInfo.videoMime)
            .put("source_video_bitrate", sourceInfo.videoBitrate)
            .put("source_audio_mime", sourceInfo.audioMime ?: "none")
            .put("source_audio_bitrate", sourceInfo.audioBitrate)
            .put("source_location_tag_present", !locationMetadata(input).isNullOrBlank())
            .put("source_test_metadata_markers", testMetadataMarkerPresence(input))
            .put("output_bytes", output.length())
            .put("output_duration_ms", outputInfo.durationMs)
            .put("output_width", outputInfo.width)
            .put("output_height", outputInfo.height)
            .put("output_display_width", outputInfo.displayWidth)
            .put("output_display_height", outputInfo.displayHeight)
            .put("output_rotation_degrees", outputInfo.rotationDegrees)
            .put("output_total_avg_bitrate_bps", averageBitrate(output.length(), outputInfo.durationMs))
            .put("output_video_mime", outputInfo.videoMime)
            .put("output_video_bitrate", outputInfo.videoBitrate)
            .put("output_audio_mime", outputInfo.audioMime ?: "none")
            .put("output_audio_bitrate", outputInfo.audioBitrate)
            .put("output_location_tag_present", !locationMetadata(output).isNullOrBlank())
            .put("output_test_metadata_markers", testMetadataMarkerPresence(output))
            .put("prepared_display_width", outputInfo.displayWidth)
            .put("prepared_display_height", outputInfo.displayHeight)
            .put("prepared_mime", "video/mp4")
            .put("prepared_extension", "mp4")
            .put("used_transcode", usedTranscode)
            .put("output_to_source_size_ratio", ratio)
            .put("size_change_percent", (ratio - 1.0) * 100.0)
            .put("prepare_wall_ms", prepareMs)
            .put("sampled_psnr_db", quality.meanDb)
            .put("sampled_psnr_min_db", quality.minDb)
            .put("sampled_psnr_samples_db", JSONArray(quality.valuesDb))
            .put("quality_sample_times_ms", JSONArray(quality.timesMs))
    }

    /** Compare bypass, fresh transcode, and a sample-copy remux using a synthetic GPS tag. */
    private suspend fun runSmallSourceMetadataExperiment(context: Context, cleanSource: File): JSONObject {
        val taggedSource = File(context.cacheDir, "video-benchmark-tagged-${UUID.randomUUID()}.mp4")
        val bypassCopy = File(context.cacheDir, "video-benchmark-bypass-${UUID.randomUUID()}.mp4")
        val remuxed = File(context.cacheDir, "video-benchmark-remux-${UUID.randomUUID()}.mp4")
        var transcoded: File? = null
        try {
            remuxMp4(cleanSource, taggedSource, location = 37.421998f to -122.084000f)
            val sourceLocation = locationMetadata(taggedSource)
            check(!sourceLocation.isNullOrBlank()) { "Synthetic source GPS metadata was not readable on API ${Build.VERSION.SDK_INT}" }

            val bypassStarted = SystemClock.elapsedRealtimeNanos()
            taggedSource.copyTo(bypassCopy, overwrite = true)
            val bypassMs = (SystemClock.elapsedRealtimeNanos() - bypassStarted) / 1_000_000.0

            val remuxStarted = SystemClock.elapsedRealtimeNanos()
            remuxMp4(taggedSource, remuxed, location = null)
            val remuxMs = (SystemClock.elapsedRealtimeNanos() - remuxStarted) / 1_000_000.0

            val transcodeStarted = SystemClock.elapsedRealtimeNanos()
            transcoded = withContext(Dispatchers.Main) {
                MediaProcessor.prepareVideoMedia(context, Uri.fromFile(taggedSource), compress = true)?.file
            }
            val transcodeMs = (SystemClock.elapsedRealtimeNanos() - transcodeStarted) / 1_000_000.0
            val transcodeOutput = checkNotNull(transcoded) { "Metadata test transcode returned no output" }

            return JSONObject()
                .put("fixture", "ui-720p-no-audio")
                .put("experiment", "small-source-gps-bypass-remux-transcode")
                .put("source_location_present", true)
                .put("source_location_value", sourceLocation)
                .put("source_bytes", taggedSource.length())
                .put("source_total_avg_bitrate_bps", averageBitrate(taggedSource.length(), probe(taggedSource).durationMs))
                .put("bypass_bytes", bypassCopy.length())
                .put("bypass_prepare_ms_including_local_copy", bypassMs)
                .put("bypass_location_present", !locationMetadata(bypassCopy).isNullOrBlank())
                .put("remux_bytes", remuxed.length())
                .put("remux_prepare_ms", remuxMs)
                .put("remux_location_present", !locationMetadata(remuxed).isNullOrBlank())
                .put("remux_video_mime", probe(remuxed).videoMime)
                .put("remux_display_width", probe(remuxed).displayWidth)
                .put("remux_display_height", probe(remuxed).displayHeight)
                .put("transcode_bytes", transcodeOutput.length())
                .put("transcode_prepare_ms", transcodeMs)
                .put("transcode_location_present", !locationMetadata(transcodeOutput).isNullOrBlank())
                .put("metadata_note", "Location is synthetic test metadata. Bypass retains it; the sample-copy remux omits it; this run found the current production transcode preserves it on the tested APIs. This does not test every metadata key or container.")
        } finally {
            taggedSource.delete()
            bypassCopy.delete()
            remuxed.delete()
            transcoded?.delete()
        }
    }

    /** Check whether a sample-copy remux retains the injected date/make/model markers. */
    private fun runMarkerRemuxExperiment(source: File): JSONObject {
        val copied = File(source.parentFile, "video-benchmark-marker-copy-${UUID.randomUUID()}.mp4")
        val remuxed = File(source.parentFile, "video-benchmark-marker-remux-${UUID.randomUUID()}.mp4")
        try {
            val copyStarted = SystemClock.elapsedRealtimeNanos()
            source.copyTo(copied, overwrite = true)
            val copyMs = (SystemClock.elapsedRealtimeNanos() - copyStarted) / 1_000_000.0
            val remuxStarted = SystemClock.elapsedRealtimeNanos()
            remuxMp4(source, remuxed, location = null)
            val remuxMs = (SystemClock.elapsedRealtimeNanos() - remuxStarted) / 1_000_000.0
            return JSONObject()
                .put("fixture", "sintel-1080p-audio-real-content")
                .put("experiment", "date-make-model-marker-copy-vs-remux")
                .put("source_marker_presence", testMetadataMarkerPresence(source))
                .put("copy_marker_presence", testMetadataMarkerPresence(copied))
                .put("remux_marker_presence", testMetadataMarkerPresence(remuxed))
                .put("source_bytes", source.length())
                .put("copy_bytes", copied.length())
                .put("remux_bytes", remuxed.length())
                .put("copy_ms", copyMs)
                .put("remux_ms", remuxMs)
                .put("remux_location_present", !locationMetadata(remuxed).isNullOrBlank())
        } finally {
            copied.delete()
            remuxed.delete()
        }
    }

    /** Repackages compressed samples without decoding/re-encoding; writes only explicitly requested tags. */
    private fun remuxMp4(
        source: File,
        destination: File,
        location: Pair<Float, Float>?,
        maximumDurationUs: Long? = null,
    ) {
        val extractor = MediaExtractor()
        val muxer = MediaMuxer(destination.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            extractor.setDataSource(source.absolutePath)
            val trackMap = mutableMapOf<Int, Int>()
            for (index in 0 until extractor.trackCount) {
                trackMap[index] = muxer.addTrack(extractor.getTrackFormat(index))
            }
            location?.let { (latitude, longitude) -> muxer.setLocation(latitude, longitude) }
            val rotation = probe(source).rotationDegrees
            if (rotation == 90 || rotation == 180 || rotation == 270) muxer.setOrientationHint(rotation)
            muxer.start()
            started = true
            for (index in 0 until extractor.trackCount) extractor.selectTrack(index)
            val info = MediaCodec.BufferInfo()
            val sampleBuffer = ByteBuffer.allocateDirect(MAX_SAMPLE_BYTES)
            while (true) {
                val sourceTrack = extractor.sampleTrackIndex
                if (sourceTrack < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (maximumDurationUs != null && sampleTimeUs > maximumDurationUs) break
                val sampleSize = extractor.sampleSize
                check(sampleSize in 0..MAX_SAMPLE_BYTES.toLong()) { "Unexpected sample size $sampleSize in ${source.name}" }
                sampleBuffer.clear()
                sampleBuffer.limit(sampleSize.toInt())
                val read = extractor.readSampleData(sampleBuffer, 0)
                check(read >= 0) { "Could not read sample from ${source.name}" }
                info.set(0, read, sampleTimeUs, extractor.sampleFlags)
                muxer.writeSampleData(checkNotNull(trackMap[sourceTrack]), sampleBuffer, info)
                extractor.advance()
            }
        } finally {
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            runCatching { extractor.release() }
        }
    }

    private fun testMetadataMarkerPresence(file: File): JSONObject {
        val markers = linkedMapOf(
            "capture_date" to "TBONE_TEST_CAPTURE_DATE_2021-11-23T10:11:12Z",
            "camera_make" to "TBONE_TEST_CAMERA_MAKE",
            "camera_model" to "TBONE_TEST_CAMERA_MODEL",
        )
        return JSONObject().apply {
            markers.forEach { (name, marker) -> put(name, containsAscii(file, marker)) }
        }
    }

    /** Streaming byte search avoids retaining large source clips in memory. */
    private fun containsAscii(file: File, value: String): Boolean {
        val needle = value.toByteArray(Charsets.US_ASCII)
        val carry = ByteArray((needle.size - 1).coerceAtLeast(0))
        var carrySize = 0
        val chunk = ByteArray(16 * 1024)
        file.inputStream().buffered().use { input ->
            while (true) {
                val read = input.read(chunk)
                if (read < 0) return false
                val scan = ByteArray(carrySize + read)
                System.arraycopy(carry, 0, scan, 0, carrySize)
                System.arraycopy(chunk, 0, scan, carrySize, read)
                for (start in 0..(scan.size - needle.size).coerceAtLeast(-1)) {
                    if (start + needle.size > scan.size) break
                    var matches = true
                    for (index in needle.indices) {
                        if (scan[start + index] != needle[index]) { matches = false; break }
                    }
                    if (matches) return true
                }
                carrySize = minOf(carry.size, scan.size)
                if (carrySize > 0) System.arraycopy(scan, scan.size - carrySize, carry, 0, carrySize)
            }
        }
    }

    private fun locationMetadata(file: File): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
        } finally {
            retriever.release()
        }
    }

    private fun copyAsset(context: Context, asset: String): File {
        val extension = asset.substringAfterLast('.', "mp4")
        val input = File(context.cacheDir, "video-benchmark-${UUID.randomUUID()}.$extension")
        InstrumentationRegistry.getInstrumentation().context.assets
            .open("media-benchmark/$asset").use { source ->
                input.outputStream().use { destination -> source.copyTo(destination) }
            }
        return input
    }

    private fun probe(file: File): VideoInfo {
        val retriever = MediaMetadataRetriever()
        val width: Int
        val height: Int
        val rotation: Int
        val duration: Long
        try {
            retriever.setDataSource(file.absolutePath)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
        val displayWidth = if (rotation == 90 || rotation == 270) height else width
        val displayHeight = if (rotation == 90 || rotation == 270) width else height

        val extractor = MediaExtractor()
        var videoMime = "unknown"
        var videoBitrate = 0
        var audioMime: String? = null
        var audioBitrate = 0
        try {
            extractor.setDataSource(file.absolutePath)
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val bitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) format.getInteger(MediaFormat.KEY_BIT_RATE) else 0
                when {
                    mime.startsWith("video/") -> { videoMime = mime; videoBitrate = bitrate }
                    mime.startsWith("audio/") -> { audioMime = mime; audioBitrate = bitrate }
                }
            }
        } finally {
            extractor.release()
        }
        return VideoInfo(width, height, displayWidth, displayHeight, rotation, duration, videoMime, videoBitrate, audioMime, audioBitrate)
    }

    private fun averageBitrate(fileBytes: Long, durationMs: Long): Long =
        if (durationMs <= 0L) 0L else (fileBytes * 8_000L) / durationMs

    private fun sampledPsnr(source: File, output: File, sourceInfo: VideoInfo, outputInfo: VideoInfo): QualityResult {
        val times = listOf(500L, sourceInfo.durationMs / 2, (sourceInfo.durationMs - 500L).coerceAtLeast(0L)).distinct()
        val values = times.map { timeMs ->
            timeMs to sampledPsnrAtTime(source, output, sourceInfo, outputInfo, timeMs)
        }.filter { it.second.isFinite() && it.second >= 0.0 }
        val scores = values.map { it.second }
        return QualityResult(
            timesMs = values.map { it.first },
            valuesDb = scores,
            meanDb = scores.average().takeIf { scores.isNotEmpty() } ?: -1.0,
            minDb = scores.minOrNull() ?: -1.0,
        )
    }

    private fun sampledPsnrAtTime(
        source: File,
        output: File,
        sourceInfo: VideoInfo,
        outputInfo: VideoInfo,
        timeMs: Long,
    ): Double {
        val sourceRetriever = MediaMetadataRetriever()
        val outputRetriever = MediaMetadataRetriever()
        return try {
            sourceRetriever.setDataSource(source.absolutePath)
            outputRetriever.setDataSource(output.absolutePath)
            val timeUs = timeMs * 1_000L
            val sourceFrame = sourceRetriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return -1.0
            val outputFrame = outputRetriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: run { sourceFrame.recycle(); return -1.0 }
            try {
                val sourceDisplayFrame = orientFrame(sourceFrame, sourceInfo)
                val outputDisplayFrame = orientFrame(outputFrame, outputInfo)
                try {
                    val normalizedSource = if (
                        sourceDisplayFrame.width == outputDisplayFrame.width &&
                        sourceDisplayFrame.height == outputDisplayFrame.height
                    ) sourceDisplayFrame else Bitmap.createScaledBitmap(
                        sourceDisplayFrame,
                        outputDisplayFrame.width,
                        outputDisplayFrame.height,
                        true,
                    )
                    try {
                        sampledPsnr(normalizedSource, outputDisplayFrame)
                    } finally {
                        if (normalizedSource !== sourceDisplayFrame) normalizedSource.recycle()
                    }
                } finally {
                    if (sourceDisplayFrame !== sourceFrame) sourceDisplayFrame.recycle()
                    if (outputDisplayFrame !== outputFrame) outputDisplayFrame.recycle()
                }
            } finally {
                sourceFrame.recycle()
                outputFrame.recycle()
            }
        } finally {
            sourceRetriever.release()
            outputRetriever.release()
        }
    }

    /** Rotate only if decoded pixels have not already been normalized by the platform retriever. */
    private fun orientFrame(frame: Bitmap, info: VideoInfo): Bitmap {
        if (info.rotationDegrees != 90 && info.rotationDegrees != 270) return frame
        val targetAspect = info.displayWidth.toDouble() / info.displayHeight.coerceAtLeast(1)
        val currentAspect = frame.width.toDouble() / frame.height.coerceAtLeast(1)
        val rotatedAspect = frame.height.toDouble() / frame.width.coerceAtLeast(1)
        if (kotlin.math.abs(currentAspect - targetAspect) <= kotlin.math.abs(rotatedAspect - targetAspect)) return frame
        val matrix = Matrix().apply { postRotate(info.rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
    }

    private fun sampledPsnr(source: Bitmap, decoded: Bitmap): Double {
        val sourcePixels = IntArray(source.width * source.height)
        val decodedPixels = IntArray(decoded.width * decoded.height)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        decoded.getPixels(decodedPixels, 0, decoded.width, 0, 0, decoded.width, decoded.height)
        var squaredError = 0.0
        var samples = 0L
        for (index in sourcePixels.indices step PIXEL_STRIDE) {
            val first = sourcePixels[index]
            val second = decodedPixels[index]
            val red = ((first shr 16) and 0xff) - ((second shr 16) and 0xff)
            val green = ((first shr 8) and 0xff) - ((second shr 8) and 0xff)
            val blue = (first and 0xff) - (second and 0xff)
            squaredError += (red * red + green * green + blue * blue).toDouble()
            samples += 3
        }
        val mse = squaredError / samples
        if (mse == 0.0) return 100.0
        return 10.0 * kotlin.math.log10(255.0 * 255.0 / mse)
    }

    /** Logcat limits each line, so emit reassemblable bounded records. */
    private fun emitReportChunks(json: String) {
        val chunks = json.chunked(CHUNK_SIZE)
        chunks.forEachIndexed { index, chunk ->
            Log.i(TAG, "MEDIA_FORMAT_VIDEO_BENCHMARK_PART=${index + 1}/${chunks.size}:$chunk")
        }
    }

    private data class Fixture(val name: String, val asset: String, val note: String, val trimDurationMs: Long? = null)
    private data class CandidateProfile(val name: String, val maximumDisplayHeight: Int, val targetBitrateBps: Int)
    private data class TimedFile(val file: File, val prepareMs: Double)
    private data class QualityResult(val timesMs: List<Long>, val valuesDb: List<Double>, val meanDb: Double, val minDb: Double)
    private data class VideoInfo(
        val width: Int,
        val height: Int,
        val displayWidth: Int,
        val displayHeight: Int,
        val rotationDegrees: Int,
        val durationMs: Long,
        val videoMime: String,
        val videoBitrate: Int,
        val audioMime: String?,
        val audioBitrate: Int,
    )

    private companion object {
        const val TAG = "TboneVideoBench"
        const val SCHEMA = "tbone-video-transcode-benchmark-v3"
        const val REPORT_FILENAME = "video-transcode-benchmark.json"
        const val CHUNK_SIZE = 1_800
        const val PIXEL_STRIDE = 16
        const val MAX_SAMPLE_BYTES = 8 * 1024 * 1024
    }
}
