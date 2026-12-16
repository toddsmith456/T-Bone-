// SPDX-License-Identifier: MIT
package dev.meadowmark.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import dev.meadowmark.theme.MeadowmarkColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Paints the Meadowmark landscape: sky, sun or moon, stars, far hills and a
 * distant tree line, rolling meadow bands with grass and spring flowers, the
 * drifting far clouds, and the ambient life (pollen, a butterfly, a passing
 * bird; fireflies at night).
 *
 * Three independent passes so each can be cached on its own layer:
 *  - [drawBackdrop]  — everything static; re-recorded only when the size or
 *    the palette changes (the host keeps it on an offscreen layer).
 *  - [drawFarClouds] — static art the host translates for drift (no re-record).
 *  - [drawAmbient]   — the only per-frame pass; a handful of shapes.
 *
 * Geometry is generated once per size from a fixed seed. Nothing in the draw
 * passes allocates once the palette has settled.
 */
public class LandscapePainter(useShader: Boolean = true) {

    private val sky: SkyShader? = if (useShader) createSkyShaderOrNull() else null

    // ── geometry (per size) ────────────────────────────────────────────────
    private var w = -1f
    private var h = -1f
    private var d = 1f
    private var hz = 0f

    private val farHills = Path()
    private val treeLine = Path()
    private val bands = Array(BANDS) { Path() }
    private val crests = Array(BANDS) { Path() }
    private val bandTop = FloatArray(BANDS)
    private val grass = Array(BANDS) { Path() }
    private val foreground = Path()

    private val starX = FloatArray(STARS)
    private val starY = FloatArray(STARS)
    private val starR = FloatArray(STARS)
    private val starA = FloatArray(STARS)

    private val flowerX = FloatArray(FLOWERS)
    private val flowerY = FloatArray(FLOWERS)
    private val flowerR = FloatArray(FLOWERS)
    private val flowerKind = IntArray(FLOWERS)

    private var puffs = 0
    private val puffX = FloatArray(MAX_PUFFS)
    private val puffY = FloatArray(MAX_PUFFS)
    private val puffSx = FloatArray(MAX_PUFFS)
    private val puffSy = FloatArray(MAX_PUFFS)
    private val puffA = FloatArray(MAX_PUFFS)

    // Ambient particle parameters (size-independent, normalised).
    private val moteX = FloatArray(MOTES)
    private val moteY = FloatArray(MOTES)
    private val moteVx = FloatArray(MOTES)
    private val moteVy = FloatArray(MOTES)
    private val moteSway = FloatArray(MOTES)
    private val moteFreq = FloatArray(MOTES)
    private val motePhase = FloatArray(MOTES)
    private val motePeriod = FloatArray(MOTES)
    private val moteSize = FloatArray(MOTES)

    private val forewing = Path()
    private val hindwing = Path()
    private val wingTip = Path()
    private val bird = Path()

    // ── palette-derived paint (rebuilt when the palette or size changes) ───
    private var paletteFor: MeadowmarkColors? = null
    private var paletteW = -1f
    private var paletteH = -1f
    private val ditherPaint = Paint().apply { asFrameworkPaint().isDither = true }
    private lateinit var skyBrush: Brush
    private lateinit var bloomBrush: Brush
    private lateinit var sunBrush: Brush
    private lateinit var moonBrush: Brush
    private lateinit var meadowBrush: Brush
    private lateinit var hazeBrush: Brush
    private val bandBrush = arrayOfNulls<Brush>(BANDS)
    private val crestBrush = arrayOfNulls<Brush>(BANDS)
    private val grassColor = arrayOfNulls<Color>(BANDS)
    private lateinit var puffBrush: Brush
    private lateinit var moteGlow: Brush
    private lateinit var fireflyGlow: Brush
    private var farHillColor = Color.Unspecified
    private var treeColor = Color.Unspecified
    private var foregroundColor = Color.Unspecified
    private var birdColor = Color.Unspecified
    private var night = 0f
    private var strokeDensity = -1f
    private var crestStroke = Stroke(width = 1f)
    private var birdStroke = Stroke(width = 1f)
    private val wingEdge = Stroke(width = 0.35f)
    private lateinit var mariaBrush: Brush
    private lateinit var shadowBrush: Brush
    private val shadowX = FloatArray(BANDS * SHADOWS_PER_BAND)
    private val shadowY = FloatArray(BANDS * SHADOWS_PER_BAND)
    private val shadowRx = FloatArray(BANDS * SHADOWS_PER_BAND)
    private val shadowRy = FloatArray(BANDS * SHADOWS_PER_BAND)

