package social.tbone.toolbox.feeds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import social.tbone.home.FeedSource
import social.tbone.home.HomeLayout
import social.tbone.home.HomeLayoutRepository
import social.tbone.nostr.Nip19
import javax.inject.Inject

/**
 * Backs the feed viewer launcher: saved named feeds are shared with the home
 * layout repository, and pasted keys are decoded with the common NIP-19 utility.
 */
@HiltViewModel
class FeedViewerLauncherViewModel @Inject constructor(
    private val homeLayouts: HomeLayoutRepository,
) : ViewModel() {

    val customFeeds: StateFlow<List<FeedSource.Custom>> = homeLayouts.customFeeds

    fun saveCustomFeed(feed: FeedSource.Custom, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { homeLayouts.saveCustomFeed(feed) }
                .onSuccess { onSaved() }
        }
    }

    fun removeCustomFeed(feed: FeedSource.Custom) {
        viewModelScope.launch { homeLayouts.removeCustomFeed(feed.name) }
    }

    fun addCustomFeedToHome(feed: FeedSource.Custom, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val layout = homeLayouts.awaitLoaded()
            val namedSlot = layout.slots.firstOrNull {
                val source = it.source as? FeedSource.Custom
                source?.name?.equals(feed.name, ignoreCase = true) == true
            }
            val added = when {
                namedSlot?.source == feed -> true
                namedSlot != null -> {
                    homeLayouts.upsert(namedSlot.copy(source = feed))
                    true
                }
                layout.slots.size >= HomeLayout.MAX_SLOTS -> false
                else -> homeLayouts.add(feed) != null
            }
            onResult(added)
        }
    }

    /**
     * Turns pasted text into public keys.
     *
     * Accepts a newline-, comma- or space-separated blob of npubs or 64-character
     * hex keys, because that is what people actually paste — from a NIP-51 set, a
     * DM, or a text file. Anything unparseable is dropped rather than failing the
     * whole list: one typo in forty keys should not stop the other thirty-nine.
     */
    fun parseKeys(raw: String): List<String> =
        raw.split('\n', ',', ' ', '\t', ';', '"', '\'')
            .mapNotNull { chunk ->
                val trimmed = chunk.trim().removePrefix("nostr:")
                when {
                    trimmed.length == 64 && trimmed.all { it in HEX } -> trimmed.lowercase()
                    trimmed.startsWith("npub1") -> Nip19.npubToHex(trimmed)?.lowercase()
                    else -> null
                }
            }
            .distinct()

    private companion object {
        const val HEX = "0123456789abcdefABCDEF"
    }
}
