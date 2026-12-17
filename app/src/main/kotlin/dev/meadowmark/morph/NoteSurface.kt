// SPDX-License-Identifier: MIT
package dev.meadowmark.morph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.meadowmark.scene.LocalMeadowmarkHorizon
import dev.meadowmark.scene.MeadowmarkHorizon
import dev.meadowmark.scene.SceneRandom
import dev.meadowmark.theme.Meadowmark
import dev.meadowmark.theme.MeadowmarkColors

/**
 * Paints a note's backing surface: a cloud above the horizon, a river stone
 * below it, and a true point-by-point morph while the note crosses the line.
 *
 * Only the surface changes — the card's bounds, padding and text are never
 * touched, so scrolling stays perfectly stable. The card's content is moved to
 * its own layer, so when the surface re-draws during a crossing the text is
 * not re-recorded. Cards entirely above or entirely below the seam do no work
 * at all while scrolling.
 *
 * @param key a stable id for the note (its event id); seeds its lobe and stone pattern.
 */
@Composable
public fun Modifier.meadowmarkNoteSurface(key: String): Modifier {
    val horizon = LocalMeadowmarkHorizon.current
    val colors = Meadowmark.colors
    val density = LocalDensity.current.density
    val textures = LocalMeadowmarkTextures.current
    val material = remember(colors, density, textures) { NoteMaterial(colors, density, textures) }
    val seed = remember(key) { SceneRandom.seedOf(key) }
    return this then NoteSurfaceElement(key, seed, material, horizon)
}

/**
 * The note's inner core (where every cloud valley and stone edge stays clear of):
 * use it to clip press feedback so ripples stay inside the surface.
 */
public val MeadowmarkNoteCoreShape: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = density.density
        return Outline.Rounded(
            RoundRect(
                left = NoteContour.SIDE_INSET * d,
                top = NoteContour.TOP_INSET * d,
                right = size.width - NoteContour.SIDE_INSET * d,
                bottom = size.height - NoteContour.BOTTOM_INSET * d,
                cornerRadius = CornerRadius(16f * d),
            ),
        )
    }
}

/** Small offline-generated seamless grain tiles supplied by the thin app adapter. */
@Immutable
public class MeadowmarkTextureSet(
    public val cloudGrain: ImageBitmap,
    public val stoneGrain: ImageBitmap,
)

/** Null outside the app adapter, so the standalone engine retains its light fallback. */
public val LocalMeadowmarkTextures = staticCompositionLocalOf<MeadowmarkTextureSet?> { null }

/** Palette-derived paint shared by every note surface (one instance per palette). */
@Immutable
public class NoteMaterial(
    colors: MeadowmarkColors,
    public val density: Float,
    internal val textures: MeadowmarkTextureSet? = null,
) {
    public val seamHalf: Float = MeadowmarkHorizon.SEAM_HALF_DP * density
    internal val night = colors.night
    internal val cloudTop = colors.cloud
    internal val cloudBottom = colors.cloudShade
    internal val stoneTop: Color = lerp(colors.stone, Color.White, 0.14f - 0.1f * night)
    internal val stoneBody: Color = colors.stone
    internal val stoneBottom: Color = stoneShade(colors)
    internal val stoneEdge: Color = colors.stoneDeep
    internal val moss: Color = colors.moss
    internal val mossGlow: Color = lerp(colors.moss, Color.White, 0.32f)
    internal val lichen: Color = colors.lichen
    internal val cloudEdge: Color = lerp(colors.cloudShade, colors.skyHigh, 0.35f)
    internal val rim: Color = lerp(Color.White, MOONLIGHT, night)
    internal val rimAlpha: Float = 0.42f * night
    internal val stoneGlint: Color = lerp(Color.White, MOONLIGHT, night)
    internal val stoneGlintAlpha: Float = 0.34f - 0.2f * night
    internal val shadowAlpha: Float = 0.22f + 0.18f * night

    /** In horizon space (0 = horizon): transparent above the seam, opaque below. */
    internal val stoneMask: Brush = Brush.verticalGradient(
        0f to Color.Transparent, 1f to Color.Black,
        startY = -seamHalf, endY = seamHalf,
    )
    internal val contactShadow: Brush = Brush.radialGradient(
        0f to SHADOW, 0.5f to SHADOW.copy(alpha = 0.55f), 1f to SHADOW.copy(alpha = 0f),
        center = Offset.Zero, radius = UNIT,
    )
    internal val glint: Brush = Brush.radialGradient(
        0f to stoneGlint, 0.5f to stoneGlint.copy(alpha = 0.45f), 1f to stoneGlint.copy(alpha = 0f),
        center = Offset.Zero, radius = UNIT,
    )
    internal val rimStroke = Stroke(width = 1.2f * density)
    internal val edgeStroke = Stroke(width = 1f * density)

    public companion object {
        internal const val UNIT = 64f
        private val SHADOW = Color(0xFF14200F)
        private val MOONLIGHT = Color(0xFFD9E2FF)

        /** The darkest tone the stone gradient reaches (text contrast is tested against it). */
        public fun stoneShade(colors: MeadowmarkColors): Color = lerp(colors.stone, colors.stoneMid, 0.35f)
    }
}

