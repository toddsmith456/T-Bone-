// SPDX-License-Identifier: MIT
package dev.meadowmark.morph

import dev.meadowmark.scene.SceneRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The two outlines of one note: a Classic Puffy cloud and a Mossy River Stone.
 *
 * Both are closed rings of [count] matched control points (point *i* of the
 * cloud and point *i* of the stone sit at the same place along the card's
 * perimeter), so a note can turn from one into the other point by point.
 * The note's layout never changes: both outlines are generated around the
 * card's measured bounds, and text always stays inside the inner core.
 *
 * Pure math on float arrays: no Android, no allocation after construction.
 * Rebuilt only when the card's size changes.
 */
public class NoteContour {

    /** Number of control points in each ring (a multiple of [POINTS_PER_LOBE]). */
    public var count: Int = 0
        private set

    /** Cloud ring, interleaved x/y, in card-local pixels. */
    public val cloud: FloatArray = FloatArray(MAX_POINTS * 2)

    /** Stone ring, interleaved x/y, in card-local pixels. */
    public val stone: FloatArray = FloatArray(MAX_POINTS * 2)

    public var width: Float = 0f
        private set
    public var height: Float = 0f
        private set

    /** How far the cloud reaches above the card's top edge (px). Used to size layers. */
    public var overshootTop: Float = 0f
        private set

    private val pt = FloatArray(4)
    private val lobeWidths = FloatArray(MAX_LOBES)

    /**
     * Generates both rings for a card of [w]×[h] px. [density] is pixels per dp;
     * [seed] gives each note its own lobe and stone pattern.
     */
    public fun build(w: Float, h: Float, density: Float, seed: Long) {
        width = w
        height = h
        val d = density
        val rnd = SceneRandom(seed)

        // ── Cloud: lobes around an inner core ───────────────────────────────
        val core = Perimeter(
            l = SIDE_INSET * d,
            t = TOP_INSET * d,
            r = w - SIDE_INSET * d,
            b = h - BOTTOM_INSET * d,
            radius = CORE_RADIUS * d,
        )
        val perimeter = core.length

        // Lay out lobe widths around the ring; sides, top and bottom each get
        // their own size range so the cloud is billowy on top and flat below.
        val start = rnd.range(0f, 1f)
        // The blueprint fixes the paired cloud/stone contour at 48 points.
        // Eight lobes × six samples gives every event exactly the same matched
        // point count, regardless of card size or note length.
        val lobes = MAX_LOBES
        var sum = 0f
        for (i in 0 until lobes) {
            core.point((start * 40f * d + sum).mod(perimeter), pt)
            val ny = pt[3]
            val lw = when {
                ny < -0.5f -> rnd.range(TOP_LOBE_MIN, TOP_LOBE_MAX)
                ny > 0.5f -> rnd.range(BOTTOM_LOBE_MIN, BOTTOM_LOBE_MAX)
                else -> rnd.range(SIDE_LOBE_MIN, SIDE_LOBE_MAX)
            } * d
            lobeWidths[i] = lw
            sum += lw
        }
        // Scale all eight authored lobes so the ring closes exactly.
        val fit = perimeter / sum
        for (i in 0 until lobes) lobeWidths[i] *= fit

        // Four points per compact lobe sampled from a circular arc (valley,
        // rising shoulder, crest, falling shoulder). The next lobe begins at
        // the closing valley; Catmull-Rom smoothing rounds the puffs together.
        var s = start * 40f * d
        var n = 0
        var top = 0f
        for (j in 0 until lobes) {
            val lw = lobeWidths[j]
            core.point((s + lw * 0.5f).mod(perimeter), pt)
            val bulge = min(lobeBulge(pt[3], lw / d) * rnd.range(0.85f, 1.12f), TOP_MAX) * d
            // Circle through both valleys with sagitta = bulge.
            val half = lw * 0.5f
            val radius = (half * half + bulge * bulge) / (2f * bulge)
            for (k in 0 until POINTS_PER_LOBE) {
                val u = LOBE_U[k]
                core.point((s + lw * u).mod(perimeter), pt)
                val dx = (u - 0.5f) * lw
                val off = if (k == 0) -VALLEY_DEPTH * d else sqrt(max(0f, radius * radius - dx * dx)) - (radius - bulge)
                val x = pt[0] + pt[2] * off
                val y = pt[1] + pt[3] * off
                // Keep the restored eight-lobe silhouette within the original
                // gutter envelope without changing its fixed 48-point shape.
                cloud[n * 2] = x.coerceIn(-5.9f * d, w + 5.9f * d)
                cloud[n * 2 + 1] = y.coerceIn(-6.9f * d, h + 3.9f * d)
                // Remember where along the perimeter this point sits (0..1) —
                // the stone uses the same fraction so the rings stay matched.
                stone[n * 2] = ((s + lw * u).mod(perimeter)) / perimeter
                top = min(top, cloud[n * 2 + 1])
                n++
            }
            s += lw
        }
        count = n
        overshootTop = -top

        // ── Stone: a smooth, slightly lumpy river stone ──────────────────────
        val rock = Perimeter(
            l = STONE_SIDE_INSET * d,
            t = STONE_TOP_INSET * d,
            r = w - STONE_SIDE_INSET * d,
            b = h - STONE_BOTTOM_INSET * d,
            radius = min(STONE_RADIUS * d, min(w, h) * 0.45f),
        )
        val k1 = 2 + (rnd.nextFloat() * 2f).toInt()
        val k2 = 5 + (rnd.nextFloat() * 3f).toInt()
        val p1 = rnd.range(0f, TWO_PI)
        val p2 = rnd.range(0f, TWO_PI)
        val a1 = rnd.range(1.4f, 2.4f) * d
        val a2 = rnd.range(0.5f, 1.0f) * d
        val tilt = rnd.range(-STONE_TILT_RAD, STONE_TILT_RAD)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val ct = cos(tilt)
        val st = sin(tilt)
        val rl = rock.length
        for (i in 0 until n) {
            val f = stone[i * 2]
            rock.point(f * rl, pt)
            val a = f * TWO_PI
            // Lumps push outward only, so the stone never cuts into the text area.
            val lump = a1 * (0.5f + 0.5f * sin(k1 * a + p1)) + a2 * (0.5f + 0.5f * sin(k2 * a + p2))
            val x = pt[0] + pt[2] * lump - cx
            val y = pt[1] + pt[3] * lump - cy
            stone[i * 2] = (cx + x * ct - y * st).coerceIn(-3.9f * d, w + 3.9f * d)
            stone[i * 2 + 1] = (cy + x * st + y * ct).coerceIn(-3.9f * d, h + 3.9f * d)
        }
    }

