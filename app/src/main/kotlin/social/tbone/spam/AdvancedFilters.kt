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
    val linkAuthors: Set<String> = emptySet(),
    val displayWords: Set<FilterWord> = emptySet(),
    val usernameWords: Set<FilterWord> = emptySet(),
    val bioWords: Set<FilterWord> = emptySet(),
    val instantReplies: Boolean = false,
    val instantSeconds: Int = 2,
) {
    val active: Boolean get() = linkAuthors.isNotEmpty() || displayWords.isNotEmpty() ||
        usernameWords.isNotEmpty() || bioWords.isNotEmpty() || instantReplies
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

/** Bounded, shared snapshot for all content-filter entry points, like TemplateLedger. */
object AdvancedFilterRuntime {
    @Volatile private var config = AdvancedFilterConfig()
    @Volatile private var profiles: Map<String, ProfileContent> = emptyMap()
    private val parents = LinkedHashMap<String, Event>()
    private val missingParents = LinkedHashSet<String>()
    val active: Boolean get() = config.active

    @Synchronized fun configure(next: AdvancedFilterConfig) {
        if (config == next) return
        config = next
        missingParents.clear()
        TemplateLedger.invalidateFilters()
    }

    fun updateProfiles(next: Map<String, ProfileContent>) {
        val changed = profiles != next
        profiles = next
        if (changed && config.usesProfiles) TemplateLedger.invalidateFilters()
    }

    @Synchronized fun observe(event: Event) {
        parents[event.id] = event
        while (parents.size > 4000) parents.remove(parents.keys.first())
        if (config.instantReplies && missingParents.remove(event.id)) TemplateLedger.invalidateFilters()
    }

    @Synchronized fun reason(event: Event, context: Map<String, Event>, ownPubkey: String?): HideReason? {
        val rules = config
        if (!rules.active) return null
        val id = event.parsedTags.replyEventId
        val parent = id?.let { context[it] ?: parents[it] }
        if (rules.instantReplies && id != null && parent == null) {
            missingParents.add(id)
            while (missingParents.size > 4000) missingParents.remove(missingParents.first())
        }
        return AdvancedFilters.reason(event, rules, profiles[event.pubkey], parent, ownPubkey)
    }
}