/**
 * Per-note surface state: the contour, cached paths and size-dependent brushes.
 * Usable directly from any [DrawScope] (the screenshot tests do exactly that).
 */
public class NoteSurfacePainter {
    public val contour: NoteContour = NoteContour()
    private val cloudPath = Path()
    private val stonePath = Path()
    private val morphPath = Path()
    private val texture = NoteTexture()
    private val morph = FloatArray(NoteContour.MAX_POINTS * 2)
    private var builtW = -1f
    private var builtH = -1f
    private var builtSeed = 0L
    private var brushFor: NoteMaterial? = null
    private var brushH = -1f
    private lateinit var cloudBrush: Brush
    private lateinit var cloudVolumeBrush: Brush
    private lateinit var stoneBrush: Brush
    private lateinit var rimBrush: Brush
    private lateinit var edgeBrush: Brush
    private lateinit var stoneEdge: Brush
    private var cloudGrainBrush: Brush? = null
    private var stoneGrainBrush: Brush? = null

    public fun ensure(w: Float, h: Float, density: Float, seed: Long) {
        if (w == builtW && h == builtH && seed == builtSeed) return
        builtW = w
        builtH = h
        builtSeed = seed
        contour.build(w, h, density, seed)
        cloudPath.catmullRom(contour.cloud, contour.count)
        stonePath.catmullRom(contour.stone, contour.count)
        texture.build(w, h, density, seed)
        brushFor = null
    }

    /** Which material a card of height [h] shows when the horizon is at [hz] (card-local). */
    public fun phase(h: Float, hz: Float, seamHalf: Float): Int = when {
        hz.isNaN() -> PHASE_CLOUD
        h + OVERSHOOT_PX <= hz - seamHalf -> PHASE_CLOUD
        -contour.overshootTop - OVERSHOOT_PX >= hz + seamHalf -> PHASE_STONE
        else -> PHASE_MORPH
    }

    /**
     * Draws the surface for a card whose local horizon is [hz] px below its top
     * (negative = horizon above the card; NaN = no landscape, always cloud).
     */
    public fun DrawScope.drawSurface(m: NoteMaterial, hz: Float) {
        val w = size.width
        val h = size.height
        ensureBrushes(m, h)
        val seam = m.seamHalf
        val phase = phase(h, hz, seam)
        val path = when (phase) {
            PHASE_CLOUD -> cloudPath
            PHASE_STONE -> stonePath
            else -> buildMorph(hz, seam)
        }

        // Contact shadow where the bottom of the note rests on the meadow.
        val grounded = if (phase == PHASE_CLOUD) 0f else NoteContour.smoothstep(hz - seam, hz + seam, h)
        if (grounded > 0.01f) {
            withTransform({
                translate(w * 0.5f, h - 1.5f * m.density)
                scale(w * 0.5f / NoteMaterial.UNIT, 9f * m.density / NoteMaterial.UNIT, Offset.Zero)
            }) {
                drawCircle(m.contactShadow, NoteMaterial.UNIT, Offset.Zero, alpha = m.shadowAlpha * grounded)
            }
        }

        if (phase != PHASE_STONE) {
            drawPath(path, cloudBrush)
            cloudGrainBrush?.let { drawPath(path, it, alpha = 0.42f) }
            drawPath(path, cloudVolumeBrush)
            // Baked cloud-volume shading is clipped to the current contour; the
            // tiny marks are generated once per note, never in the frame loop.
            clipPath(path) {
                drawPath(texture.cloudLight, color = Color.White.copy(alpha = 0.34f))
                drawPath(texture.cloudShade, color = m.cloudEdge.copy(alpha = 0.36f))
            }
            if (m.night < 0.5f) drawPath(path, edgeBrush, alpha = 0.55f * (1f - m.night * 2f), style = m.edgeStroke)
        }
        if (phase == PHASE_STONE) {
            drawStone(path, m)
        } else if (phase == PHASE_MORPH) {
            // Stone fades in across the seam, in screen space, at every pixel.
            val top = (hz - seam).coerceAtLeast(-contour.overshootTop - OVERSHOOT_PX)
            val canvas = drawContext.canvas.nativeCanvas
            val save = canvas.saveLayer(-OVERSHOOT_PX, top, w + OVERSHOOT_PX, h + OVERSHOOT_PX, null)
            drawStone(path, m)
            translate(top = hz) {
                drawRect(
                    m.stoneMask,
                    // Start a few px above the layer: its bounds are rounded out to whole
                    // pixels, and the mask is fully transparent up there anyway.
                    topLeft = Offset(-OVERSHOOT_PX - 4f, top - hz - 4f),
                    size = Size(w + 2f * OVERSHOOT_PX + 8f, h + OVERSHOOT_PX - top + 8f),
                    blendMode = BlendMode.DstIn,
                )
            }
            canvas.restoreToCount(save)
        }
        // Light from the top-left: a soft rim (moonlight at night, barely-there by day).
        if (m.rimAlpha > 0.01f) drawPath(path, rimBrush, alpha = m.rimAlpha, style = m.rimStroke)
    }

