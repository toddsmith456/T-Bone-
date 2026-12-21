package social.tbone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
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

/** Measures the real upload preparation path against deterministic, synthetic MP4 fixtures. */
@RunWith(AndroidJUnit4::class)
class VideoTranscodeBenchmarkTest {
    @Test
    fun benchmarkCurrentH264UploadProfile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixtures = listOf(
            Fixture("ui-720p-no-audio", "ui-720p.mp4", "720p flat UI-style screen recording, no audio"),
            Fixture("motion-1080p-audio", "motion-1080p-audio.mp4", "1080p moving test pattern with a synthetic AAC tone"),
            Fixture("portrait-1080x1920-no-audio", "portrait-1080x1920.mp4", "portrait 1080x1920 moving test pattern, no audio"),
        )
        val points = JSONArray()
        for (fixture in fixtures) {
            val input = File(context.cacheDir, "video-benchmark-${UUID.randomUUID()}.mp4")
            InstrumentationRegistry.getInstrumentation().context.assets
                .open("media-benchmark/${fixture.asset}").use { source ->
                input.outputStream().use { destination -> source.copyTo(destination) }
            }
            try {
                val sourceInfo = probe(input)
                val start = SystemClock.elapsedRealtimeNanos()
                val prepared = checkNotNull(
                    withContext(Dispatchers.Main) {
                        MediaProcessor.prepareVideoMedia(context, Uri.fromFile(input), compress = true)
                    },
                ) { "Video preparation returned no result for ${fixture.name}" }
                val preparationMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
                try {
                    val outputInfo = probe(prepared.file)
                    val encodedByTranscoder = prepared.file.name.startsWith("tbone_video_comp_")
                    val psnr = sampledPsnrAtTime(input, prepared.file, sourceInfo, outputInfo)
                    val ratio = prepared.file.length().toDouble() / input.length().coerceAtLeast(1L)
                    points.put(
                        JSONObject()
                            .put("fixture", fixture.name)
                            .put("fixture_note", fixture.note)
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
                            .put("output_bytes", prepared.file.length())
                            .put("output_duration_ms", outputInfo.durationMs)
                            .put("output_width", outputInfo.width)
                            .put("output_height", outputInfo.height)
                            .put("output_display_width", outputInfo.displayWidth)
                            .put("output_display_height", outputInfo.displayHeight)
                            .put("output_rotation_degrees", outputInfo.rotationDegrees)
                            .put("output_total_avg_bitrate_bps", averageBitrate(prepared.file.length(), outputInfo.durationMs))
                            .put("output_video_mime", outputInfo.videoMime)
                            .put("output_video_bitrate", outputInfo.videoBitrate)
                            .put("output_audio_mime", outputInfo.audioMime ?: "none")
                            .put("output_audio_bitrate", outputInfo.audioBitrate)
                            .put("prepared_display_width", prepared.width ?: 0)
                            .put("prepared_display_height", prepared.height ?: 0)
                            .put("prepared_mime", prepared.mime)
                            .put("prepared_extension", prepared.extension)
                            .put("used_transcode", encodedByTranscoder)
                            .put("output_to_source_size_ratio", ratio)
                            .put("size_change_percent", (ratio - 1.0) * 100.0)
                            .put("prepare_wall_ms", preparationMs)
                            .put("sampled_psnr_db", psnr)
                    )
                } finally {
                    prepared.file.delete()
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
            .put("quality_metric_note", "Single-frame sampled RGB PSNR at the nearest frame to 1.5s against the source decode; rotation metadata is normalized where needed, then the source frame is resized to output display dimensions. This is a diagnostic signal, not a perceptual-quality score.")
            .put("fixtures_note", "Deterministic synthetic clips generated for testing; no user media or network upload.")
            .put("points", points)

        val reportFile = File(context.filesDir, REPORT_FILENAME)
        reportFile.writeText(report.toString(2))
        emitReportChunks(report.toString())
        Log.i(TAG, "Full video benchmark report written to ${reportFile.absolutePath}")
        assertEquals("all synthetic video fixtures should be measured", fixtures.size, points.length())
        assertTrue("benchmark should produce a nonempty report", points.length() > 0)
    }

    private fun probe(file: File): VideoInfo {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(file.absolutePath)
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        retriever.release()
        val displayWidth = if (rotation == 90 || rotation == 270) height else width
        val displayHeight = if (rotation == 90 || rotation == 270) width else height

        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        var videoMime = "unknown"
        var videoBitrate = 0
        var audioMime: String? = null
        var audioBitrate = 0
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            val bitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                format.getInteger(MediaFormat.KEY_BIT_RATE)
            } else 0
            when {
                mime.startsWith("video/") -> { videoMime = mime; videoBitrate = bitrate }
                mime.startsWith("audio/") -> { audioMime = mime; audioBitrate = bitrate }
            }
        }
        extractor.release()
        return VideoInfo(width, height, displayWidth, displayHeight, rotation, duration, videoMime, videoBitrate, audioMime, audioBitrate)
    }

    private fun averageBitrate(fileBytes: Long, durationMs: Long): Long =
        if (durationMs <= 0L) 0L else (fileBytes * 8_000L) / durationMs

    private fun sampledPsnrAtTime(source: File, output: File, sourceInfo: VideoInfo, outputInfo: VideoInfo): Double {
        val sourceRetriever = MediaMetadataRetriever()
        val outputRetriever = MediaMetadataRetriever()
        return try {
            sourceRetriever.setDataSource(source.absolutePath)
            outputRetriever.setDataSource(output.absolutePath)
            val timeUs = 1_500_000L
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
                    ) {
                        sourceDisplayFrame
                    } else {
                        Bitmap.createScaledBitmap(
                            sourceDisplayFrame,
                            outputDisplayFrame.width,
                            outputDisplayFrame.height,
                            true,
                        )
                    }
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

    private data class Fixture(val name: String, val asset: String, val note: String)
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
        const val SCHEMA = "tbone-video-transcode-benchmark-v1"
        const val REPORT_FILENAME = "video-transcode-benchmark.json"
        const val CHUNK_SIZE = 1_800
        const val PIXEL_STRIDE = 16
    }
}
