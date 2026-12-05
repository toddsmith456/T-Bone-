// SPDX-License-Identifier: MIT
package dev.meadowmark.morph

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import dev.meadowmark.scene.SceneRandom

/**
 * Small, deterministic surface marks baked into reusable paths when a note is
 * measured. Nothing is sampled or allocated from the draw loop. The marks stay
 * in the safe border around the content core so type and media remain crisp.
 */
internal class NoteTexture {
    val cloudLight = Path()
    val cloudShade = Path()
    val stoneGrain = Path()
    val stoneLight = Path()
    val moss = Path()
    val lichen = Path()

    fun build(width: Float, height: Float, density: Float, seed: Long) {
        cloudLight.rewind()
        cloudShade.rewind()
        stoneGrain.rewind()
        stoneLight.rewind()
        moss.rewind()
        lichen.rewind()
        if (width <= 0f || height <= 0f || density <= 0f) return

        val rnd = SceneRandom(seed xor TEXTURE_SEED)
        fun positionOnEdge(maxRadius: Float): Pair<Float, Float> {
            // Note content starts 12–14 dp in from each edge. Keep every mark's
            // inside edge outside that quiet core, not just its centre point.
            val edge = (14f * density - maxRadius).coerceAtLeast(1f * density)
            repeat(24) {
                val x = rnd.range(2f * density, width - 2f * density)
                val y = rnd.range(2f * density, height - 2f * density)
                if (x < edge || x > width - edge || y < edge || y > height - edge) return x to y
            }
            return 2f * density to 2f * density
        }
        fun oval(path: Path, cx: Float, cy: Float, rx: Float, ry: Float) {
            val safeRx = rx.coerceAtMost(width * 0.5f)
            val safeRy = ry.coerceAtMost(height * 0.5f)
            val safeX = cx.coerceIn(safeRx, width - safeRx)
            val safeY = cy.coerceIn(safeRy, height - safeRy)
            path.addOval(Rect(safeX - safeRx, safeY - safeRy, safeX + safeRx, safeY + safeRy))
        }

        // Broad, softly shaded cloud volume: quiet radial-looking patches rather
        // than a flat white cutout. Kept sparse so text never picks up noise.
        repeat(CLOUD_MARKS) { i ->
            // Larger, softly elliptical patches read as lobe volume instead of
            // fine mineral grain; the separate stone marks remain much smaller.
            val rx = rnd.range(5.5f, 11.5f) * density
            val ry = rx * rnd.range(0.32f, 0.62f)
            val (x, y) = positionOnEdge(maxOf(rx, ry))
            oval(if (i % 3 == 0) cloudShade else cloudLight, x, y, rx, ry)
        }

        // Stone's fine mineral grain and a handful of soft specular flecks.
        repeat(STONE_GRAIN_MARKS) { i ->
            val r = rnd.range(0.18f, 0.72f) * density
            val ry = r * rnd.range(0.65f, 1.4f)
            val (x, y) = positionOnEdge(maxOf(r, ry))
            oval(if (i % 4 == 0) stoneLight else stoneGrain, x, y, r, ry)
        }

        // Moss and lichen gather at the edge and never cross the inner text core.
        // The clustered ovals read as living material without becoming decoration.
        repeat(MOSS_CLUSTERS) {
            val side = (rnd.nextFloat() * 4f).toInt()
            val inset = rnd.range(2.5f, 4.5f) * density
            val x: Float
            val y: Float
            when (side) {
                0 -> { x = rnd.range(18f * density, width - 18f * density); y = inset }
                1 -> { x = rnd.range(18f * density, width - 18f * density); y = height - inset }
                2 -> { x = inset; y = rnd.range(18f * density, height - 18f * density) }
                else -> { x = width - inset; y = rnd.range(18f * density, height - 18f * density) }
            }
            val radius = rnd.range(2f, 3.8f) * density
            oval(moss, x, y, radius * 1.15f, radius * 0.55f)
            oval(moss, x - radius * 0.55f, y - radius * 0.2f, radius * 0.62f, radius * 0.5f)
            oval(moss, x + radius * 0.62f, y + radius * 0.18f, radius * 0.54f, radius * 0.46f)
        }
        repeat(LICHEN_MARKS) {
            val r = rnd.range(1.1f, 2.3f) * density
            val ry = r * rnd.range(0.6f, 1.15f)
            val (x, y) = positionOnEdge(maxOf(r, ry))
            oval(lichen, x, y, r, ry)
        }
    }

    private companion object {
        const val CLOUD_MARKS = 34
        const val STONE_GRAIN_MARKS = 96
        const val MOSS_CLUSTERS = 8
        const val LICHEN_MARKS = 18
        const val TEXTURE_SEED = -7046029254386353131L
    }
}
