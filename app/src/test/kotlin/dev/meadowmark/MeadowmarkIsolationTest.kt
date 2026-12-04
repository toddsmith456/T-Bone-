package dev.meadowmark

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Meadowmark is a separate theme engine. Nothing under dev/meadowmark may
 * import the app (social.tbone) or another engine (dev.youniversal); only
 * the adapter package social.tbone.ui.meadowmark bridges the two worlds.
 */
class MeadowmarkIsolationTest {

    private val forbidden = listOf("social.tbone", "dev.youniversal")

    private fun engineRoot(): File {
        // Gradle runs unit tests with the module directory as working dir;
        // fall back to the repo root for IDE runs.
        val candidates = listOf(
            File("src/main/kotlin/dev/meadowmark"),
            File("app/src/main/kotlin/dev/meadowmark"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Meadowmark engine sources not found from ${File(".").absolutePath}")
    }

    @Test
    fun engineDoesNotDependOnAppOrOtherEngines() {
        val files = engineRoot().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("expected engine sources", files.isNotEmpty())
        val violations = files.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                val t = line.trim()
                val refersTo = forbidden.firstOrNull { pkg ->
                    (t.startsWith("import ") && t.removePrefix("import ").startsWith(pkg)) ||
                        // fully-qualified references in code, outside comments
                        (!t.startsWith("//") && !t.startsWith("*") && !t.startsWith("/*") && t.contains("$pkg."))
                }
                refersTo?.let { "${file.path}:${i + 1}: $t" }
            }
        }
        if (violations.isNotEmpty()) fail("Meadowmark engine must stay independent:\n" + violations.joinToString("\n"))
    }
}