    /** Outward bulge (dp) for a lobe of width [wDp] whose normal has vertical component [ny]. */
    private fun lobeBulge(ny: Float, wDp: Float): Float {
        // ny = -1 top, 0 sides, +1 bottom. Piecewise-linear between the three.
        val ratio = if (ny <= 0f) lerp(SIDE_RATIO, TOP_RATIO, -ny) else lerp(SIDE_RATIO, BOTTOM_RATIO, ny)
        val cap = if (ny <= 0f) lerp(SIDE_MAX, TOP_MAX, -ny) else lerp(SIDE_MAX, BOTTOM_MAX, ny)
        return min(wDp * ratio, cap)
    }

    /** A rounded rectangle walked clockwise from the top-left end of its top edge. */
    private class Perimeter(val l: Float, val t: Float, val r: Float, val b: Float, radius: Float) {
        val rad = max(0f, min(radius, min((r - l) * 0.5f, (b - t) * 0.5f)))
        private val hw = max(0f, r - l - 2f * rad)
        private val vh = max(0f, b - t - 2f * rad)
        private val arc = (PI.toFloat() * 0.5f) * rad
        val length = 2f * hw + 2f * vh + 4f * arc

        /** Writes x, y, normal-x, normal-y at arc length [s] into [out]. */
        fun point(s: Float, out: FloatArray) {
            var d = s
            if (d < hw) return set(out, l + rad + d, t, 0f, -1f)
            d -= hw
            if (d < arc) return corner(out, r - rad, t + rad, -HALF_PI + d / rad)
            d -= arc
            if (d < vh) return set(out, r, t + rad + d, 1f, 0f)
            d -= vh
            if (d < arc) return corner(out, r - rad, b - rad, d / rad)
            d -= arc
            if (d < hw) return set(out, r - rad - d, b, 0f, 1f)
            d -= hw
            if (d < arc) return corner(out, l + rad, b - rad, HALF_PI + d / rad)
            d -= arc
            if (d < vh) return set(out, l, b - rad - d, -1f, 0f)
            d -= vh
            corner(out, l + rad, t + rad, PI.toFloat() + min(d, arc) / max(rad, 1e-3f))
        }

        private fun corner(out: FloatArray, cx: Float, cy: Float, a: Float) {
            val c = cos(a)
            val s = sin(a)
            set(out, cx + c * rad, cy + s * rad, c, s)
        }

        private fun set(out: FloatArray, x: Float, y: Float, nx: Float, ny: Float) {
            out[0] = x; out[1] = y; out[2] = nx; out[3] = ny
        }
    }

    public companion object {
        // Twelve compact puffs × four samples keep the fixed 48-point morph
        // while avoiding the broad, rounded-rectangle outline of eight wide lobes.
        public const val POINTS_PER_LOBE: Int = 4
        public const val MAX_LOBES: Int = 12
        public const val MAX_POINTS: Int = MAX_LOBES * POINTS_PER_LOBE

        // Inner core insets (dp). Card content is padded ≥ 14 dp, so the core
        // (and therefore every valley of the cloud) stays clear of the text.
        public const val SIDE_INSET: Float = 6f
        public const val TOP_INSET: Float = 9.5f
        public const val BOTTOM_INSET: Float = 3f
        private const val CORE_RADIUS = 16f
        private const val VALLEY_DEPTH = 0.8f

        private const val STONE_SIDE_INSET = 2.5f
        private const val STONE_TOP_INSET = 4f
        private const val STONE_BOTTOM_INSET = 2f
        private const val STONE_RADIUS = 26f
        private const val STONE_TILT_RAD = 0.016f // ≈ 0.9°

        private const val TOP_LOBE_MIN = 40f
        private const val TOP_LOBE_MAX = 60f
        private const val SIDE_LOBE_MIN = 28f
        private const val SIDE_LOBE_MAX = 44f
        private const val BOTTOM_LOBE_MIN = 46f
        private const val BOTTOM_LOBE_MAX = 70f
        private const val TOP_RATIO = 0.30f
        private const val SIDE_RATIO = 0.21f
        private const val BOTTOM_RATIO = 0.06f
        private const val TOP_MAX = 16f
        private const val SIDE_MAX = 7.5f
        private const val BOTTOM_MAX = 3.5f

        private val LOBE_U = floatArrayOf(0f, 0.2f, 0.5f, 0.8f)

        private const val TWO_PI = (PI * 2).toFloat()
        private const val HALF_PI = (PI / 2).toFloat()

        private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        /** Hermite smoothstep, used for the per-point cloud→stone blend. */
        public fun smoothstep(e0: Float, e1: Float, x: Float): Float {
            val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
