package social.tbone.notifications

import social.tbone.nostr.Event
import social.tbone.settings.ContentFilter
import social.tbone.settings.FilterWord
import social.tbone.settings.NsfwMode

/**
 * Everything that decides whether one notification row is shown.
 *
 * Kept out of the view model so the unread dot — computed in
 * [NotificationsRepository] — applies EXACTLY the same rules as the list.
 * The dot and the list must never disagree: a reply hidden by a muted word
 * must not light the bell, because opening the tab cannot reveal it.
 */
internal data class NotificationVisibilityConfig(
    val notificationMutedAuthors: Set<String> = emptySet(),
    val revision: Int = 0,
    val enabledTypes: Set<NotifFilter>,
    val blockedPubkeys: Set<String>,
    val nsfwMode: NsfwMode,
    val hideWords: Set<FilterWord>,
    val followedPubkeys: Set<String> = emptySet(),
    /** The signed-in user — exempt from the spam signals. */
    val ownPubkey: String? = null,
    /** Opt-in mixed-script lookalike spam check. */
    val lookalikeFilterOn: Boolean = false,
    /** Opt-in multi-account template spam check. */
    val templateFilterOn: Boolean = false,
)

/** Which filter category a row belongs to (quotes fold into reposts). */
internal fun NotifType.toFilter(): NotifFilter? = when (this) {
    NotifType.REPLY -> NotifFilter.REPLIES
    NotifType.REACTION -> NotifFilter.REACTIONS
    NotifType.REPOST -> NotifFilter.REPOSTS
    NotifType.QUOTE -> NotifFilter.REPOSTS
    NotifType.MENTION -> NotifFilter.MENTIONS
    NotifType.VOTE -> NotifFilter.VOTES
    NotifType.ZAP -> NotifFilter.ZAPS
    NotifType.STEAK -> NotifFilter.STEAKS
    NotifType.CALENDAR -> NotifFilter.CALENDAR
}

/**
 * The single visibility rule for a notification row: type filters, blocks,
 * NSFW mode and hidden-word rules — the same gate the list uses.
 *
 * A followed author's notification stays visible even when the note
 * references someone you muted.
 */
internal fun isNotificationVisible(
    item: FlatNotifItem,
    config: NotificationVisibilityConfig,
    referencedEvents: Map<String, Event>,
): Boolean {
    if (item.type.toFilter()?.let { it in config.enabledTypes } != true) return false
    if (item.actorPubkey in config.notificationMutedAuthors) return false
    if (item.actorPubkey in config.blockedPubkeys) return false
    val note = item.note ?: return true
    return !ContentFilter.shouldHide(
        note,
        config.blockedPubkeys,
        config.nsfwMode,
        config.hideWords,
        referencedEvents,
        config.followedPubkeys,
        config.lookalikeFilterOn,
        config.templateFilterOn,
        config.ownPubkey,
    )
}

/**
 * The glyph a reaction row should draw.
 *
 * NIP-25's classic like publishes content `"+"` (and several clients do the
 * same for the plain heart button), while the feed renders that as the heart
 * icon. Printing the raw `"+"` in the notifications list made the plain
 * heart read as a plus; every other emoji is passed through untouched.
 */
internal fun reactionDisplayGlyph(emoji: String?): String = when {
    emoji.isNullOrBlank() || emoji == "+" -> "♥"
    else -> emoji
}
