package social.tbone.debug

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import timber.log.Timber

/**
 * Logs per-frame timing breakdown so scroll jank can be measured directly instead
 * of guessed at. Uses [Window.addOnFrameMetricsAvailableListener] (API 24+), which
 * reports each frame's measure/layout, draw, and total durations.
 *
 * Every [WINDOW_MS] it dumps frame count, the fraction above the display's
 * current frame budget, a bounded p95 frame-time estimate, and the worst-frame
 * phase breakdown. A high UNKNOWN_DELAY points to main-thread work queued ahead
 * of rendering; high LAYOUT or DRAW points to expensive Compose layout or drawing.
 */
object FrameMonitor {

    private const val WINDOW_MS = 5_000L
    private const val DEFAULT_REFRESH_HZ = 60f
    private const val NS_PER_SECOND = 1_000_000_000.0
    private const val MS = 1_000_000.0
    // Upper bounds for a bounded frame-time histogram. This lets us report a
    // useful p95 without retaining per-frame objects or writing frame data.
    private val FRAME_BUCKET_UPPER_MS = longArrayOf(4, 6, 8, 10, 12, 16, 20, 25, 33, 50, 100, Long.MAX_VALUE)

    private var thread: HandlerThread? = null
    private var activeListener: Window.OnFrameMetricsAvailableListener? = null
    private var attachedWindow: java.lang.ref.WeakReference<Window>? = null

    private var frames = 0
    private var janky = 0
    private var frameBudgetNs = (NS_PER_SECOND / DEFAULT_REFRESH_HZ).toLong()
    private val frameBuckets = IntArray(FRAME_BUCKET_UPPER_MS.size)
    private var worstTotalNs = 0L
    private var worstBreakdown = ""
    private var windowStart = 0L

    fun start(activity: Activity) {
        synchronized(this) {
            stopLocked(attachedWindow?.get())
            val handlerThread = HandlerThread("FrameMonitor").apply { start() }
            thread = handlerThread
            val handler = Handler(handlerThread.looper)
            val refreshHz = activity.window.decorView.display?.refreshRate
                ?.takeIf { it.isFinite() && it > 0f } ?: DEFAULT_REFRESH_HZ
            frameBudgetNs = (NS_PER_SECOND / refreshHz).toLong()
            windowStart = System.currentTimeMillis()
            val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)

                synchronized(this) {
                    frames++
                    val bucket = FRAME_BUCKET_UPPER_MS.indexOfFirst { total <= it * MS }
                        .coerceAtLeast(0)
                    frameBuckets[bucket]++
                    if (total > frameBudgetNs) {
                        janky++
                        if (total > worstTotalNs) {
                            worstTotalNs = total
                            worstBreakdown = breakdown(metrics)
                        }
                    }
                    if (System.currentTimeMillis() - windowStart >= WINDOW_MS) dumpAndReset()
                }
            }
            activeListener = listener
            attachedWindow = java.lang.ref.WeakReference(activity.window)
            activity.window.addOnFrameMetricsAvailableListener(listener, handler)
        }

        Timber.d("FrameMonitor started")
    }

    fun stop(activity: Activity) {
        synchronized(this) {
            stopLocked(activity.window)
        }
    }

    private fun stopLocked(window: Window?) {
        val listener = activeListener
        if (listener != null && window != null) {
            runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
        }
        activeListener = null
        attachedWindow = null
        thread?.quitSafely()
        thread = null
    }

    /**
     * Full phase breakdown of a single frame. "unknownDelay" is time the frame
     * waited because the main thread was still busy with prior work (the smoking
     * gun for a long synchronous task); "layout"/"draw" are the Compose passes;
     * "sync"/"cmd"/"swap"/"gpu" are the render/GPU handoff.
     */
    private fun breakdown(m: FrameMetrics): String {
        fun ms(id: Int) = m.getMetric(id) / MS
        return "unknownDelay=%.1f input=%.1f anim=%.1f layout=%.1f draw=%.1f sync=%.1f cmd=%.1f swap=%.1f".format(
            ms(FrameMetrics.UNKNOWN_DELAY_DURATION),
            ms(FrameMetrics.INPUT_HANDLING_DURATION),
            ms(FrameMetrics.ANIMATION_DURATION),
            ms(FrameMetrics.LAYOUT_MEASURE_DURATION),
            ms(FrameMetrics.DRAW_DURATION),
            ms(FrameMetrics.SYNC_DURATION),
            ms(FrameMetrics.COMMAND_ISSUE_DURATION),
            ms(FrameMetrics.SWAP_BUFFERS_DURATION),
        )
    }

    private fun dumpAndReset() {
        if (frames > 0) {
            val target = (frames * 0.95).toInt().coerceAtLeast(1)
            var accumulated = 0
            var p95UpperMs = 0L
            for (index in frameBuckets.indices) {
                accumulated += frameBuckets[index]
                if (accumulated >= target) {
                    p95UpperMs = FRAME_BUCKET_UPPER_MS[index]
                    break
                }
            }
            // INFO survives beta/release log filtering so a user-approved diagnostics
            // export can contain the frame summary; it includes timings only, no content.
            Timber.i(
                "FrameStats: %d frames, %d over %.1fms budget (%.0f%%), p95<=%s, worst=%.1fms [%s]".format(
                    frames, janky, frameBudgetNs / MS, janky * 100.0 / frames,
                    if (p95UpperMs == Long.MAX_VALUE) "100ms+" else "${p95UpperMs}ms",
                    worstTotalNs / MS, worstBreakdown.ifEmpty { "none" },
                ),
            )
        }
        frames = 0; janky = 0
        frameBuckets.fill(0)
        worstTotalNs = 0; worstBreakdown = ""
        windowStart = System.currentTimeMillis()
    }
}
