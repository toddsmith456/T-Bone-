package dev.meadowmark

import dev.meadowmark.icons.JewelGarden
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every Jewel Garden glyph parses and is authored on the 24-unit grid. */
class JewelGardenTest {
    @Test
    fun allIconsBuildOnTheGrid() {
        val all = JewelGarden.all
        assertEquals(17, all.size)
        all.forEach { (name, icon) ->
            assertEquals("$name viewport width", 24f, icon.viewportWidth)
            assertEquals("$name viewport height", 24f, icon.viewportHeight)
            assertTrue("$name has paths", icon.root.size > 0)
        }
    }
}
