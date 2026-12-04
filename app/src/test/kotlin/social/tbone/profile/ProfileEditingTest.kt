package social.tbone.profile

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import social.tbone.nostr.NostrJson
import social.tbone.nostr.ProfileContent

class ProfileEditingTest {
    private fun json(value: String) = NostrJson.parseToJsonElement(value).jsonObject
    @Test fun changedFieldsOnlyPreserveUnknownAndConcurrentMetadata() {
        val original = ProfileDraft(name = "alice", about = "old", picture = "https://old.test/a.png")
        val latest = json("""{"name":"renamed elsewhere","about":"remote bio","picture":"https://new.test/a.png","bot":true,"custom":{"keep":42},"lud16":"alice@pay.test"}""")
        val merged = mergeProfileMetadata(latest, original, original.copy(about = "my new bio"))
        assertEquals("my new bio", merged["about"]!!.jsonPrimitive.content)
        assertEquals(latest["name"], merged["name"])
        assertEquals(latest["picture"], merged["picture"])
        assertEquals(latest["custom"], merged["custom"])
        assertEquals(latest["lud16"], merged["lud16"])
        assertEquals(JsonPrimitive(true), merged["bot"])
    }
    @Test fun clearingOneFieldDoesNotEraseTheOthers() {
        val original = ProfileDraft(about = "remove me", lud16 = "alice@pay.test")
        val latest = json("""{"about":"remove me","name":"alice","lud16":"alice@pay.test"}""")
        val merged = mergeProfileMetadata(latest, original, original.copy(about = ""))
        assertFalse(merged.containsKey("about"))
        assertEquals(latest["lud16"], merged["lud16"])
        assertEquals(latest["name"], merged["name"])
    }
    @Test fun secondaryDoesNotReplaceStandardPrimary() {
        val original = ProfileDraft(nip05 = "alice@one.test")
        val result = mergeProfileMetadata(json("""{"nip05":"alice@one.test","unknown":123}"""), original, original.copy(secondNip05 = "alice@two.test"))
        assertEquals("alice@one.test", result["nip05"]!!.jsonPrimitive.content)
        assertEquals(listOf(JsonPrimitive("alice@two.test")), result["nip05s"]!!.jsonArray)
        assertEquals(listOf("alice@one.test", "alice@two.test"), ProfileContent.parse(result.toString())!!.nip05Addresses)
    }
    @Test fun removingSecondaryAndPreservingOtherExtensions() {
        val original = ProfileDraft(nip05 = "a@one.test", secondNip05 = "b@two.test")
        val result = mergeProfileMetadata(json("""{"nip05":"a@one.test","nip05s":["b@two.test","c@three.test"]}"""), original, original.copy(secondNip05 = ""))
        assertEquals(listOf(JsonPrimitive("c@three.test")), result["nip05s"]!!.jsonArray)
    }
    @Test fun readsLegacyArrayWithoutMakingProfileDisappear() {
        val profile = ProfileContent.parse("""{"name":"alice","nip05":["a@one.test","b@two.test"]}""")!!
        assertEquals("alice", profile.name)
        assertEquals(listOf("a@one.test", "b@two.test"), profile.nip05Addresses)
    }
    @Test fun validateBeforeSigning() {
        assertNull(ProfileDraft(nip05 = "alice@example.test", picture = "https://example.test/a.png").validationError())
        assertNotNull(ProfileDraft(picture = "file:///private/key").validationError())
        assertNotNull(ProfileDraft(banner = "javascript:alert(1)").validationError())
        assertNotNull(ProfileDraft(nip05 = "bad address").validationError())
        assertNotNull(ProfileDraft(nip05 = "a@one.test", secondNip05 = "A@ONE.TEST").validationError())
        assertNotNull(ProfileDraft(lud16 = "not an address").validationError())
        assertNotNull(ProfileDraft(lud06 = "not an lnurl").validationError())
    }
    @Test fun registryAliasesMustPointToTheViewedPubkey() {
        val response = json("""{"names":{"alice":"aaaa","ally":"AAAA","mallory":"bbbb"}}""")
        assertEquals(listOf("alice@example.test", "ally@example.test"), Nip05Identities.aliasesFor("aaaa", "example.test", response))
        assertTrue(Nip05Identities.aliasesFor("cccc", "example.test", response).isEmpty())
    }
    @Test fun unverifiedAddressesDoNotGetVerificationBadge() {
        val profile = ProfileContent(nip05 = "a@one.test", nip05s = listOf("b@two.test"))
        val display = Nip05Identities.display(profile, listOf("b@two.test"))
        assertEquals(2, display.size)
        assertFalse(display[0].verified)
        assertTrue(display[1].verified)
    }
    @Test fun parsesDomainNamesButNotURLsAsIdentities() {
        assertEquals(Nip05Address("_", "example.test"), Nip05Address.parse("example.test"))
        assertEquals(Nip05Address("alice", "example.test"), Nip05Address.parse("ALICE@EXAMPLE.TEST"))
        assertNull(Nip05Address.parse("https://example.test"))
        assertNull(Nip05Address.parse("alice@example.test/steal"))
    }
    @Test fun websiteAcceptsBareDomainAndClearDoesNotKeepError() {
        assertEquals("https://example.com/path", normalizeProfileWebsite("example.com/path"))
        assertNull(ProfileDraft(website = "example.com").validationError())
        assertNotNull(ProfileDraft(website = "not a website").validationError())
        assertNull(ProfileDraft(website = "").validationError())
        assertNull(ProfileDraft(lud16 = "satoshi@stacker.news").validationError())
        val original = ProfileDraft(picture = "legacy non-http image", website = "")
        assertNull(original.copy(website = "example.com").validationError(original))
    }
    @Test fun untouchedLegacyWebsiteIsNeverRewritten() {
        val original = ProfileDraft(website = "legacy.test")
        val latest = json("""{"website":"new-on-other-device.test"}""")
        assertEquals(latest["website"], mergeProfileMetadata(latest, original, original.copy(about = "new bio"))["website"])
    }
}
