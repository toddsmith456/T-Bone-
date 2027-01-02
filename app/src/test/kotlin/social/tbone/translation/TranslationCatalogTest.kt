package social.tbone.translation

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TranslationCatalogTest {
    @Test fun bundledCatalogContainsOnlyDirectionalEnglishTargetsAndCompletePacks() {
        val raw = File("src/main/assets/translation-models.json").readText()
        val document = Json { ignoreUnknownKeys = true }
            .decodeFromString<TranslationCatalogDocument>(raw)
        assertEquals(1, document.schema)
        assertTrue(document.packs.isNotEmpty())
        val sources = mutableSetOf<String>()
        document.packs.forEach { pack ->
            assertEquals("en", pack.target)
            assertTrue(pack.source != "en")
            assertTrue(sources.add(TranslationModelCatalog.normalizeLanguage(pack.source)))
            assertEquals(1, pack.files.count { it.role == "model" })
            assertEquals(1, pack.files.count { it.role == "shortlist" })
            assertTrue(pack.vocabularyFiles.isNotEmpty())
            pack.files.forEach { file ->
                assertTrue(file.url.startsWith("https://"))
                assertTrue(file.compressedSize > 0)
                assertTrue(file.uncompressedSize > 0)
                assertTrue(file.compressedSha256.matches(Regex("[0-9a-f]{64}")))
                assertTrue(file.uncompressedSha256.matches(Regex("[0-9a-f]{64}")))
            }
        }
    }

    @Test fun languageNormalizationHandlesDetectorAliases() {
        assertEquals("zh_hant", TranslationModelCatalog.normalizeLanguage("zh-Hant"))
        assertEquals("zh_hant", TranslationModelCatalog.normalizeLanguage("zh_TW"))
        assertEquals("nb", TranslationModelCatalog.normalizeLanguage("nob"))
    }

    @Test fun translationKeysUseTheContentHashHelper() {
        val key = TranslationKey.from("event", "hola")
        assertEquals("event", key.eventId)
        assertEquals(sha256Text("hola"), key.contentSha256)
        assertEquals(64, key.contentSha256.length)
    }
}