    private fun DrawScope.drawStone(path: Path, m: NoteMaterial) {
        drawPath(path, stoneBrush)
        stoneGrainBrush?.let { drawPath(path, it, alpha = 0.58f) }
        // Mineral grain, lichen and restrained moss are clipped to the stone
        // itself. Marks occupy only the 17 dp perimeter, preserving a quiet,
        // high-contrast content core on both day and night palettes.
        clipPath(path) {
            drawPath(texture.stoneGrain, color = m.stoneEdge.copy(alpha = 0.13f))
            drawPath(texture.stoneLight, color = m.rim.copy(alpha = 0.18f))
            drawPath(texture.lichen, color = m.lichen.copy(alpha = 0.28f))
            if (m.night > 0.5f) {
                // Two quiet passes make the moss feel moonlit without a costly blur layer.
                drawPath(texture.moss, color = m.mossGlow.copy(alpha = 0.12f))
            }
            drawPath(texture.moss, color = m.moss.copy(alpha = if (m.night > 0.5f) 0.27f else 0.24f))
        }
        // A soft sheen toward the light (top-left), kept well inside the outline.
        val w = size.width
        val h = size.height
        withTransform({
            translate(w * 0.3f, minOf(h * 0.24f, 60f * m.density))
            scale(w * 0.26f / NoteMaterial.UNIT, minOf(h * 0.2f, 46f * m.density) / NoteMaterial.UNIT, Offset.Zero)
        }) {
            drawCircle(m.glint, NoteMaterial.UNIT, Offset.Zero, alpha = m.stoneGlintAlpha)
        }
        drawPath(path, stoneEdge, alpha = 0.5f, style = m.edgeStroke)
    }

    private fun ensureBrushes(m: NoteMaterial, h: Float) {
        if (m === brushFor && h == brushH) return
        brushFor = m
        brushH = h
        cloudGrainBrush = m.textures?.cloudGrain?.let(::TiledTextureBrush)
        stoneGrainBrush = m.textures?.stoneGrain?.let(::TiledTextureBrush)
        val top = -contour.overshootTop
        cloudBrush = Brush.verticalGradient(
            0f to m.cloudTop, 0.5f to m.cloudTop, 1f to m.cloudBottom,
            startY = top, endY = h,
        )
        // Cool, soft underside shading gives the cloud lobes depth without
        // changing the stone treatment or intruding into note content.
        cloudVolumeBrush = Brush.verticalGradient(
            0f to Color.Transparent,
            0.58f to Color.Transparent,
            0.78f to m.cloudEdge.copy(alpha = 0.10f),
            1f to m.cloudEdge.copy(alpha = 0.32f),
            startY = top,
            endY = h,
        )
        stoneBrush = Brush.verticalGradient(
            0f to m.stoneTop, 0.4f to m.stoneBody, 1f to m.stoneBottom,
            startY = 0f, endY = h,
        )
        rimBrush = Brush.verticalGradient(
            0f to m.rim, 0.3f to m.rim.copy(alpha = 0.35f), 0.6f to m.rim.copy(alpha = 0f),
            startY = top, endY = minOf(h, top + 90f * m.density),
        )
        edgeBrush = Brush.verticalGradient(
            0f to m.cloudEdge.copy(alpha = 0f), 0.55f to m.cloudEdge.copy(alpha = 0.25f), 1f to m.cloudEdge,
            startY = top, endY = h,
        )
        stoneEdge = Brush.verticalGradient(
            0f to m.stoneEdge.copy(alpha = 0f), 0.6f to m.stoneEdge.copy(alpha = 0.25f), 1f to m.stoneEdge,
            startY = 0f, endY = h,
        )
    }