    init {
        val rnd = SceneRandom(MOTE_SEED)
        for (i in 0 until MOTES) {
            moteX[i] = rnd.nextFloat()
            moteY[i] = rnd.nextFloat()
            moteVx[i] = rnd.range(2.5f, 8f)          // dp/s, a light breeze to the right
            moteVy[i] = rnd.range(-2.2f, 1.2f)
            moteSway[i] = rnd.range(5f, 15f)          // dp
            moteFreq[i] = rnd.range(0.35f, 0.9f)      // rad/s
            motePhase[i] = rnd.range(0f, TWO_PI)
            motePeriod[i] = rnd.range(6f, 11f)        // s
            moteSize[i] = rnd.range(0.9f, 1.7f)       // dp
        }
        buildButterfly()
    }

    /** Builds the per-size geometry; cheap no-op when the size is unchanged. */
    public fun prepare(width: Float, height: Float, density: Float) {
        if (width == w && height == h && density == d) return
        w = width
        h = height
        d = density
        hz = h * MeadowmarkHorizon.FRACTION
        buildRidges()
        buildBands()
        buildStars()
        buildFlowers()
        buildFarClouds()
        paletteFor = null
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Pass 1 — static backdrop
    // ═══════════════════════════════════════════════════════════════════════

    public fun DrawScope.drawBackdrop(colors: MeadowmarkColors) {
        prepare(size.width, size.height, density)
        ensurePalette(colors)
        val canvas = drawContext.canvas

        // Sky.
        if (sky != null) {
            drawRect(sky.brush, Offset.Zero, Size(w, hz + d * 2f))
        } else {
            val skySize = Size(w, hz + d * 2f)
            skyBrush.applyTo(skySize, ditherPaint, 1f)
            canvas.drawRect(0f, 0f, w, hz + d * 2f, ditherPaint)
            bloomBrush.applyTo(skySize, ditherPaint, 1f)
            canvas.drawRect(0f, 0f, w, hz + d * 2f, ditherPaint)
        }

        // Stars (night).
        if (night > 0.01f) {
            for (i in 0 until STARS) {
                drawCircle(colors.sun, starR[i], Offset(starX[i], starY[i]), alpha = starA[i] * night)
            }
        }

        // Sun by day, moon by night, in the same top-left spot (all art is lit from there).
        val sunC = sunCenter()
        if (night < 0.99f) drawCircle(sunBrush, SUN_R * 1.7f * d, sunC, alpha = 1f - night)
        if (night > 0.01f) drawMoon(sunC, night)

        // Far hills and the distant tree line, just above the horizon.
        drawPath(farHills, farHillColor)
        drawPath(treeLine, treeColor)

        // Meadow.
        drawRect(meadowBrush, Offset(0f, hz), Size(w, h - hz))
        drawRect(hazeBrush, Offset(0f, hz - HAZE_UP * d), Size(w, (HAZE_UP + HAZE_DOWN) * d))
        val crestAlpha = 1f - 0.65f * night
        for (b in 0 until BANDS) {
            drawPath(bands[b], bandBrush[b]!!)
            if (b > 0) drawPath(grass[b], grassColor[b]!!)
            drawPath(crests[b], crestBrush[b]!!, alpha = crestAlpha, style = crestStroke)
            // Drifting-cloud shadows lying across the fields (day only).
            if (night < 0.99f) {
                for (k in 0 until SHADOWS_PER_BAND) {
                    val i = b * SHADOWS_PER_BAND + k
                    drawSoft(shadowBrush, shadowX[i], shadowY[i], shadowRx[i], shadowRy[i], 0.16f * (1f - night))
                }
            }
        }

        // Spring flowers scattered through the grass — larger toward the viewer.
        val bloom = 1f - 0.8f * night
        for (i in 0 until FLOWERS) {
            val c = when (flowerKind[i]) {
                0 -> DAISY
                1 -> BUTTERCUP
                2 -> CAMPION
                else -> VIOLET
            }
            val center = Offset(flowerX[i], flowerY[i])
            drawCircle(c, flowerR[i], center, alpha = bloom)
            if (flowerKind[i] == 0 && flowerR[i] > 1.7f * d) {
                drawCircle(BUTTERCUP, flowerR[i] * 0.38f, center, alpha = bloom)
            }
        }

        drawPath(foreground, foregroundColor)
    }

    private fun sunCenter(): Offset = Offset(w * 0.2f, hz * 0.15f + d * 6f)

    private fun DrawScope.drawMoon(c: Offset, alpha: Float) {
        val r = MOON_R * d
        drawCircle(moonBrush, r, c, alpha = alpha)
        // Maria: three soft, darker patches inside the disc.
        drawSoft(mariaBrush, c.x - r * 0.28f, c.y - r * 0.18f, r * 0.34f, r * 0.30f, 0.30f * alpha)
        drawSoft(mariaBrush, c.x + r * 0.22f, c.y + r * 0.12f, r * 0.26f, r * 0.24f, 0.24f * alpha)
        drawSoft(mariaBrush, c.x - r * 0.05f, c.y + r * 0.42f, r * 0.20f, r * 0.16f, 0.18f * alpha)
    }

    /** A soft-edged ellipse from the shared unit radial brush. */
    private fun DrawScope.drawSoft(brush: Brush, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
        withTransform({
            translate(cx, cy)
            scale(rx / UNIT, ry / UNIT, Offset.Zero)
        }) {
            drawCircle(brush, UNIT, Offset.Zero, alpha = alpha)
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Pass 2 — far clouds (static art; the host translates the layer)
    // ═══════════════════════════════════════════════════════════════════════

    public fun DrawScope.drawFarClouds(colors: MeadowmarkColors) {
        prepare(size.width, size.height, density)
        ensurePalette(colors)
        val global = FAR_CLOUD_DAY + (FAR_CLOUD_NIGHT - FAR_CLOUD_DAY) * night
        for (copy in -1..1) {
            translate(left = copy * w) {
                for (i in 0 until puffs) {
                    withTransform({
                        translate(puffX[i], puffY[i])
                        scale(puffSx[i] / UNIT, puffSy[i] / UNIT, Offset.Zero)
                    }) {
                        drawCircle(puffBrush, UNIT, Offset.Zero, alpha = puffA[i] * global)
                    }
                }
            }
        }
    }

    /** Horizontal drift of the far-cloud layer at time [t] seconds, wrapped to the width. */
    public fun farCloudDrift(t: Float, width: Float, density: Float): Float =
        if (width <= 0f) 0f else (t * FAR_CLOUD_SPEED * density) % width

    // ═══════════════════════════════════════════════════════════════════════
    //  Pass 3 — ambient life (per frame)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * @param t scene time in seconds.
     * @param motes number of pollen motes / fireflies (0..[MOTES]).
     * @param butterfly whether the butterfly flies (day only).
     * @param birdPeriod seconds between bird passes; ≤ 0 disables birds.
     */
    public fun DrawScope.drawAmbient(
        colors: MeadowmarkColors,
        t: Float,
        motes: Int,
        butterfly: Boolean,
        birdPeriod: Float,
    ) {
        prepare(size.width, size.height, density)
        ensurePalette(colors)
        val day = 1f - night
        val n = min(motes, MOTES)
        for (i in 0 until n) {
            if (day > 0.01f) drawPollen(i, t, day)
            if (night > 0.01f) drawFirefly(i, t, night)
        }
        if (day > 0.01f) {
            if (butterfly) drawButterfly(t, day)
            if (birdPeriod > 0f) drawBird(t, birdPeriod, day)
        }
    }

    private fun DrawScope.drawPollen(i: Int, t: Float, alpha: Float) {
        val top = h * 0.28f
        val region = h - top
        val span = w + 40f * d
        val sway = moteSway[i] * d
        val x = wrap(moteX[i] * span + moteVx[i] * d * t + sway * sin(moteFreq[i] * t + motePhase[i]), span) - 20f * d
        val y = top + wrap(moteY[i] * region + moteVy[i] * d * t + 0.4f * sway * cos(0.7f * moteFreq[i] * t + motePhase[i]), region)
        val life = sin(PI.toFloat() * frac(t / motePeriod[i] + motePhase[i] / TWO_PI))
        val a = life * life * alpha
        if (a < 0.02f) return
        val r = moteSize[i] * d
        drawSoftWarm(moteGlow, x, y, r * 4f, 0.30f * a)
        drawCircle(POLLEN, r, Offset(x, y), alpha = 0.9f * a)
    }

    private fun DrawScope.drawFirefly(i: Int, t: Float, alpha: Float) {
        val top = hz + 14f * d
        val region = h - top
        val span = w + 40f * d
        val sway = moteSway[i] * d
        val slow = 0.4f
        val x = wrap(moteX[i] * span + moteVx[i] * d * t * slow * (if (i % 2 == 0) 1f else -1f) +
            sway * sin(moteFreq[i] * t + motePhase[i]), span) - 20f * d
        val y = top + wrap(moteY[i] * region + 0.7f * sway * cos(0.8f * moteFreq[i] * t + motePhase[i]), region)
        val pulse = sin(TWO_PI * t / (motePeriod[i] * 0.45f) + motePhase[i]).coerceAtLeast(0f).pow(3)
        val a = pulse * alpha
        if (a < 0.02f) return
        drawSoftWarm(fireflyGlow, x, y, 10f * d, 0.55f * a)
        drawCircle(FIREFLY, 1.3f * d, Offset(x, y), alpha = a)
    }

    private fun DrawScope.drawSoftWarm(brush: Brush, x: Float, y: Float, r: Float, alpha: Float) {
        withTransform({
            translate(x, y)
            scale(r / UNIT, r / UNIT, Offset.Zero)
        }) {
            drawCircle(brush, UNIT, Offset.Zero, alpha = alpha)
        }
    }

    private fun DrawScope.drawButterfly(t: Float, alpha: Float) {
        val mh = h - hz
        // A wandering Lissajous path over the meadow, with a little flutter.
        val a1 = 0.11f
        val a2 = 0.43f
        val b1 = 0.15f
        val b2 = 0.57f
        val x = w * (0.5f + 0.36f * sin(a1 * t + 0.6f) + 0.07f * sin(a2 * t))
        val y = hz + mh * (0.42f + 0.2f * sin(b1 * t + 2.1f) + 0.05f * sin(b2 * t)) + 3f * d * sin(t * 10.5f)
        val vx = w * (0.36f * a1 * cos(a1 * t + 0.6f) + 0.07f * a2 * cos(a2 * t))
        val vy = mh * (0.2f * b1 * cos(b1 * t + 2.1f) + 0.05f * b2 * cos(b2 * t))
        val heading = atan2(vy, vx) * RAD_TO_DEG + 90f
        val flap = 0.18f + 0.82f * abs(cos(t * TWO_PI * 3.1f))
        val s = 1.05f * d
        withTransform({
            translate(x, y)
            rotate(heading, Offset.Zero)
            scale(s, s, Offset.Zero)
        }) {
            for (side in 0..1) {
                val sx = if (side == 0) flap else -flap
                scale(sx, 1f, Offset.Zero) {
                    drawPath(hindwing, WING_WHITE, alpha = alpha)
                    drawPath(forewing, WING_WHITE, alpha = alpha)
                    drawPath(wingTip, WING_ORANGE, alpha = alpha)
                    drawPath(forewing, WING_EDGE, alpha = 0.45f * alpha, style = wingEdge)
                }
            }
            drawLine(BODY, Offset(0f, -2.2f), Offset(0f, 3.2f), strokeWidth = 0.9f, cap = StrokeCap.Round, alpha = alpha)
            drawCircle(BODY, 0.75f, Offset(0f, -2.6f), alpha = alpha)
        }
    }

    private fun DrawScope.drawBird(t: Float, period: Float, alpha: Float) {
        val cycle = floor(t / period)
        val local = t - cycle * period
        val duration = 11f
        if (local >= duration) return
        val hash = frac(sin(cycle * 12.9898f + 4.1f) * 43758.547f)
        val p = local / duration
        val leftToRight = (cycle.toInt() and 1) == 0
        val x0 = -24f * d
        val x1 = w + 24f * d
        val x = if (leftToRight) x0 + (x1 - x0) * p else x1 - (x1 - x0) * p
        val y = hz * (0.12f + 0.22f * hash) + 4f * d * sin(local * 0.9f)
        drawOneBird(x, y, local * TWO_PI * 2.3f, if (leftToRight) 1f else -1f, alpha)
        if (hash > 0.45f) {
            drawOneBird(x - 17f * d * (if (leftToRight) 1f else -1f), y + 7f * d, local * TWO_PI * 2.3f + 0.9f, if (leftToRight) 1f else -1f, alpha * 0.9f)
        }
    }

    private fun DrawScope.drawOneBird(x: Float, y: Float, phase: Float, dir: Float, alpha: Float) {
        val s = d
        val tip = sin(phase) * 2.8f       // wingtips rise and fall
        val shoulder = -1.6f - 0.6f * sin(phase + 0.6f)
        bird.rewind()
        bird.moveTo(x - 6.2f * s, y + tip * s)
        bird.quadraticTo(x - 3f * s, y + shoulder * s, x + 0.4f * dir * s, y + 0.6f * s)
        bird.quadraticTo(x + 3f * s, y + shoulder * s, x + 6.2f * s, y + tip * s)
        drawPath(bird, birdColor, alpha = 0.72f * alpha, style = birdStroke)
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Palette
    // ═══════════════════════════════════════════════════════════════════════

    private fun ensurePalette(c: MeadowmarkColors) {
        if (c === paletteFor && paletteW == w && paletteH == h) return
        paletteFor = c
        paletteW = w
        paletteH = h
        night = c.night

        val sunC = sunCenter()
        val bloomR = w * 0.62f
        val bloomStrength = 0.42f + (0.26f - 0.42f) * night
        val glow = lerp(SUN_GLOW, MOON_GLOW, night)
        if (sky != null) {
            sky.update(hz, LOW_STOP, sunC.x, sunC.y, bloomR, bloomStrength, c.skyHigh, c.skyLow, c.horizonHaze, glow)
        } else {
            skyBrush = Brush.verticalGradient(
                0f to c.skyHigh, LOW_STOP to c.skyLow, 1f to c.horizonHaze,
                startY = 0f, endY = hz,
            )
            // Gaussian bloom, matching the shader: exp(-3 d²).
            bloomBrush = Brush.radialGradient(
                0f to glow.copy(alpha = bloomStrength),
                0.25f to glow.copy(alpha = bloomStrength * 0.83f),
                0.5f to glow.copy(alpha = bloomStrength * 0.47f),
                0.75f to glow.copy(alpha = bloomStrength * 0.185f),
                1f to glow.copy(alpha = 0f),
                center = sunC, radius = bloomR,
            )
        }
        sunBrush = Brush.radialGradient(
            0f to SUN_CORE, 0.5f to SUN_CORE, 0.58f to c.sun, 0.66f to c.sun.copy(alpha = 0.55f),
            0.82f to c.sun.copy(alpha = 0.12f), 1f to c.sun.copy(alpha = 0f),
            center = sunC, radius = SUN_R * 1.7f * d,
        )
        moonBrush = Brush.radialGradient(
            0f to MOON_CENTER, 0.62f to MOON_MID, 1f to MOON_LIMB,
            center = Offset(sunC.x - MOON_R * 0.18f * d, sunC.y - MOON_R * 0.18f * d), radius = MOON_R * 1.12f * d,
        )

        farHillColor = lerp(c.horizonHaze, c.meadowMid, 0.36f)
        treeColor = lerp(c.horizonHaze, c.meadowDeep, 0.52f)
        val hazedLight = lerp(c.meadowLight, c.horizonHaze, 0.32f)
        meadowBrush = Brush.verticalGradient(
            0f to hazedLight, 0.5f to c.meadowMid, 1f to c.meadowDeep,
            startY = hz, endY = h,
        )
        hazeBrush = Brush.verticalGradient(
            0f to c.horizonHaze.copy(alpha = 0f),
            HAZE_UP / (HAZE_UP + HAZE_DOWN) to c.horizonHaze.copy(alpha = 0.55f),
            1f to c.horizonHaze.copy(alpha = 0f),
            startY = hz - HAZE_UP * d, endY = hz + HAZE_DOWN * d,
        )
        val tops = arrayOf(
            lerp(c.meadowLight, c.horizonHaze, 0.16f),
            lerp(c.meadowLight, c.meadowMid, 0.3f),
            lerp(c.meadowMid, c.meadowLight, 0.18f),
        )
        val bottoms = arrayOf(
            lerp(c.meadowLight, c.meadowMid, 0.6f),
            lerp(c.meadowMid, c.meadowDeep, 0.5f),
            c.meadowDeep,
        )
        for (b in 0 until BANDS) {
            bandBrush[b] = Brush.verticalGradient(
                0f to tops[b], 0.35f to lerp(tops[b], bottoms[b], 0.55f), 1f to bottoms[b],
                startY = bandTop[b], endY = h,
            )
            val light = lerp(tops[b], Color.White, 0.35f + 0.1f * b)
            crestBrush[b] = Brush.horizontalGradient(
                0f to light.copy(alpha = 0.75f), 0.55f to light.copy(alpha = 0.32f), 1f to light.copy(alpha = 0.12f),
                startX = 0f, endX = w,
            )
            grassColor[b] = lerp(tops[b], c.meadowDeep, 0.38f)
        }
        foregroundColor = lerp(c.meadowDeep, Color.Black, 0.16f)
        birdColor = lerp(c.skyHigh, BIRD_INK, 0.62f)
        if (strokeDensity != d) {
            strokeDensity = d
            crestStroke = Stroke(width = 1.1f * d, cap = StrokeCap.Round)
            birdStroke = Stroke(width = 1.3f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)
        }

        val cloudTint = lerp(Color.White, lerp(c.skyLow, MOON_GLOW, 0.35f), night)
        puffBrush = Brush.radialGradient(
            0f to cloudTint, 0.45f to cloudTint.copy(alpha = 0.86f), 0.75f to cloudTint.copy(alpha = 0.36f),
            1f to cloudTint.copy(alpha = 0f),
            center = Offset.Zero, radius = UNIT,
        )
        moteGlow = Brush.radialGradient(
            0f to POLLEN, 0.4f to POLLEN.copy(alpha = 0.45f), 1f to POLLEN.copy(alpha = 0f),
            center = Offset.Zero, radius = UNIT,
        )
        fireflyGlow = Brush.radialGradient(
            0f to FIREFLY, 0.3f to FIREFLY.copy(alpha = 0.5f), 1f to FIREFLY.copy(alpha = 0f),
            center = Offset.Zero, radius = UNIT,
        )
        shadowBrush = Brush.radialGradient(
            0f to c.meadowDeep, 0.6f to c.meadowDeep.copy(alpha = 0.6f), 1f to c.meadowDeep.copy(alpha = 0f),
            center = Offset.Zero, radius = UNIT,
        )
        mariaBrush = Brush.radialGradient(
            0f to MARIA, 0.55f to MARIA.copy(alpha = 0.7f), 1f to MARIA.copy(alpha = 0f),
            center = Offset.Zero, radius = UNIT,
        )
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Geometry builders (run once per size)
    // ═══════════════════════════════════════════════════════════════════════

    private fun buildRidges() {
        // Far hills: a soft double-sine ridge 3–10 dp above the horizon.
        farHills.rewind()
        farHills.moveTo(0f, hz + d)
        var x = 0f
        val step = 3f * d
        while (x <= w + step) {
            val u = x / w
            val k = (0.5f + 0.5f * sin(u * TWO_PI * 1.3f + 0.7f)) * (0.55f + 0.45f * sin(u * TWO_PI * 2.9f + 2.1f))
            farHills.lineTo(x, hz - (3f + 7.5f * k) * d)
            x += step
        }
        farHills.lineTo(w + step, hz + d)
        farHills.close()

        // Tree line: clusters of small rounded canopies.
        val rnd = SceneRandom(TREE_SEED)
        val n = TREE_SAMPLES
        val heights = FloatArray(n + 1)
        var tx = rnd.range(0f, 12f) * d
        while (tx < w + 8f * d) {
            val cluster = rnd.nextFloat() < 0.72f
            if (cluster) {
                val r = rnd.range(2.2f, 4.8f) * d
                for (i in 0..n) {
                    val px = w * i / n
                    val dx = (px - tx) / r
                    if (dx > -1f && dx < 1f) heights[i] = max(heights[i], r * 0.85f * sqrt(1f - dx * dx))
                }
                tx += r * rnd.range(0.9f, 1.5f)
            } else {
                tx += rnd.range(10f, 34f) * d
            }
        }
        treeLine.rewind()
        treeLine.moveTo(0f, hz + d)
        for (i in 0..n) treeLine.lineTo(w * i / n, hz - 0.8f * d - heights[i])
        treeLine.lineTo(w, hz + d)
        treeLine.close()
    }

    private fun buildBands() {
        val mh = h - hz
        val rnd = SceneRandom(BAND_SEED)
        for (b in 0 until BANDS) {
            val base = hz + mh * BAND_BASE[b]
            val amp = BAND_AMP[b] * d
            val f1 = rnd.range(0.7f, 1.3f)
            val f2 = rnd.range(1.8f, 2.8f)
            val p1 = rnd.range(0f, TWO_PI)
            val p2 = rnd.range(0f, TWO_PI)
            val path = bands[b]
            val crest = crests[b]
            path.rewind()
            crest.rewind()
            var top = Float.MAX_VALUE
            var x = 0f
            val step = 4f * d
            var first = true
            while (x <= w + step) {
                val y = crestY(x, base, amp, f1, f2, p1, p2)
                top = min(top, y)
                if (first) {
                    path.moveTo(0f, y); crest.moveTo(0f, y); first = false
                } else {
                    path.lineTo(x, y); crest.lineTo(x, y)
                }
                x += step
            }
            path.lineTo(w + step, h)
            path.lineTo(0f, h)
            path.close()
            bandTop[b] = top

            // Soft cloud shadows inside this band, flattened by perspective.
            for (k in 0 until SHADOWS_PER_BAND) {
                val i = b * SHADOWS_PER_BAND + k
                val next = if (b + 1 < BANDS) hz + mh * BAND_BASE[b + 1] else h
                shadowX[i] = w * (k + rnd.range(0.2f, 0.8f)) / SHADOWS_PER_BAND
                shadowY[i] = base + (next - base) * rnd.range(0.35f, 0.7f)
                shadowRx[i] = w * rnd.range(0.16f, 0.26f) * (0.7f + 0.3f * b)
                shadowRy[i] = shadowRx[i] * (0.16f + 0.06f * b)
            }

            // Grass tufts along the crest (not on the farthest band — too distant to resolve).
            val g = grass[b]
            g.rewind()
            if (b > 0) {
                val gr = SceneRandom(BAND_SEED + 31L * b)
                val minH = if (b == 1) 2.6f else 5f
                val maxH = if (b == 1) 5.5f else 10.5f
                val baseW = (if (b == 1) 0.9f else 1.4f) * d
                var gx = gr.range(0f, 4f) * d
                while (gx < w + 4f * d) {
                    val tuft = 0.45f + 0.55f * (0.5f + 0.5f * sin(gx / w * TWO_PI * 5.3f + b))
                    val bh = gr.range(minH, maxH) * tuft * d
                    val lean = gr.range(-0.45f, 0.35f) * bh
                    val y = crestY(gx, base, amp, f1, f2, p1, p2) + 0.6f * d
                    blade(g, gx, y, baseW, bh, lean)
                    gx += gr.range(if (b == 1) 2.4f else 3f, if (b == 1) 5f else 6f) * d
                }
            }
        }

        // Foreground grass along the bottom edge (it frames the meadow above the bottom bar).
        foreground.rewind()
        val fr = SceneRandom(BAND_SEED + 997L)
        var fx = fr.range(0f, 3f) * d
        while (fx < w + 4f * d) {
            val tuft = 0.4f + 0.6f * (0.5f + 0.5f * sin(fx / w * TWO_PI * 3.7f + 1.3f))
            val bh = fr.range(9f, 22f) * tuft * d
            blade(foreground, fx, h + d, 1.9f * d, bh, fr.range(-0.5f, 0.4f) * bh)
            fx += fr.range(2.6f, 5.5f) * d
        }
    }

    private fun crestY(x: Float, base: Float, amp: Float, f1: Float, f2: Float, p1: Float, p2: Float): Float {
        val u = x / w
        return base - amp * (0.62f * sin(u * TWO_PI * f1 + p1) + 0.38f * sin(u * TWO_PI * f2 + p2))
    }

    /** One curved grass blade: a slim leaf from (x±bw, y) to a leaning tip. */
    private fun blade(p: Path, x: Float, y: Float, bw: Float, bh: Float, lean: Float) {
        p.moveTo(x - bw, y)
        p.quadraticTo(x - bw * 0.15f + lean * 0.35f, y - bh * 0.62f, x + lean, y - bh)
        p.quadraticTo(x + bw * 0.25f + lean * 0.35f, y - bh * 0.55f, x + bw, y)
        p.close()
    }

    private fun buildStars() {
        val rnd = SceneRandom(STAR_SEED)
        for (i in 0 until STARS) {
            starX[i] = rnd.nextFloat() * w
            starY[i] = hz * 0.9f * rnd.nextFloat().pow(1.5f)
            val bright = rnd.nextFloat()
            starR[i] = (0.45f + 0.8f * bright * bright) * d
            starA[i] = 0.35f + 0.6f * rnd.nextFloat()
        }
    }

    private fun buildFlowers() {
        val rnd = SceneRandom(FLOWER_SEED)
        val mh = h - hz
        for (i in 0 until FLOWERS) {
            val depth = 0.05f + 0.95f * rnd.nextFloat().pow(0.8f)
            flowerX[i] = rnd.nextFloat() * w
            flowerY[i] = hz + mh * depth
            flowerR[i] = (0.55f + 1.9f * depth.pow(1.5f)) * d * rnd.range(0.8f, 1.15f)
            val k = rnd.nextFloat()
            flowerKind[i] = when {
                k < 0.42f -> 0
                k < 0.72f -> 1
                k < 0.86f -> 2
                else -> 3
            }
        }
    }

    private fun buildFarClouds() {
        val rnd = SceneRandom(CLOUD_SEED)
        puffs = 0
        for (bank in 0 until CLOUD_BANKS) {
            val yFrac = rnd.range(0.56f, 0.86f)
            val cy = hz * yFrac
            val scale = 1.15f - 0.45f * (yFrac - 0.56f) / 0.3f // smaller nearer the horizon
            val bw = rnd.range(78f, 124f) * d * scale
            val bh = bw * 0.30f
            val cx = w * (bank + rnd.range(0.15f, 0.85f)) / CLOUD_BANKS
            // Flat base: three wide, low ellipses.
            for (k in 0 until 3) {
                addPuff(cx + (k - 1) * bw * 0.3f + rnd.range(-0.05f, 0.05f) * bw, cy, bw * 0.3f, bh * 0.42f, 0.95f)
            }
            // Billows on top.
            val tops = 3 + (rnd.nextFloat() * 2f).toInt()
            for (k in 0 until tops) {
                val u = (k + 0.5f) / tops - 0.5f
                val r = bh * rnd.range(0.48f, 0.78f) * (1f - abs(u) * 0.6f)
                addPuff(cx + u * bw * 0.78f, cy - bh * 0.32f - r * 0.35f, r, r * 0.9f, rnd.range(0.75f, 1f))
            }
        }
    }

    private fun addPuff(x: Float, y: Float, sx: Float, sy: Float, a: Float) {
        if (puffs >= MAX_PUFFS) return
        puffX[puffs] = x
        puffY[puffs] = y
        puffSx[puffs] = sx
        puffSy[puffs] = sy
        puffA[puffs] = a
        puffs++
    }

    private fun buildButterfly() {
        // Unit geometry (≈ dp), right-hand wings; head toward -y.
        forewing.apply {
            moveTo(0.3f, -0.6f)
            cubicTo(2.4f, -4.9f, 6.6f, -5.6f, 7.2f, -3.3f)
            cubicTo(7.5f, -1.4f, 4.3f, 0.2f, 0.4f, 0.5f)
            close()
        }
        hindwing.apply {
            moveTo(0.4f, 0.3f)
            cubicTo(4.5f, 0.3f, 6.2f, 2.7f, 5f, 4.7f)
            cubicTo(3.7f, 6.3f, 1.2f, 4.7f, 0.3f, 1.6f)
            close()
        }
        wingTip.apply {
            moveTo(4.1f, -4.7f)
            cubicTo(5.7f, -5.5f, 7.3f, -4.7f, 7.2f, -3.3f)
            cubicTo(7.1f, -2.3f, 5.9f, -1.9f, 4.9f, -2.2f)
            cubicTo(4.3f, -2.9f, 3.9f, -3.8f, 4.1f, -4.7f)
            close()
        }
    }

    public companion object {
        private const val TWO_PI = (PI * 2).toFloat()
        private const val RAD_TO_DEG = (180.0 / PI).toFloat()
        private const val UNIT = 64f

        private const val BANDS = 3
        private val BAND_BASE = floatArrayOf(0.16f, 0.44f, 0.76f)
        private val BAND_AMP = floatArrayOf(6f, 12f, 16f)
        private const val STARS = 72
        private const val SHADOWS_PER_BAND = 2
        private const val FLOWERS = 130
        private const val CLOUD_BANKS = 3
        private const val MAX_PUFFS = 3 * 8
        public const val MOTES: Int = 18
        private const val TREE_SAMPLES = 360

        private const val LOW_STOP = 0.72f
        private const val HAZE_UP = 26f
        private const val HAZE_DOWN = 46f
        private const val SUN_R = 24f
        private const val MOON_R = 15f
        private const val FAR_CLOUD_SPEED = 2.6f // dp per second
        private const val FAR_CLOUD_DAY = 0.8f
        private const val FAR_CLOUD_NIGHT = 0.3f

        private const val MOTE_SEED = 0x4D4D_0001L
        private const val TREE_SEED = 0x4D4D_0002L
        private const val BAND_SEED = 0x4D4D_0003L
        private const val STAR_SEED = 0x4D4D_0004L
        private const val FLOWER_SEED = 0x4D4D_0005L
        private const val CLOUD_SEED = 0x4D4D_0006L

        // Fixed art colours (palette-independent accents of the scene).
        private val SUN_CORE = Color(0xFFFFFCF0)
        private val SUN_GLOW = Color(0xFFFFF6E0)
        private val MOON_CENTER = Color(0xFFF6F8FF)
        private val MOON_MID = Color(0xFFE6EBFA)
        private val MOON_LIMB = Color(0xFFBAC4E0)
        private val MOON_GLOW = Color(0xFFC9D5FF)
        private val MARIA = Color(0xFF7E8BB3)
        private val DAISY = Color(0xFFFFFFFF)
        private val BUTTERCUP = Color(0xFFF7C531)
        private val CAMPION = Color(0xFFF29CB8)
        private val VIOLET = Color(0xFFA394EC)
        private val POLLEN = Color(0xFFFFF7DC)
        private val FIREFLY = Color(0xFFD8FF8A)
        private val WING_WHITE = Color(0xFFFBFBF6)
        private val WING_ORANGE = Color(0xFFF0862A)
        private val WING_EDGE = Color(0xFF6B6658)
        private val BODY = Color(0xFF3B3328)
        private val BIRD_INK = Color(0xFF243040)

        private fun frac(x: Float): Float = x - floor(x)
        private fun wrap(x: Float, span: Float): Float {
            val r = x % span
            return if (r < 0f) r + span else r
        }
    }
}
