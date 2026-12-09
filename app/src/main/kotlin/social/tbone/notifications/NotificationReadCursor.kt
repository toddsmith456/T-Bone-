package social.tbone.notifications

/**
 * Nostr event clocks can be ahead of the device clock. A read cursor must cover
 * all rows already on screen when the user opens notifications or they leave a
 * persistent unread dot despite having just visited the tab.
 */
internal fun notificationReadThroughTimestamp(nowEpochSeconds: Long, loadedItems: List<FlatNotifItem>): Long =
    maxOf(nowEpochSeconds, loadedItems.maxOfOrNull { it.timestamp } ?: 0L)
