package social.tbone.spam

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import social.tbone.nostr.Event
import social.tbone.nostr.EventKind
import social.tbone.settings.ContentFilter
import social.tbone.settings.FilterWord
import social.tbone.settings.HideReason
import social.tbone.settings.NsfwMode

class SpamFiltersTest {

    /** The Nov 27 2026 bot, verbatim (Greek/Cyrillic/Cherokee lookalikes). */
    private val botSpam =
        "⚡️ ReΑl-time Solana Airdrop: CheСk Υour wallet! " +
            "https://ai.solhub.cc/?ref=9m8y19 \n🔗 Verify Ꭹour wallet & get Free ᏚOL now!"

    @Before
    fun setUp() = TemplateLedger.clear()

    @After
    fun tearDown() = TemplateLedger.clear()

    // ── Lookalike detector ───────────────────────────────────────────────────

    @Test
    fun `lookalike flags the real-world bot`() {
        assertTrue(LookalikeFilter.mixedScriptWords(botSpam) >= 2)
        assertTrue(LookalikeFilter.isLookalike(botSpam))
    }

    @Test
    fun `lookalike spares real multilingual text`() {
        for (ok in listOf(
            "Plain English with a café and naïve résumé, nothing odd here.",
            "Nostrクライアントを作りました。 Satori is great",
            "Привет мир, hello world, это нормально",
            "Γειά σου κόσμε and hello again",
            "Math: α + β = γ, and the µs timing looks fine",
        )) {
            assertFalse("should spare: $ok", LookalikeFilter.isLookalike(ok))
        }
    }

    @Test
    fun `a single mixed word is not enough to flag`() {
        // One odd word can be a typo or a brand; the signal needs two.
        assertFalse(LookalikeFilter.isLookalike("win a Рrize today"))
        assertTrue(LookalikeFilter.isLookalike("win a Рrize, ClaiᎷ yՕur frЕe"))
    }

    @Test
    fun `fold maps lookalike letters to latin`() {
        assertEquals('A', LookalikeFilter.foldChar('А')) // Cyrillic A
        assertEquals('o', LookalikeFilter.foldChar('о')) // Cyrillic o
        assertEquals('O', LookalikeFilter.foldChar('Ο')) // Greek Omicron
        assertEquals('A', LookalikeFilter.foldChar('Ａ')) // fullwidth A
        assertEquals("real-time", LookalikeFilter.fold("ReΑl-time"))
    }

    // ── Template ledger ──────────────────────────────────────────────────────

    @Test
    fun `urls collapse to their host so ref codes cannot dodge the key`() {
        val a = TemplateLedger.templateKey(
            "Free airdrop claim your reward now at https://ai.solhub.cc/?ref=9m8y19 before it closes",
        )
        val b = TemplateLedger.templateKey(
            "Free airdrop claim your reward now at https://ai.solhub.cc/?ref=zz42qq before it closes",
        )
        assertEquals(a, b)
    }

    @Test
    fun `short messages are never templates`() {
        assertNull(TemplateLedger.templateKey("gm everybody"))
        assertNull(TemplateLedger.templateKey("https://example.com hello there friend"))
        // 39 letters is under the floor; exactly 40 is allowed through.
        assertNull(TemplateLedger.templateKey("x".repeat(39)))
        val floorKey = TemplateLedger.templateKey("x".repeat(40))
        assertEquals(40, floorKey?.count { it in 'a'..'z' })
    }

    @Test
    fun `template flags only after three distinct authors`() {
        val key = TemplateLedger.templateKey(
            "Claim your free tokens now visit https://airdrop.example and connect wallet today",
        )!!
        TemplateLedger.observe(key, "a".repeat(64))
        assertFalse(TemplateLedger.isFlagged(key))
        TemplateLedger.observe(key, "b".repeat(64))
        assertFalse(TemplateLedger.isFlagged(key))
        // The same author shouting again never counts.
        TemplateLedger.observe(key, "a".repeat(64))
        assertFalse(TemplateLedger.isFlagged(key))
        TemplateLedger.observe(key, "c".repeat(64))
        assertTrue(TemplateLedger.isFlagged(key))
    }

    @Test
    fun `ledger version bumps when a template becomes flagged`() {
        val key = TemplateLedger.templateKey(
            "Claim your free tokens now visit https://airdrop.example and connect wallet today",
        )!!
        val before = TemplateLedger.version.value
        TemplateLedger.observe(key, "a".repeat(64))
        TemplateLedger.observe(key, "b".repeat(64))
        assertEquals(before, TemplateLedger.version.value)
        TemplateLedger.observe(key, "c".repeat(64))
        assertNotEquals(before, TemplateLedger.version.value)
    }

