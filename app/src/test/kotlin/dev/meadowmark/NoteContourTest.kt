package dev.meadowmark

import dev.meadowmark.morph.NoteContour
import dev.meadowmark.scene.SceneRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Geometry contracts for the cloud and stone outlines. */
class NoteContourTest {

    private val density = 2.75f

    private fun contour(wDp: Float, hDp: Float, key: String) =
        NoteContour().apply { build(wDp * density, hDp * density, density, SceneRandom.seedOf(key)) }

    @Test fun sameNoteSameShape() {
        val a = contour(360f, 180f, "abc")
        val b = contour(360f, 180f, "abc")
        assertEquals(NoteContour.MAX_POINTS, a.count)
        assertEquals(NoteContour.MAX_POINTS, b.count)
        assertEquals(a.count, b.count)
        for (i in 0 until a.count * 2) {
            assertEquals(a.cloud[i], b.cloud[i], 0f)
            assertEquals(a.stone[i], b.stone[i], 0f)
        }
    }

    @Test fun differentNotesDiffer() {
        val a = contour(360f, 180f, "note-a")
        val b = contour(360f, 180f, "note-b")
        var diff = 0f
        for (i in 0 until minOf(a.count, b.count) * 2) diff += kotlin.math.abs(a.cloud[i] - b.cloud[i])
        assertTrue("lobe patterns should vary per note", diff > 100f)
    }

    @Test fun outlinesNeverCutIntoTheText() {
        // Card content is padded 14 dp at the sides and ≥ 12 dp top and bottom.
        for (key in listOf("a", "b", "c", "d", "e", "f", "g", "h")) {
            for ((w, h) in listOf(320f to 80f, 360f to 140f, 393f to 420f, 411f to 900f)) {
                val c = contour(w, h, key)
                assertTrue(c.count % NoteContour.POINTS_PER_LOBE == 0)
                assertTrue(c.count <= NoteContour.MAX_POINTS)
                val l = 14f * density
                val r = (w - 14f) * density
                val t = 12f * density
                val b = (h - 12f) * density
                for (ring in listOf(c.cloud, c.stone)) {
                    for (i in 0 until c.count) {
                        val x = ring[i * 2]
                        val y = ring[i * 2 + 1]
                        assertTrue("point inside text area ($x,$y) for $key ${w}x$h", x < l || x > r || y < t || y > b)
                    }
                }
            }
        }
    }

    @Test fun outlinesStayNearTheCard() {
        // Lobes may reach into the gutters and gaps, but never into a neighbour.
        val c = contour(360f, 200f, "bounds")
        for (i in 0 until c.count) {
            val x = c.cloud[i * 2] / density
            val y = c.cloud[i * 2 + 1] / density
            assertTrue("x=$x", x > -6f && x < 366f)
            assertTrue("y=$y", y > -7f && y < 204f)
            val sx = c.stone[i * 2] / density
            val sy = c.stone[i * 2 + 1] / density
            assertTrue("stone x=$sx", sx > -4f && sx < 364f)
            assertTrue("stone y=$sy", sy > -4f && sy < 204f)
        }
        assertTrue(c.overshootTop / density < 7f)
    }

    @Test fun smoothstepEndpoints() {
        assertEquals(0f, NoteContour.smoothstep(0f, 1f, -1f), 0f)
        assertEquals(1f, NoteContour.smoothstep(0f, 1f, 2f), 0f)
        assertEquals(0.5f, NoteContour.smoothstep(0f, 1f, 0.5f), 1e-6f)
    }
}
