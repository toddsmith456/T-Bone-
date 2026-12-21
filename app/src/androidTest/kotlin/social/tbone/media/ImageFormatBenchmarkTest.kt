package social.tbone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import social.tbone.R

/**
 * Native encoder microbenchmark. It intentionally measures Android's actual
 * Bitmap.compress implementation on the device running instrumentation, not
 * desktop codec libraries or a simulated quality-number comparison.
 *
 * The fixtures are synthetic plus bundled artwork; they are a repeatable
 * baseline, not a substitute for an opt-in, consented camera-photo corpus.
 */
@RunWith(AndroidJUnit4::class)
class ImageFormatBenchmarkTest {
    @Test
    fun compareJpegAndWebpRateDistortionCurves() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cases = listOf(
            Fixture("photo-like-gradient-noise", photoLikeBitmap()),
            Fixture("screenshot-like-flat-ui", screenshotBitmap()),
            Fixture("bundled-full-color-landscape", opaqueResource(context, R.drawable.ascii_venice_gondola_canal)),
            Fixture("bundled-detailed-illustration", opaqueResource(context, R.drawable.ascii_clockwork_gears)),
        )
        val formats = listOf(
            FormatCase("jpeg", Bitmap.CompressFormat.JPEG),
            FormatCase("webp-lossy", webpLossyFormat()),
        )
        val points = JSONArray()
        try {
            for (fixture in cases) {
                for (format in formats) {
                    for (quality in QUALITY_STEPS) {
                        points.put(measurePoint(fixture, format, quality))
                    }
                }
            }
            val report = JSONObject()
                .put("schema", "tbone-image-format-benchmark-v1")
                .put("started_at_epoch_ms", System.currentTimeMillis())
                .put("device_manufacturer", Build.MANUFACTURER)
                .put("device_model", Build.MODEL)
                .put("device", Build.DEVICE)
                .put("android_api", Build.VERSION.SDK_INT)
                .put("quality_steps", JSONArray(QUALITY_STEPS.toList()))
                .put("encode_repetitions", REPETITIONS)
                .put("psnr_sampling_stride", PSNR_STRIDE)
                .put("fixtures_note", "Synthetic photo-like and screenshot-like bitmaps plus bundled artwork; no user images or network upload.")
                .put("points", points)
            val output = File(context.filesDir, REPORT_FILENAME)
            output.writeText(report.toString(2))
            emitReportChunks(report.toString())
            Log.i(TAG, "Full benchmark report written to ${output.absolutePath}")
            assertTrue("benchmark should produce results", points.length() == cases.size * formats.size * QUALITY_STEPS.size)
        } finally {
            cases.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }
    }

    /** Keep each Logcat entry below Android's per-line size limit; the CI extractor reassembles and validates these chunks. */
    private fun emitReportChunks(json: String) {
        val chunkSize = 1_800
        val chunks = json.chunked(chunkSize)
        chunks.forEachIndexed { index, chunk ->
            Log.i(TAG, "MEDIA_FORMAT_BENCHMARK_JSON_PART=${index + 1}/${chunks.size}:$chunk")
        }
    }

    private fun measurePoint(fixture: Fixture, format: FormatCase, quality: Int): JSONObject {
        val encodeNanos = LongArray(REPETITIONS)
        val decodeNanos = LongArray(REPETITIONS)
        var finalBytes = ByteArray(0)
        var psnr = Double.NaN
        repeat(REPETITIONS) { run ->
            val stream = ByteArrayOutputStream()
            val startEncode = SystemClock.elapsedRealtimeNanos()
            check(fixture.bitmap.compress(format.format, quality, stream)) {
                "${format.name} encoder returned false for ${fixture.name}"
            }
            encodeNanos[run] = SystemClock.elapsedRealtimeNanos() - startEncode
            finalBytes = stream.toByteArray()
            check(finalBytes.isNotEmpty()) { "${format.name} produced empty output" }

            val startDecode = SystemClock.elapsedRealtimeNanos()
            val decoded = BitmapFactory.decodeByteArray(finalBytes, 0, finalBytes.size)
                ?: error("Could not decode ${format.name} output for ${fixture.name}")
            decodeNanos[run] = SystemClock.elapsedRealtimeNanos() - startDecode
            if (run == 0) psnr = sampledPsnr(fixture.bitmap, decoded)
            decoded.recycle()
        }
        return JSONObject()
            .put("fixture", fixture.name)
            .put("width", fixture.bitmap.width)
            .put("height", fixture.bitmap.height)
            .put("format", format.name)
            .put("quality_hint", quality)
            .put("bytes", finalBytes.size)
            .put("psnr_db_sampled", psnr)
            .put("encode_ms_median", medianMillis(encodeNanos))
            .put("decode_ms_median", medianMillis(decodeNanos))
    }

    private fun medianMillis(samples: LongArray): Double {
        val sorted = samples.sorted()
        val middle = sorted.size / 2
        val medianNanos = if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle].toDouble()
        }
        return medianNanos / 1_000_000.0
    }

    /** PSNR sampled every Nth pixel; it is a reproducible signal, not a perceptual-quality metric. */
    private fun sampledPsnr(source: Bitmap, decoded: Bitmap): Double {
        require(source.width == decoded.width && source.height == decoded.height) {
            "Codec changed dimensions: ${source.width}x${source.height} -> ${decoded.width}x${decoded.height}"
        }
        val sourcePixels = IntArray(source.width * source.height)
        val decodedPixels = IntArray(decoded.width * decoded.height)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        decoded.getPixels(decodedPixels, 0, decoded.width, 0, 0, decoded.width, decoded.height)
        var squaredError = 0.0
        var samples = 0L
        for (i in sourcePixels.indices step PSNR_STRIDE) {
            val a = sourcePixels[i]
            val b = decodedPixels[i]
            val dr = Color.red(a) - Color.red(b)
            val dg = Color.green(a) - Color.green(b)
            val db = Color.blue(a) - Color.blue(b)
            squaredError += (dr * dr + dg * dg + db * db).toDouble()
            samples += 3
        }
        val mse = squaredError / samples
        if (mse == 0.0) return 100.0 // finite sentinel for a lossless match
        return 10.0 * kotlin.math.log10(255.0 * 255.0 / mse)
    }

    private fun photoLikeBitmap(): Bitmap {
        val width = 1280
        val height = 960
        val pixels = IntArray(width * height)
        val random = Random(0x54424f4e45L)
        for (y in 0 until height) {
            val fy = y.toFloat() / height
            for (x in 0 until width) {
                val fx = x.toFloat() / width
                val horizon = 0.54f + 0.045f * kotlin.math.sin(fx * 11f)
                val noise = random.nextInt(25) - 12
                val cloud = (kotlin.math.sin(fx * 19f + fy * 7f) * 9f).toInt()
                val r: Int
                val g: Int
                val b: Int
                if (fy < horizon) {
                    r = (104 + 58 * (1f - fy / horizon) + cloud + noise).toInt()
                    g = (157 + 58 * (1f - fy / horizon) + cloud + noise).toInt()
                    b = (202 + 40 * (1f - fy / horizon) + cloud + noise).toInt()
                } else {
                    val grass = (kotlin.math.sin(fx * 42f) * 15f).toInt() + noise
                    r = 66 + grass / 2
                    g = 105 + grass
                    b = 48 + grass / 3
                }
                pixels[y * width + x] = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun screenshotBitmap(): Bitmap {
        val width = 1080
        val height = 1440
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(249, 248, 244))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(28, 37, 31)
        canvas.drawRect(RectF(72f, 70f, 1008f, 210f), paint)
        paint.color = Color.rgb(241, 233, 217)
        canvas.drawRoundRect(RectF(72f, 260f, 1008f, 660f), 28f, 28f, paint)
        paint.color = Color.rgb(54, 111, 66)
        canvas.drawCircle(156f, 340f, 48f, paint)
        paint.color = Color.rgb(80, 88, 81)
        canvas.drawRect(RectF(238f, 308f, 890f, 326f), paint)
        canvas.drawRect(RectF(238f, 354f, 770f, 370f), paint)
        paint.color = Color.rgb(49, 98, 174)
        canvas.drawRoundRect(RectF(72f, 730f, 1008f, 910f), 22f, 22f, paint)
        paint.color = Color.rgb(255, 255, 255)
        paint.textSize = 42f
        canvas.drawText("A crisp screenshot-style upload", 112f, 840f, paint)
        paint.color = Color.rgb(188, 188, 180)
        for (i in 0..5) canvas.drawRect(RectF(72f, 990f + i * 55f, 1008f - (i % 3) * 90f, 1002f + i * 55f), paint)
        return bitmap
    }

    private fun opaqueResource(context: Context, resource: Int): Bitmap {
        val decoded = BitmapFactory.decodeResource(context.resources, resource)
            ?: error("Could not decode bundled benchmark image $resource")
        val flattened = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
        Canvas(flattened).apply {
            drawColor(Color.WHITE)
            drawBitmap(decoded, 0f, 0f, null)
        }
        decoded.recycle()
        return flattened
    }

    @Suppress("DEPRECATION")
    private fun webpLossyFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    private data class Fixture(val name: String, val bitmap: Bitmap)
    private data class FormatCase(val name: String, val format: Bitmap.CompressFormat)

    private companion object {
        const val TAG = "TboneMediaBench"
        const val REPORT_FILENAME = "media-format-benchmark.json"
        const val REPETITIONS = 3
        const val PSNR_STRIDE = 16
        val QUALITY_STEPS = listOf(55, 70, 80, 88, 95)
    }
}
