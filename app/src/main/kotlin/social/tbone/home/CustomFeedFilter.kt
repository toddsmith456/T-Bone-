package social.tbone.home

import social.tbone.nostr.Filter

/** Builds one Nostr filter so criterion groups are ANDed, with OR inside each group. */
internal fun customFeedFilter(source: FeedSource.Custom, limit: Int = FeedPlanner.FEED_PAGE_SIZE): Filter? {
    val kinds = source.kinds.filter { it >= 0 }.distinct().take(100).takeIf { it.isNotEmpty() }
    val tags = source.tags.map { it.trim().removePrefix("#").lowercase() }
        .filter { it.isNotBlank() }.distinct().take(100).takeIf { it.isNotEmpty() }
    val authors = source.authors.mapNotNull { value ->
        value.trim().lowercase().takeIf { it.length == 64 && it.all { c -> c in "0123456789abcdef" } }
    }.distinct().take(FeedPlanner.MAX_AUTHORS_PER_FILTER).takeIf { it.isNotEmpty() }
    if (kinds == null && tags == null && authors == null) return null
    return Filter(
        authors = authors,
        kinds = kinds,
        tTags = tags,
        limit = limit,
    )
}
