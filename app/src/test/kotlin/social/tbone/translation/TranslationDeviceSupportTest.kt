package social.tbone.translation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import social.tbone.nostr.EventKind

class TranslationDeviceSupportTest {
    @Test fun api26And27AreUnsupportedEvenWithArm64() {
        assertFalse(TranslationDeviceSupport.isSupported(26, arrayOf("arm64-v8a"), false))
        assertFalse(TranslationDeviceSupport.isSupported(27, arrayOf("arm64-v8a"), false))
    }

    @Test fun productionRequiresThePackagedArm64Library() {
        assertTrue(TranslationDeviceSupport.isSupported(28, arrayOf("arm64-v8a"), false))
        assertFalse(TranslationDeviceSupport.isSupported(34, arrayOf("armeabi-v7a"), false))
        assertFalse(TranslationDeviceSupport.isSupported(34, arrayOf("x86_64"), false))
    }

    @Test fun debugCanUseItsPackagedX86_64Library() {
        assertTrue(TranslationDeviceSupport.isSupported(34, arrayOf("x86_64"), true))
        assertFalse(TranslationDeviceSupport.isSupported(34, arrayOf("x86"), true))
    }

    @Test fun onlyPublicNoteKindsAreEligible() {
        assertTrue(TranslationDeviceSupport.isPublicNote(EventKind.TEXT_NOTE))
        assertTrue(TranslationDeviceSupport.isPublicNote(EventKind.COMMENT))
        assertTrue(TranslationDeviceSupport.isPublicNote(EventKind.POLL))
        assertFalse(TranslationDeviceSupport.isPublicNote(EventKind.ENCRYPTED_DM))
        assertFalse(TranslationDeviceSupport.isPublicNote(EventKind.PRIVATE_DM))
        assertFalse(TranslationDeviceSupport.isPublicNote(EventKind.SEAL))
        assertFalse(TranslationDeviceSupport.isPublicNote(EventKind.GIFT_WRAP))
        assertFalse(TranslationDeviceSupport.isPublicNote(EventKind.METADATA))
    }
}
