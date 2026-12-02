package social.tbone.ui.feed

/** First valid shape wins. Decoder rounding, quality and track switches cannot oscillate row height. */
internal fun settleMediaAspectRatio(current: Float?, candidate: Float?): Float? =
    current?.takeIf { it.isFinite() && it > 0f }
        ?: candidate?.takeIf { it.isFinite() && it > 0f }
