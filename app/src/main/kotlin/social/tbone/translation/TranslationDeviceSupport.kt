package social.tbone.translation

import android.os.Build
import social.tbone.BuildConfig
import social.tbone.nostr.EventKind

/** Device and event-type gates kept separate from native code for API-26 safety. */
object TranslationDeviceSupport {
    /** Release/beta ABI filters package arm64 only; debug also includes x86_64. */
    private val PRODUCTION_NATIVE_ABIS = setOf("arm64-v8a")
    private val DEBUG_NATIVE_ABIS = setOf("arm64-v8a", "x86_64")

    /**
     * translate-kit 0.5.1 requires Android 9 (API 28) and ships only arm64 and
     * x86_64 native libraries. Production APKs retain their ARM-only ABI
     * filters, so x86_64 is enabled only in debug builds where it is packaged.
     * Unsupported devices simply do not get the translation controls.
     */
    fun isSupported(
        sdkInt: Int = Build.VERSION.SDK_INT,
        supportedAbis: Array<String> = Build.SUPPORTED_ABIS,
        debugBuild: Boolean = BuildConfig.DEBUG,
    ): Boolean {
        val nativeAbis = if (debugBuild) DEBUG_NATIVE_ABIS else PRODUCTION_NATIVE_ABIS
        return sdkInt >= 28 && supportedAbis.any { it in nativeAbis }
    }

    /** DMs, sealed events, and gift-wrapped private messages are never inputs. */
    fun isPublicNote(eventKind: Int): Boolean {
        if (EventKind.isPrivateMessaging(eventKind)) return false
        return eventKind == EventKind.TEXT_NOTE ||
            eventKind == EventKind.COMMENT ||
            eventKind == EventKind.POLL
    }
}
