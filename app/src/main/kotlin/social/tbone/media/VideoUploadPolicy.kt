package social.tbone.media

/**
 * Upload profile selected in Blossom settings. Heights are display-space limits: portrait clips
 * are measured after their rotation metadata has been applied. Bitrates are requests to Media3;
 * encoders may choose a different rate, so the finished file is always measured.
 */
enum class VideoUploadProfile(
    val prefValue: String,
    val maxDisplayHeight: Int,
    val targetVideoBitrateBps: Int,
    val label: String,
) {
    SMALLEST("smallest", 360, 700_000, "Smallest · 360p"),
    BALANCED("balanced", 480, 1_200_000, "Balanced · 480p"),
    HIGHER_QUALITY("higher_quality", 720, 2_000_000, "Higher quality · 720p");

    companion object {
        fun fromPref(value: String?): VideoUploadProfile =
            entries.firstOrNull { it.prefValue == value } ?: SMALLEST
    }
}

/**
 * Pure size and quality decisions shared by media preparation and unit tests.
 * [MAX_BYTES] is a safety ceiling, not a target or a server-specific size promise.
 */
internal object VideoUploadPolicy {
    /** Safety ceiling for a picked video: 500 MB. */
    const val MAX_BYTES: Long = 500L * 1024L * 1024L

    /** True when downscaling is needed for the selected cap; unknown height is handled separately. */
    fun shouldDownscale(displayHeight: Int, profile: VideoUploadProfile): Boolean =
        displayHeight > profile.maxDisplayHeight

    /** Never upscale; a known source already within the chosen profile needs no resolution change. */
    fun outputHeight(sourceDisplayHeight: Int, profile: VideoUploadProfile): Int =
        if (sourceDisplayHeight > 0) minOf(sourceDisplayHeight, profile.maxDisplayHeight) else profile.maxDisplayHeight

    /** A transcode is suitable only when valid, inside the safety ceiling, and genuinely smaller. */
    fun preferTranscoded(transcodedBytes: Long, originalBytes: Long): Boolean =
        transcodedBytes > 0L && originalBytes > 0L && transcodedBytes < originalBytes && transcodedBytes <= MAX_BYTES

    fun isWithinCeiling(bytes: Long): Boolean = bytes in 1..MAX_BYTES
}