    @Test
    fun `template key folds lookalike letters`() {
        val plain = TemplateLedger.templateKey(
            "Verify your wallet and claim free tokens from the airdrop page today friend",
        )
        val disguised = TemplateLedger.templateKey(
            "VerifΥ уour wallet and claim free tokens from the airdrop page today friend",
        )
        assertEquals(plain, disguised)
    }

    // ── ContentFilter integration (both toggles default OFF) ────────────────

    private fun tag(vararg values: String) = JsonArray(values.map { JsonPrimitive(it) })

    private fun event(
        id: String,
        pubkey: String,
        tags: List<JsonArray> = emptyList(),
        content: String = "",
        kind: Int = EventKind.TEXT_NOTE,
    ) = Event(
        id = id,
        pubkey = pubkey,
        createdAt = 1_800_000_000L,
        kind = kind,
        tags = tags,
        content = content,
        sig = "0".repeat(128),
    )

    @Test
    fun `spam signals are off by default and never hide anything`() {
        val note = event(id = "n1", pubkey = "x".repeat(64), content = botSpam)
        // Defaults: toggles off, empty ledger — the bot stays visible.
        assertNull(ContentFilter.hideReason(note, emptySet(), NsfwMode.OFF, emptySet()))
        assertTrue(
            !ContentFilter.hideReason(note, emptySet(), NsfwMode.OFF, emptySet())
                .let { it is HideReason.Lookalike || it is HideReason.Template },
        )
    }

    @Test
    fun `lookalike toggle hides a non-follow's mixed-script note`() {
        val note = event(id = "n2", pubkey = "x".repeat(64), content = botSpam)
        val reason = ContentFilter.hideReason(
            note,
            blockedPubkeys = emptySet(),
            nsfwMode = NsfwMode.OFF,
            hideWords = emptySet(),
            lookalikeFilterOn = true,
        )
        assertEquals(HideReason.Lookalike, reason)
    }

    @Test
    fun `spam signals exempt follows and self`() {
        val author = "x".repeat(64)
        val me = "m".repeat(64)
        val note = event(id = "n3", pubkey = author, content = botSpam)
        assertEquals(
            null,
            ContentFilter.hideReason(
                note, emptySet(), NsfwMode.OFF, emptySet(),
                lookalikeFilterOn = true, templateFilterOn = true,
                followedPubkeys = setOf(author),
            ),
        )
        val own = event(id = "n4", pubkey = me, content = botSpam)
        assertNull(
            ContentFilter.hideReason(
                own, emptySet(), NsfwMode.OFF, emptySet(),
                lookalikeFilterOn = true, templateFilterOn = true,
                ownPubkey = me,
            ),
        )
    }

    @Test
    fun `template toggle hides once the ledger flags the message`() {
        val message =
            "Claim your free tokens now visit https://airdrop.example and connect wallet today"
        val key = TemplateLedger.templateKey(message)!!
        TemplateLedger.observe(key, "a".repeat(64))
        TemplateLedger.observe(key, "b".repeat(64))
        TemplateLedger.observe(key, "c".repeat(64))

        val note = event(id = "n5", pubkey = "z".repeat(64), content = message)
        assertNull(
            ContentFilter.hideReason(
                note, emptySet(), NsfwMode.OFF, emptySet(),
                templateFilterOn = false,
            ),
        )
        assertEquals(
            HideReason.Template,
            ContentFilter.hideReason(
                note, emptySet(), NsfwMode.OFF, emptySet(),
                templateFilterOn = true,
            ),
        )
    }

    @Test
    fun `hide words match lookalike spellings through folding`() {
        // "cash" written with Cyrillic с and а must still hit the hidden word.
        val sneaky = event(
            id = "n6",
            pubkey = "x".repeat(64),
            content = "send \u0441\u0430sh to this address right now",
        )
        assertTrue(
            ContentFilter.shouldHide(
                sneaky, emptySet(), NsfwMode.OFF,
                setOf(FilterWord("cash")),
            ),
        )
        // Unrelated words still pass.
        val innocent = event(id = "n7", pubkey = "x".repeat(64), content = "gm friends")
        assertFalse(
            ContentFilter.shouldHide(
                innocent, emptySet(), NsfwMode.OFF,
                setOf(FilterWord("cash")),
            ),
        )
    }
}
