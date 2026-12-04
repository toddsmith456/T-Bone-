package social.tbone.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.sin

/** No pointer modifiers, no content semantics, no media overlays, no off-screen render loop. */
@Composable
fun HolidayHeader(config: HolidayConfig) {
    val style = config.style ?: return
    val motionAllowed = holidayMotionAllowed(config.motion)
    val phase = remember { mutableFloatStateOf(0f) }
    val burst = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motionAllowed, style) {
        if (!motionAllowed) { phase.floatValue = 0f; return@LaunchedEffect }
        var start = 0L
        while (true) withFrameNanos { frame ->
            if (start == 0L) start = frame
            phase.floatValue = ((frame - start) % 8_000_000_000L) / 8_000_000_000f
        }
    }
    LaunchedEffect(motionAllowed, config.celebrations) {
        burst.floatValue = 0f
        if (motionAllowed && config.celebrations) HolidayCelebrations.events.collect {
            val start = withFrameNanos { it }
            do {
                val elapsed = withFrameNanos { it } - start
                burst.floatValue = (1f - elapsed / 1_100_000_000f).coerceAtLeast(0f)
            } while (burst.floatValue > 0f)
        }
    }
    Canvas(Modifier.fillMaxWidth().statusBarsPadding().height(64.dp)
        .graphicsLayer().clearAndSetSemantics { }) {
        val p = phase.floatValue
        val unit = density
        val a = if (motionAllowed) .78f + .22f * sin(p * 6.283185f) else 1f
        val y = 5f * unit
        val count = 16
        for (i in 0 until count) {
            val x = size.width * (i + .5f) / count
            val color = (if (i % 2 == 0) style.accent else style.ornament).copy(alpha = a)
            when (style) {
                HolidayStyle.EVERGREEN, HolidayStyle.RETRO -> {
                    drawLine(style.ornament.copy(alpha = .35f), Offset(0f, unit), Offset(size.width, unit), unit)
                    drawLine(color, Offset(x, unit), Offset(x, y), unit)
                    drawRect(color, Offset(x - 2f * unit, y), Size(4f * unit, 5f * unit))
                }
                HolidayStyle.CANDLELIT -> {
                    if (i % 3 == 0) {
                        drawOval(style.accent.copy(alpha = a), Offset(x - 6f * unit, y), Size(7f * unit, 3f * unit))
                        drawOval(style.accent.copy(alpha = a), Offset(x, y - 2f * unit), Size(7f * unit, 3f * unit))
                        drawCircle(style.ornament, 1.6f * unit, Offset(x, y + 2f * unit))
                    }
                }
                HolidayStyle.SILENT_NIGHT -> {
                    if (i % 2 == 0) {
                        drawLine(color, Offset(x - 2f * unit, y), Offset(x + 2f * unit, y), unit)
                        drawLine(color, Offset(x, y - 2f * unit), Offset(x, y + 2f * unit), unit)
                    }
                }
                HolidayStyle.NORDIC -> {
                    drawLine(color, Offset(x - 3f * unit, y - 2f * unit), Offset(x + 3f * unit, y + 2f * unit), unit)
                    drawLine(color, Offset(x - 3f * unit, y + 2f * unit), Offset(x + 3f * unit, y - 2f * unit), unit)
                }
            }
        }
        // Snow is confined to the outer edges, never the readable center of a note/header.
        if (config.snow) for (i in 0 until 14) {
            val x = if (i % 2 == 0) (3f + i % 4 * 3f) * unit else size.width - (3f + i % 4 * 3f) * unit
            val progress = (i / 14f + p) % 1f
            drawCircle(style.secondaryInk.copy(alpha = .55f), (if (i % 3 == 0) 1.5f else 1f) * unit,
                Offset(x, (13f + progress * 45f) * unit))
        }
        val b = burst.floatValue
        if (b > 0f) for (i in 0 until 12) {
            val x = size.width / 2 + (i - 5.5f) * (1f - b) * 15f * unit
            drawCircle(style.ornament.copy(alpha = b), 2f * unit,
                Offset(x, (12f + (1f - b) * (15 + i % 4 * 5)) * unit))
        }
    }
}

@Composable
private fun holidayMotionAllowed(enabled: Boolean): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var allowed by remember { mutableStateOf(false) }
    DisposableEffect(context, lifecycle, enabled) {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        fun update() {
            val scale = runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(0f)
            allowed = holidayMotionEnabled(enabled, lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED), power.isPowerSaveMode, scale)
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) = update() }
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = update() }
        val life = LifecycleEventObserver { _, _ -> update() }
        context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        lifecycle.addObserver(life)
        update()
        onDispose { context.contentResolver.unregisterContentObserver(observer); context.unregisterReceiver(receiver); lifecycle.removeObserver(life) }
    }
    return allowed
}

internal fun holidayMotionEnabled(requested: Boolean, resumed: Boolean, powerSaver: Boolean, animationScale: Float): Boolean =
    requested && resumed && !powerSaver && animationScale > 0f

/** Static, local empty-state artwork. Never overlays a user's content. */
@Composable
fun HolidayEmptyDecoration() {
    val style = LocalHolidayStyle.current ?: return
    Canvas(Modifier.size(72.dp).clearAndSetSemantics { }) {
        val cx = size.width / 2
        val cy = size.height / 2
        val u = size.width / 72
        if (style == HolidayStyle.SILENT_NIGHT) {
            drawLine(style.ornament, Offset(cx, 10*u), Offset(cx, 59*u), 2*u)
            drawLine(style.ornament, Offset(14*u, cy), Offset(58*u, cy), 2*u)
            drawLine(style.accent, Offset(23*u, 23*u), Offset(49*u, 49*u), u)
            drawLine(style.accent, Offset(49*u, 23*u), Offset(23*u, 49*u), u)
        } else if (style == HolidayStyle.NORDIC) {
            for (row in 0..3) for (col in 0..3) {
                val x = (18 + col*12)*u; val y = (18 + row*12)*u
                val color = if ((row+col)%2==0) style.accent else style.ornament
                drawLine(color, Offset(x-3*u,y-3*u), Offset(x+3*u,y+3*u), 2*u)
                drawLine(color, Offset(x+3*u,y-3*u), Offset(x-3*u,y+3*u), 2*u)
            }
        } else {
            for (row in 0..4) {
                val width = (8+row*8)*u
                drawRect(style.accent, Offset(cx-width/2,(14+row*8)*u), Size(width,7*u))
            }
            drawRect(style.ornament, Offset(cx-3*u,54*u), Size(6*u,9*u))
            for (i in 0..5) {
                val x = cx + (if (i%2==0) -1 else 1)*(4+i)*u
                val y = (26+i*4)*u
                if (style == HolidayStyle.RETRO) drawRect(style.ornament, Offset(x,y), Size(3*u,3*u))
                else drawCircle(style.ornament, 1.7f*u, Offset(x,y))
            }
            drawLine(style.ornament, Offset(cx,6*u), Offset(cx,13*u), 2*u)
            drawLine(style.ornament, Offset(cx-3*u,9*u), Offset(cx+3*u,9*u), 2*u)
        }
    }
}
