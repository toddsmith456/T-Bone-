package social.tbone.ui.compose

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/** Rasterizes art for consistent display in Nostr clients; no raw art enters note content. */
internal object AsciiArtImageRenderer {
    private const val MAX_WIDTH = 1600
    private const val MAX_HEIGHT = 1200
    private const val PADDING = 48f
    private const val MAX_TEXT_SIZE = 52f
    private const val MIN_TEXT_SIZE = 18f

    fun render(art: String, credit: String? = null): Bitmap {
        val lines = art.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val measure = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("monospace", Typeface.NORMAL)
        }
        val lineHeightFactor = 1.28f
        val widthAtOne = lines.maxOfOrNull { measure.apply { textSize = 1f }.measureText(it) } ?: 1f
        val heightAtOne = lines.size * lineHeightFactor
        val size = min(
            MAX_TEXT_SIZE,
            min((MAX_WIDTH - PADDING * 2) / widthAtOne.coerceAtLeast(1f),
                (MAX_HEIGHT - PADDING * 2) / heightAtOne.coerceAtLeast(1f)),
        ).coerceAtLeast(MIN_TEXT_SIZE)
        measure.textSize = size
        val metrics = measure.fontMetrics
        val lineHeight = (metrics.descent - metrics.ascent) * lineHeightFactor
        val textWidth = lines.maxOfOrNull { measure.measureText(it) } ?: 1f
        val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("monospace", Typeface.NORMAL)
            textSize = (size * 0.38f).coerceAtLeast(12f)
            isSubpixelText = true
        }
        val footerWidth = credit?.let { creditPaint.measureText(it) } ?: 0f
        val width = (maxOf(textWidth, footerWidth) + PADDING * 2).toInt().coerceIn(160, MAX_WIDTH)
        val footerSpace = if (credit == null) 0f else creditPaint.textSize * 2f
        val height = (lineHeight * lines.size + PADDING * 2 + footerSpace).toInt().coerceIn(100, MAX_HEIGHT)
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val maskCanvas = Canvas(mask)
        measure.color = Color.WHITE
        measure.isSubpixelText = true
        var baseline = PADDING - metrics.ascent
        lines.forEach { line ->
            maskCanvas.drawText(line, PADDING, baseline, measure)
            baseline += lineHeight
        }
        credit?.let {
            val footerBaseline = min(height - PADDING / 2f, baseline + creditPaint.textSize * 0.65f)
            maskCanvas.drawText(it, PADDING, footerBaseline, creditPaint)
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        mask.recycle()
        return bitmap
    }

    fun savePng(bitmap: Bitmap, cacheDir: File): File {
        val file = File.createTempFile("tbone_ascii_", ".png", cacheDir)
        try {
            FileOutputStream(file).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Could not encode art image" }
            }
            return file
        } catch (failure: Throwable) {
            file.delete()
            throw failure
        }
    }
}
