package social.tbone.ui.compose

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class AsciiArtItem(
    val id: String,
    val title: String,
    val category: String,
    val art: String,
    val tags: List<String> = emptyList(),
    val custom: Boolean = false,
)

/** A small, original, offline-first pack. All works here are authored for T-Bone. */
internal object AsciiArtLibrary {
    const val FEATURED = "Featured"
    const val FACES = "Faces"
    const val ANIMALS = "Animals"
    const val NATURE = "Nature"
    const val CELEBRATIONS = "Celebrations"
    const val NOSTR = "Nostr & Lightning"
    const val BANNERS = "Banners"
    const val UNICODE = "Unicode & Kaomoji"
    const val MY_ART = "My Art"
    const val FAVORITES = "Favorites"
    const val RECENT = "Recent"

    val categories = listOf(FEATURED, FACES, ANIMALS, NATURE, CELEBRATIONS, NOSTR, BANNERS, UNICODE, MY_ART, FAVORITES, RECENT)

    val builtIns: List<AsciiArtItem> = listOf(
        item("face-wink", "Little wink", FACES, ";-)", "wink", "classic"),
        item("ascii-smile", "Easy smile", FACES, ":-)", "smile", "happy"),
        item("ascii-grin", "Big grin", FACES, ":D", "grin", "happy"),
        item("ascii-sad", "A little sad", FACES, ":-(", "sad", "mood"),
        item("ascii-surprise", "Surprised", FACES, ":-O", "surprise", "wow"),
        item("ascii-tongue", "Silly face", FACES, ":-P", "silly", "playful"),
        item("ascii-cool", "Cool", FACES, "8-)", "cool", "shades"),
        item("ascii-cry", "Tears", FACES, ":'-(", "cry", "sad"),
        item("ascii-confused", "Unsure", FACES, ":-\\", "confused", "question"),
        item("ascii-neutral", "Neutral", FACES, ":-|", "neutral", "mood"),
        item("face-grin", "Bright grin", UNICODE, "(•‿•)", "smile", "happy"),
        item("face-shrug", "Shrug", UNICODE, "¯\\_(ツ)_/¯", "shrug", "mood"),
        item("face-tableflip", "Table flip", UNICODE, "(╯°□°)╯︵ ┻━┻", "table", "dramatic"),
        item("face-unflip", "Table restore", UNICODE, "┬─┬ ノ( ゜-゜ノ)", "table", "calm"),
        item("face-hug", "A little hug", UNICODE, "(づ｡◕‿‿◕｡)づ", "hug", "care"),
        item("face-sparkle", "Sparkle eyes", UNICODE, "(☆▽☆)", "excited", "stars"),
        item("face-coffee", "Need coffee", UNICODE, "( -_-)旦~", "coffee", "tired"),
        item("face-thinking", "Thinking", UNICODE, "(¬_¬) ?", "thinking", "question"),
        item("face-wave", "Hello there", UNICODE, "ヽ(・∀・)ﾉ", "hello", "wave"),

        item("cat-sit", "Sitting cat", ANIMALS, " /\\_/\\\n( o.o )\n > ^ <", "cat", "pet"),
        item("cat-box", "Cat in a box", ANIMALS, "+---------+\n| /\\_/\\ |\n|( o.o )|\n| > ^ < |\n+---------+", "cat", "box"),
        item("owl", "Night owl", ANIMALS, " ,_,\n(O,O)\n(   )\n-\"-\"-", "owl", "bird"),
        item("fish", "Little fish", ANIMALS, "><(((('>", "fish", "sea"),
        item("rabbit", "Bunny", ANIMALS, "(\\_/ )\n(='.'=)\n(\")_(\")", "rabbit", "cute"),
        item("dog", "Good dog", ANIMALS, " / \\__\n(    @\\___\n /         O\n/   (_____/\n/_____/   U", "dog", "puppy"),
        item("butterfly", "Butterfly", ANIMALS, " .==-. .-==.\n  \\  \\ /  /\n   \\  Y  /\n    >   <\n   /  .  \\\n  /__/ \\__\\", "butterfly", "insect"),
        item("snail", "Slow and steady", ANIMALS, "  _@/\n /\\\n/  \\____", "snail", "slow"),
        item("whale", "Tiny whale", ANIMALS, "    __\n___( o)\n\\ <_. )\n `---'", "whale", "ocean"),
        item("penguin", "Penguin", ANIMALS, "  .--.\n ( o_o )\n /|   |\\\n  /   \\", "penguin", "bird"),

        item("sunrise", "Sunrise", NATURE, "   \\  |  /\n    .-*- .\n  -- (   ) --\n    `-*-'\n  /  |  \\", "sun", "morning"),
        item("mountains", "Mountain pass", NATURE, "       /\\        /\\\n  /\\  /  \\  /\\  /  \\\n /  \\/    \\/  \\/    \\\n/________________________\\", "mountain", "landscape"),
        item("tree", "Evergreen", NATURE, "    *\n   /\\\n  /..\\\n /....\\\n/......\\\n   ||\n   ||", "tree", "forest"),
        item("flower", "Wildflower", NATURE, "  .-.-.\n (  :  )\n  '-:-'\n   /|\\\n    |\n   / \\", "flower", "spring"),
        item("cloud", "Passing cloud", NATURE, "   .--.\n .(    ).\n(___.__)__)\n    |\n  rain?", "cloud", "weather"),
        item("moon", "Moon and stars", NATURE, "       .     *\n   *        .\n      .-'''-.\n    .'  .    '.\n   /  .       \\\n   |         . |\n   \\         /\n    '.     .'\n      '-.-'", "moon", "night"),
        item("wave", "Ocean wave", NATURE, "      _\n  ___/ \\___\n /         \\\n/  ~  ~  ~  \\\n~~~~~~~~~~~~~", "ocean", "water"),
        item("campfire", "Campfire", NATURE, "    (  )\n   (    )\n  (      )\n    ||||\n   /||||\\\n  /______\\", "fire", "camping"),

        item("confetti", "Confetti", CELEBRATIONS, "\\  |  /   .  *\n . \\|/  *   /\n--- * ---  .\n  / | \\  *\n*   .   \\ |", "party", "celebrate"),
        item("gift", "A small gift", CELEBRATIONS, "  .--------.\n  |   |    |\n==|===+====|==\n  |   |    |\n  '--------'", "gift", "present"),
        item("cake", "Birthday cake", CELEBRATIONS, "     i i i\n   .-~-~-~-.\n  /         \\\n |  HAPPY!   |\n |___________|\n |___________|", "birthday", "cake"),
        item("balloons", "Balloons", CELEBRATIONS, "  .--.     .--.\n /    \\   /    \\\n|      | |      |\n \\    /   \\    /\n  `--'     `--'\n    |         |", "party", "balloons"),
        item("toast", "Cheers", CELEBRATIONS, "  __     __\n /  \\   /  \\\n|    | |    |\n|____| |____|\n  \\     /\n   `---'", "cheers", "toast"),
        item("heart", "Warm wishes", CELEBRATIONS, "  **   **\n **** ****\n  *******\n   *****\n    ***\n     *", "heart", "love"),
        item("fireworks", "Fireworks", CELEBRATIONS, "     \\ | /\n   --  *  --\n     / | \\\n .     |     .\n  \\   |   /\n   `-._.-'", "fireworks", "celebrate"),
        item("ribbon", "Ribbon", CELEBRATIONS, ".-=========-.\n \\  Hooray! /\n  '-=======-'", "hooray", "banner"),

        item("bolt", "Lightning bolt", NOSTR, "     /\\\n    /  \\\n   / /\\ \\\n  / /  \\ \\\n /_/    \\_\\\n  \\      /\n   \\____/", "lightning", "zap"),
        item("relay", "Relay tower", NOSTR, "     /\\\n    /  \\\n   /____\\\n     ||\n  ___||___\n /   ||   \\\n/____||____\\", "nostr", "relay"),
        item("key", "Key pair", NOSTR, "  .----.       .----.\n / .--. \\     / .--. \\\n| |    | |<==>| |    | |\n \\ '--' /     \\ '--' /\n  '----'       '----'", "keys", "identity"),
        item("zap", "Zap!", NOSTR, "  N\n /|\\\n/ | \\\n  |  \\n  |\n  *", "zap", "lightning"),
        item("network", "A small network", NOSTR, "  (o)----(o)\n   | \\  / |\n   |  \\/  |\n   |  /\\  |\n  (o)----(o)", "network", "peers"),
        item("be-kind", "Be kind online", NOSTR, "+------------------+\n|  stay curious.   |\n|  be kind.        |\n|  verify sources. |\n+------------------+", "kindness", "community"),

        item("banner-hello", "Hello banner", BANNERS, " _   _      _ _       _\n| | | | ___| | | ___ | |\n| |_| |/ _ \\ | |/ _ \\| |\n|  _  |  __/ | | (_) | |\n|_| |_|\\___|_|_|\\___/|_|", "hello", "text"),
        item("banner-wow", "Wow", BANNERS, "__        ___   _!\n\\ \\      / / | | |\n \\ \\ /\\ / /| | | |\n  \\ V  V / | |_| |\n   \\_/\\_/   \\___/", "wow", "text"),
        item("divider-stars", "Star divider", BANNERS, "* * * * * * * * * * * * * * * * * *", "divider", "stars"),
        item("divider-wave", "Wave divider", BANNERS, "~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~ ~", "divider", "simple"),

        item("kaomoji-joy", "Joy", UNICODE, "ヽ(＾Д＾)ﾉ", "happy", "joy"),
        item("kaomoji-love", "Love", UNICODE, "(♡°▽°♡)", "love", "heart"),
        item("kaomoji-sad", "A little sad", UNICODE, "(╥﹏╥)", "sad", "feelings"),
        item("kaomoji-proud", "Proud", UNICODE, "(￣^￣)ゞ", "proud", "salute"),
        item("kaomoji-sleep", "Sleepy", UNICODE, "(－ω－) zzZ", "sleepy", "tired"),
        item("kaomoji-dance", "Dance", UNICODE, "♪┏(・o･)┛♪", "dance", "music"),
        item("kaomoji-applause", "Applause", UNICODE, "👏(・ω・)ﾉ", "applause", "clap"),
        item("kaomoji-cute", "Cute", UNICODE, "(｡♥‿♥｡)", "cute", "love"),
        item("kaomoji-cat", "Cat face", UNICODE, "(=^･ω･^=)", "cat", "animal"),
        item("kaomoji-bear", "Bear face", UNICODE, "ʕ•ᴥ•ʔ", "bear", "animal"),
        item("kaomoji-sparkle", "Sparkles", UNICODE, "｡ﾟ✶ฺ.ヽ(*´∀`*)ﾉ.✶ฺﾟ｡", "sparkle", "celebrate"),
        item("kaomoji-please", "Please", UNICODE, "(人 •͈ᴗ•͈)", "please", "thanks"),
        item("kaomoji-confused", "Confused", UNICODE, "(・・?)", "confused", "question"),
        item("kaomoji-wave", "See you", UNICODE, "ヾ(＾-＾)ノ", "bye", "wave"),
    )