    private fun buildMorph(hz: Float, seam: Float): Path {
        val n = contour.count
        val c = contour.cloud
        val s = contour.stone
        val lo = hz - seam
        val hi = hz + seam
        for (i in 0 until n) {
            val x = i * 2
            val y = x + 1
            // Solve the point's own screen-space seam weight: use the
            // interpolated point Y, not the card centre or a shared card phase.
            var t = NoteContour.smoothstep(lo, hi, (c[y] + s[y]) * 0.5f)
            repeat(3) {
                val pointY = c[y] + (s[y] - c[y]) * t
                t = NoteContour.smoothstep(lo, hi, pointY)
            }
            morph[x] = c[x] + (s[x] - c[x]) * t
            morph[y] = c[y] + (s[y] - c[y]) * t
        }
        morphPath.catmullRom(morph, n)
        return morphPath
    }

    public companion object {
        public const val PHASE_CLOUD: Int = 0
        public const val PHASE_MORPH: Int = 1
        public const val PHASE_STONE: Int = 2
        private const val OVERSHOOT_PX = 48f

        /** Closed uniform Catmull-Rom spline through [n] interleaved points. */
        internal fun Path.catmullRom(p: FloatArray, n: Int) {
            rewind()
            if (n < 3) return
            moveTo(p[0], p[1])
            for (i in 0 until n) {
                val i0 = ((i - 1 + n) % n) * 2
                val i1 = i * 2
                val i2 = ((i + 1) % n) * 2
                val i3 = ((i + 2) % n) * 2
                cubicTo(
                    p[i1] + (p[i2] - p[i0]) / 6f, p[i1 + 1] + (p[i2 + 1] - p[i0 + 1]) / 6f,
                    p[i2] - (p[i3] - p[i1]) / 6f, p[i2 + 1] - (p[i3 + 1] - p[i1 + 1]) / 6f,
                    p[i2], p[i2 + 1],
                )
            }
            close()
        }
    }
}

/** Repeats the already decoded 128 px seamless tile; shader creation is cached by the painter. */
private class TiledTextureBrush(private val bitmap: ImageBitmap) : ShaderBrush() {
    override fun createShader(size: Size) = ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated)
}

private class NoteSurfaceElement(
    val key: String,
    val seed: Long,
    val material: NoteMaterial,
    val horizon: MeadowmarkHorizon?,
) : ModifierNodeElement<NoteSurfaceNode>() {
    override fun create() = NoteSurfaceNode(key, seed, material, horizon)

    override fun update(node: NoteSurfaceNode) {
        val placementContextChanged = node.key != key || node.horizon !== horizon
        node.key = key
        node.seed = seed
        node.material = material
        node.horizon = horizon
        if (placementContextChanged) node.resetPlacementAnchor()
        node.refreshMotionObservation()
        node.invalidateDraw()
    }

    override fun equals(other: Any?): Boolean =
        other is NoteSurfaceElement && other.key == key && other.seed == seed && other.material === material && other.horizon === horizon

    override fun hashCode(): Int = ((key.hashCode() * 31 + seed.hashCode()) * 31 + material.hashCode()) * 31 + (horizon?.hashCode() ?: 0)

    override fun InspectorInfo.inspectableProperties() {
        name = "meadowmarkNoteSurface"
    }
}

/** Test hook: observes every surface draw (seed and the local horizon it used). */
internal fun interface NoteSurfaceDrawSpy {
    fun onDraw(
        seed: Long,
        hzLocal: Float,
        rootY: Float,
        itemOffset: Int?,
        motionEpoch: Int,
        motion: Pair<Int, Int>,
        anchorMotion: Pair<Int, Int>,
    )
}

