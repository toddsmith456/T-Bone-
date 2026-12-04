// SPDX-License-Identifier: MIT
package dev.meadowmark

import dev.meadowmark.morph.NoteTexture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Deterministic, bounded texture bake checks for the Phase 3 note materials. */
class NoteTextureTest {
    @Test fun texturePathsAreDeterministicForEventIdentity() {
        val a = NoteTexture().apply { build(990f, 420f, 2.75f, 0x1234L) }
        val b = NoteTexture().apply { build(990f, 420f, 2.75f, 0x1234L) }
        val pathsA = listOf(a.cloudLight, a.cloudShade, a.stoneGrain, a.stoneLight, a.moss, a.lichen)
        val pathsB = listOf(b.cloudLight, b.cloudShade, b.stoneGrain, b.stoneLight, b.moss, b.lichen)
        for (i in pathsA.indices) {
            assertFalse("texture layer $i must contain baked marks", pathsA[i].isEmpty)
            assertEquals("texture layer $i should be stable", pathsA[i].getBounds(), pathsB[i].getBounds())
        }
    }

    @Test fun texturePathsFitTheMeasuredCard() {
        val width = 1080f
        val height = 560f
        val texture = NoteTexture().apply { build(width, height, 3f, 99L) }
        for (path in listOf(texture.cloudLight, texture.cloudShade, texture.stoneGrain,
            texture.stoneLight, texture.moss, texture.lichen)) {
            val bounds = path.getBounds()
            assertTrue("left edge ${bounds.left}", bounds.left >= 0f)
            assertTrue("top edge ${bounds.top}", bounds.top >= 0f)
            assertTrue("right edge ${bounds.right}", bounds.right <= width)
            assertTrue("bottom edge ${bounds.bottom}", bounds.bottom <= height)
        }
    }

    @Test fun zeroSizedCardsHaveNoTextureMarks() {
        val texture = NoteTexture().apply { build(0f, 0f, 3f, 99L) }
        assertTrue(texture.moss.isEmpty)
        assertTrue(texture.stoneGrain.isEmpty)
    }
}