    private fun item(id: String, title: String, category: String, art: String, vararg tags: String) =
        AsciiArtItem(id, title, category, art, tags.toList())
}

/** Device-local favorites, recents, and user-created pieces; no account or network sync. */
internal object AsciiArtStore {
    private const val PREFS = "write_ascii_art_local"
    private const val USER_ITEMS = "user_items"
    private const val FAVORITES_KEY = "favorites"
    private const val RECENTS_KEY = "recents"
    private const val MAX_RECENTS = 12

    fun userItems(context: Context): List<AsciiArtItem> = synchronized(this) {
        val array = prefs(context).getString(USER_ITEMS, null)?.let { runCatching { JSONArray(it) }.getOrNull() } ?: JSONArray()
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf(String::isNotBlank) ?: continue
                val title = obj.optString("title").takeIf(String::isNotBlank) ?: "My art"
                val art = obj.optString("art")
                if (art.isNotBlank()) add(AsciiArtItem(id, title, AsciiArtLibrary.MY_ART, art, listOf("mine"), custom = true))
            }
        }
    }

    fun saveUserItem(context: Context, title: String, art: String, existingId: String? = null): AsciiArtItem? = synchronized(this) {
        val normalized = normalizeUserArt(art) ?: return null
        val safeTitle = title.trim().take(48).ifBlank { "Untitled art" }
        val id = existingId ?: "user-${java.util.UUID.randomUUID()}"
        val current = userItems(context).filterNot { it.id == id }
        val item = AsciiArtItem(id, safeTitle, AsciiArtLibrary.MY_ART, normalized, listOf("mine"), custom = true)
        writeUserItems(context, current + item)
        item
    }

    fun deleteUserItem(context: Context, id: String) = synchronized(this) {
        writeUserItems(context, userItems(context).filterNot { it.id == id })
        val p = prefs(context)
        p.edit().putStringSet(FAVORITES_KEY, favorites(context) - id).putString(RECENTS_KEY, JSONArray(recents(context).filterNot { it == id }).toString()).apply()
    }

    fun favorites(context: Context): Set<String> = prefs(context).getStringSet(FAVORITES_KEY, emptySet())?.toSet() ?: emptySet()
    fun toggleFavorite(context: Context, id: String): Set<String> {
        val updated = favorites(context).let { if (id in it) it - id else it + id }
        prefs(context).edit().putStringSet(FAVORITES_KEY, updated).apply()
        return updated
    }
    fun recents(context: Context): List<String> = prefs(context).getString(RECENTS_KEY, null)?.let { raw ->
        runCatching { JSONArray(raw).let { arr -> (0 until arr.length()).map { index -> arr.optString(index) }.filter(String::isNotBlank) } }.getOrNull()
    } ?: emptyList()
    fun markRecent(context: Context, id: String) {
        val updated = (listOf(id) + recents(context).filterNot { it == id }).take(MAX_RECENTS)
        prefs(context).edit().putString(RECENTS_KEY, JSONArray(updated).toString()).apply()
    }

    private fun normalizeUserArt(raw: String): String? {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n').trimEnd()
        if (text.isBlank() || text.length > 2400 || text.count { it == '\n' } >= 40) return null
        if (text.any {
                it == '\t' || it.code < 0x20 && it != '\n' || it.code in 0x7f..0x9f ||
                    it.code == 0x061c || it.code in 0x200e..0x200f || it.code in 0x202a..0x202e || it.code in 0x2066..0x2069
            }) return null
        if (text.lineSequence().any { it.length > 80 }) return null
        return text
    }

    private fun writeUserItems(context: Context, items: List<AsciiArtItem>) {
        val json = JSONArray()
        items.take(150).forEach { item -> json.put(JSONObject().put("id", item.id).put("title", item.title).put("art", item.art)) }
        prefs(context).edit().putString(USER_ITEMS, json.toString()).apply()
    }
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

internal fun insertAsciiArtAtSelection(
    current: String,
    selectionStart: Int,
    selectionEnd: Int,
    art: String,
): Pair<String, Int> {
    val start = minOf(selectionStart, selectionEnd).coerceIn(0, current.length)
    val end = maxOf(selectionStart, selectionEnd).coerceIn(start, current.length)
    val before = current.substring(0, start)
    val after = current.substring(end)
    val prefix = if (before.isNotEmpty() && !before.endsWith('\n')) "\n\n" else ""
    val suffix = if (after.isNotEmpty() && !after.startsWith('\n')) "\n\n" else ""
    val inserted = prefix + art + suffix
    val result = before + inserted + after
    return result to (before.length + prefix.length + art.length)
}

internal fun asciiArtForInsertion(art: String, wrapForAlignment: Boolean): String =
    if (wrapForAlignment) "```text\n$art\n```" else art
