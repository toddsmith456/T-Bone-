package social.tbone.profile

import social.tbone.media.MimeTypes

/** Choose a safe private-image suffix without trusting a picker-supplied name. */
internal fun localPictureExtension(preparedExtension: String, preparedMime: String): String {
    val allowed = setOf("jpg", "jpeg", "png", "webp", "gif")
    return preparedExtension.lowercase().takeIf { it in allowed }
        ?: MimeTypes.extensionFor(preparedMime).takeIf { it in allowed }
        ?: "jpg"
}