internal object NoteSurfaceDebug {
    @JvmField
    var spy: NoteSurfaceDrawSpy? = null

    @JvmField
    var observedReadsChanged = 0
}

/*
 * How a surface stays in step with the horizon while its row moves:
 *
 * - Its modifier node explicitly observes the landscape's motion source (the
 *   feed list's scroll snapshot state), so scroll, fling, and programmatic
 *   movement invalidate this drawing node even when a hardware layer replays it.
 * - For list rows, the keyed visible-item offset corrects the node's root
 *   anchor for lazy-list layer translations, which layout coordinates alone
 *   do not reliably include. Coordinates remain the fallback for non-list cards.
 * - Global-position callbacks remain as a backstop for movement the motion
 *   source does not cover (e.g. a surface outside a list).
 */
/** Static cloud/stone contours need redraw only at phase boundaries; morphs are scroll-dependent. */
internal fun shouldInvalidateSurfaceForMotion(previousPhase: Int, nextPhase: Int): Boolean =
    previousPhase < 0 || previousPhase != nextPhase ||
        previousPhase == NoteSurfacePainter.PHASE_MORPH || nextPhase == NoteSurfacePainter.PHASE_MORPH

private class NoteSurfaceNode(
    var key: String,
    var seed: Long,
    var material: NoteMaterial,
    var horizon: MeadowmarkHorizon?,
) : Modifier.Node(), LayoutModifierNode, DrawModifierNode, GlobalPositionAwareModifierNode,
    LayoutAwareModifierNode, ObserverModifierNode {

    private val painter = NoteSurfacePainter()
    private var coordinates: LayoutCoordinates? = null
    private var rootY = Float.NaN
    private var lastItemOffset = Float.NaN
    private var height = 0f
    private var lastMotionIndex = -1
    private var lastMotionScrollOffset = Int.MIN_VALUE
    private var lastPhase = -1
    private var settleStartNanos = 0L

    override fun onAttach() {
        refreshMotionObservation()
    }

    /** A reused note node must not carry an old feed's viewport anchor into a new placement. */
    fun resetPlacementAnchor() {
        rootY = Float.NaN
        lastItemOffset = Float.NaN
        lastMotionIndex = -1
        lastMotionScrollOffset = Int.MIN_VALUE
        lastPhase = -1
        settleStartNanos = 0L
    }

    override fun onObservedReadsChanged() {
        NoteSurfaceDebug.observedReadsChanged++
        // Cloud and stone contours are static while wholly above/below the
        // seam. Re-record only when crossing phases or while morphing; this
        // avoids rebuilding texture paths for every attached note on every
        // scroll pixel.
        val h = horizon
        if (h == null || lastPhase < 0) {
            invalidateDraw()
        } else {
            syncRootPosition(coordinates)
            val hz = h.yInRoot
            val nextPhase = if (hz.isNaN() || rootY.isNaN()) {
                NoteSurfacePainter.PHASE_CLOUD
            } else {
                painter.phase(height, hz - rootY, material.seamHalf)
            }
            if (shouldInvalidateSurfaceForMotion(lastPhase, nextPhase)) invalidateDraw()
        }
        refreshMotionObservation()
    }

    /** Keep scroll-state reads observed even when a hardware layer replays this node. */
    fun refreshMotionObservation() {
        observeReads {
            horizon?.observeMotion()
            horizon?.itemOffsetFor(key)
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        // LazyList may re-place rows without dispatching a global-position
        // callback. Refresh the root position and always record the backing
        // after placement; scroll-state observers can fire just before the
        // parent has applied its new placement offset.
        updatePosition(coordinates)
        invalidateDraw()
    }

    override fun onDetach() {
        coordinates = null
        rootY = Float.NaN
        lastItemOffset = Float.NaN
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        // The content gets its own layer, so re-drawing the surface during a
        // crossing never re-records the note's text and media.
        return layout(placeable.width, placeable.height) { placeable.placeWithLayer(0, 0) }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        updatePosition(coordinates)
    }

    private fun updatePosition(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        val oldY = rootY
        val oldHeight = height
        syncRootPosition(coordinates)
        val hz = horizon?.yInRoot ?: return
        if (hz.isNaN() || rootY.isNaN()) return
        val seam = material.seamHalf
        val before = if (oldY.isNaN()) -1 else painter.phase(oldHeight, hz - oldY, seam)
        val after = painter.phase(height, hz - rootY, seam)
        if (before != after || after == NoteSurfacePainter.PHASE_MORPH) invalidateDraw()
    }

    /** Applies current scroll motion immediately, even before LazyListInfo catches up. */
    private fun syncRootPosition(coordinates: LayoutCoordinates?) {
        val y = coordinates?.takeIf { it.isAttached }?.positionInRoot()?.y ?: rootY
        val motion = horizon?.motionPosition()
        val oldOffset = lastItemOffset
        val scrollDelta = if (
            motion != null && motion.first == lastMotionIndex && lastMotionScrollOffset != Int.MIN_VALUE
        ) {
            motion.second - lastMotionScrollOffset
        } else {
            0
        }

        // Scroll snapshots update before LazyListInfo's item placement is
        // published. Within the same first-visible item, the scroll-offset
        // delta gives the row's exact displacement; move the cached anchor now
        // and ignore the still-old keyed offset for this draw.
        if (scrollDelta != 0 && !rootY.isNaN()) {
            rootY -= scrollDelta
            if (!lastItemOffset.isNaN()) lastItemOffset -= scrollDelta
        }

        val offset = horizon?.itemOffsetFor(key)?.toFloat() ?: Float.NaN
        if (!offset.isNaN()) {
            if (lastItemOffset.isNaN() || rootY.isNaN()) {
                rootY = y
                lastItemOffset = offset
            } else {
                val keyedOffsetIsStale = scrollDelta != 0 && offset == oldOffset
                if (!keyedOffsetIsStale && offset != lastItemOffset) {
                    rootY += offset - lastItemOffset
                    lastItemOffset = offset
                }
            }
        } else {
            rootY = y
            lastItemOffset = Float.NaN
        }
        if (motion != null) {
            lastMotionIndex = motion.first
            lastMotionScrollOffset = motion.second
        }
        if (coordinates != null) height = coordinates.size.height.toFloat()
    }

    override fun ContentDrawScope.draw() {
        val h = horizon
        val hzRoot = h?.yInRoot ?: Float.NaN // draw-phase snapshot read: a horizon move re-draws
        val motionEpoch = h?.motionEpoch ?: 0 // diagnostic/test hook; motion is observed directly above
        val motionAtDraw = h?.motionPosition() ?: (0 to 0)
        val anchorMotionBeforeDraw = lastMotionIndex to lastMotionScrollOffset
        syncRootPosition(coordinates)
        painter.ensure(size.width, size.height, density, seed)
        val local = if (hzRoot.isNaN() || rootY.isNaN()) Float.NaN else hzRoot - rootY
        val phase = painter.phase(size.height, local, material.seamHalf)
        if (phase == NoteSurfacePainter.PHASE_STONE && lastPhase >= 0 && lastPhase != phase) {
            // A very small, critically damped settle is applied to the backing
            // only. Text, media and the measured row remain perfectly still.
            settleStartNanos = System.nanoTime()
        }
        lastPhase = phase
        val start = settleStartNanos
        val elapsed = if (start == 0L) SETTLE_SECONDS else (System.nanoTime() - start) / 1_000_000_000f
        val settleActive = start != 0L && elapsed < SETTLE_SECONDS
        if (settleActive) {
            val t = elapsed.coerceAtLeast(0f)
            val residual = SETTLE_AMPLITUDE * (1f + SETTLE_OMEGA * t) * kotlin.math.exp(-SETTLE_OMEGA * t)
            val scaleY = 1f - residual
            withTransform({
                translate(size.width * 0.5f, size.height)
                scale(1f, scaleY, Offset.Zero)
                translate(-size.width * 0.5f, -size.height)
            }) { with(painter) { drawSurface(material, local) } }
            invalidateDraw()
        } else {
            settleStartNanos = 0L
            with(painter) { drawSurface(material, local) }
        }
        NoteSurfaceDebug.spy?.onDraw(
            seed, local, rootY, h?.itemOffsetFor(key), motionEpoch,
            motionAtDraw, anchorMotionBeforeDraw,
        )
        drawContent()
    }

    private companion object {
        const val SETTLE_SECONDS = 0.18f
        const val SETTLE_AMPLITUDE = 0.004f
        const val SETTLE_OMEGA = 25f
    }
}
