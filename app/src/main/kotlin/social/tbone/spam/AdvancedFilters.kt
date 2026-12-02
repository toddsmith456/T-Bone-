package social.tbone.spam

import kotlinx.serialization.Serializable
import social.tbone.nostr.Event
import social.tbone.nostr.ProfileContent
import social.tbone.nostr.replyEventId
import social.tbone.settings.ContentFilter
import social.tbone.settings.FilterWord
import social.tbone.settings.HideReason

@Serializable
data class AdvancedFilterConfig(
    val notificationMutedAuthors: Set<String> = emptySet(),
    val linkAuthors: Set<String> = emptySet(),
    val displayWords: Set<FilterWord> = emptySet(),
    val usernameWords: Set<FilterWord> = emptySet(),
    val bioWords: Set<FilterWord> = emptySet(),
    val disguisedLinks: Boolean = false,
    val invisibleCharacters: Boolean = false,
    val repeatedAuthor: Boolean = false,
    val instantReplies: Boolean = false,
    val instantSeconds: Int = 2,
) {
    val active: Boolean get() = linkAuthors.isNotEmpty() || displayWords.isNotEmpty() ||
        usernameWords.isNotEmpty() || bioWords.isNotEmpty() || instantReplies || disguisedLinks || invisibleCharacters || repeatedAuthor
    val usesProfiles: Boolean get() = displayWords.isNotEmpty() || usernameWords.isNotEmpty() || bioWords.isNotEmpty()
}

/** Pure rules. Missing metadata/parents are never evidence of spam. No trust graph. */
object AdvancedFilters {
    private val link = Regex("(?i)(?:https?://|www\\.)[^\\s<>]+")
    fun reason(event: Event, config: AdvancedFilterConfig, profile: ProfileContent?, parent: Event?, ownPubkey: String?): HideReason? {
        if (!config.active || event.pubkey == ownPubkey) return null
        if (event.pubkey in config.linkAuthors && link.containsMatchIn(event.content)) {
            return HideReason.Advanced("link from a filtered author")
        }
        if (profile != null) {
            val fields = listOf(
                Triple("display name", profile.displayName.orEmpty(), config.displayWords),
                Triple("username", profile.name.orEmpty(), config.usernameWords),
                Triple("bio", profile.about.orEmpty(), config.bioWords),
            )
            for ((label, text, words) in fields) {
                ContentFilter.matchedHideWord(text, words)?.let {
                    return HideReason.Advanced("$label contains '$it'")
                }
            }
        }
        if (config.disguisedLinks && DeceptiveLinks.matches(event.content)) return HideReason.Advanced("disguised link destination", true)
        if (config.invisibleCharacters && InvisibleText.matches(event.content)) return HideReason.Advanced("invisible-character obfuscation", true)
        if (config.repeatedAuthor && RepeatedAuthorLedger.isFlagged(event)) return HideReason.Advanced("repeated message from this author", true)
        // Signed timestamps are coarse, author-controlled seconds, not proof of automation.
        // Judge the immediate parent only; negative skew / own-author replies are not spam.
        if (config.instantReplies && parent != null && event.parsedTags.replyEventId == parent.id && event.pubkey != parent.pubkey) {
            val delta = event.createdAt - parent.createdAt
            if (delta in 0L..config.instantSeconds.coerceIn(1, 30).toLong()) {
                return HideReason.Advanced("reply within ${config.instantSeconds.coerceIn(1, 30)} seconds", likelySpam = true)
            }
        }
        return null
    }
}

/** Shared snapshots; expensive matching is NEVER performed under the parent-cache lock. */
object AdvancedFilterRuntime {
    @Volatile private var config = AdvancedFilterConfig()
    @Volatile private var profiles: Map<String, ProfileContent> = emptyMap()
    private val parents = java.util.concurrent.ConcurrentHashMap<String, Event>()
    private val parentOrder = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val missingParents = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val generation = java.util.concurrent.atomic.AtomicInteger()
    private data class Key(val id: String, val epoch: Int, val profile: ProfileContent?, val parentTime: Long?)
    private data class Decision(val reason: HideReason?)
    private val decisions = java.util.concurrent.ConcurrentHashMap<Key, Decision>()
    val active: Boolean get() = config.active

    fun invalidate() {
        generation.incrementAndGet()
        decisions.clear()
        TemplateLedger.invalidateFilters()
    }
    fun configure(next: AdvancedFilterConfig) {
        if (config == next) return
        config = next
        missingParents.clear()
        invalidate()
    }
    fun updateProfiles(next: Map<String, ProfileContent>) {
        val previous = profiles
        profiles = next
        if (config.usesProfiles && previous != next) invalidate()
    }
    fun observe(event: Event) {
        if (parents.putIfAbsent(event.id, event) == null) parentOrder.add(event.id)
        while (parents.size > 4000) parentOrder.poll()?.let { parents.remove(it) }
        val repeatChanged = RepeatedAuthorLedger.observe(event)
        if (config.repeatedAuthor && repeatChanged) invalidate()
        if (config.instantReplies && missingParents.remove(event.id)) invalidate()
    }
    fun reason(event: Event, context: Map<String, Event>, ownPubkey: String?): HideReason? {
        val rules = config
        if (!rules.active || event.pubkey == ownPubkey) return null
        val id = if (rules.instantReplies) event.parsedTags.replyEventId else null
        val parent = id?.let { context[it] ?: parents[it] }
        if (id != null && parent == null) {
            if (missingParents.size > 4000) missingParents.clear()
            missingParents.add(id)
        }
        val profile = if (rules.usesProfiles) profiles[event.pubkey] else null
        val epoch = generation.get()
        val key = Key(event.id, epoch, profile, parent?.createdAt)
        decisions[key]?.let { return it.reason }
        val reason = AdvancedFilters.reason(event, rules, profile, parent, ownPubkey)
        if (generation.get() == epoch) {
            if (decisions.size > 4000) decisions.clear()
            decisions[key] = Decision(reason)
        }
        return reason
    }
}
