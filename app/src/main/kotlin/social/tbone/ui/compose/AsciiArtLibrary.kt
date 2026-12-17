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
    val credit: String? = null,
    val imageResource: Int? = null,
)

/** Curated offline collection. Full-colour source works are packaged as PNG image art. */
internal object AsciiArtLibrary {
    const val FEATURED = "Featured"
    const val ANIMALS = "Animals"
    const val LANDSCAPES = "Landscapes"
    const val CITIES = "Cities"
    const val COSMOS = "Cosmos"
    const val THINGS = "Things"
    const val CLASSIC_ASCII = "Classic ASCII"
    const val UNICODE = "Unicode & Kaomoji"
    const val MY_ART = "My Art"
    const val FAVORITES = "Favorites"
    const val RECENT = "Recent"

    val categories = listOf(FEATURED, ANIMALS, LANDSCAPES, CITIES, COSMOS, THINGS, CLASSIC_ASCII, UNICODE, MY_ART, FAVORITES, RECENT)

    val builtIns: List<AsciiArtItem> = listOf(
        imageItem("magic-butterfly", "Butterfly", ANIMALS, social.tbone.R.drawable.ascii_butterfly, "nature", "garden"),
        imageItem("magic-penguins", "Penguin Belly Slide", ANIMALS, social.tbone.R.drawable.ascii_penguin_waddle_slide, "penguin", "winter"),
        imageItem("magic-snow-fox", "Fox Trotting in Snow", ANIMALS, social.tbone.R.drawable.ascii_snow_fox_trot, "fox", "winter"),
        imageItem("magic-sleeping-cat", "Sleeping Cat", ANIMALS, social.tbone.R.drawable.ascii_sleeping_cat, "cat", "cozy"),
        imageItem("magic-hummingbird", "Hummingbird at Hibiscus", ANIMALS, social.tbone.R.drawable.ascii_hummingbird_hibiscus, "bird", "flower"),
        imageItem("magic-arctic-icebergs", "Arctic Icebergs", LANDSCAPES, social.tbone.R.drawable.ascii_arctic_icebergs, "ice", "polar"),
        imageItem("magic-mountain-sunrise", "Mountain Sunrise", LANDSCAPES, social.tbone.R.drawable.ascii_mountain_sunrise, "mountain", "sunrise"),
        imageItem("magic-torii-gate", "Torii Gate Tunnel", CITIES, social.tbone.R.drawable.ascii_torii_gate_tunnel, "japan", "shrine"),
        imageItem("magic-venice", "Venice Gondola Canal", CITIES, social.tbone.R.drawable.ascii_venice_gondola_canal, "venice", "canal"),
        imageItem("magic-kyoto", "Pagoda Lantern Lane", CITIES, social.tbone.R.drawable.ascii_kyoto_pagoda_dusk, "kyoto", "pagoda"),
        imageItem("magic-spiral-galaxy", "Spiral Galaxy", COSMOS, social.tbone.R.drawable.ascii_spiral_galaxy, "space", "stars"),
        imageItem("magic-eclipse", "Solar Eclipse", COSMOS, social.tbone.R.drawable.ascii_eclipse, "moon", "night"),
        imageItem("magic-meteor-shower", "Meteor Shower Lake", COSMOS, social.tbone.R.drawable.ascii_meteor_shower, "meteor", "stars"),
        imageItem("magic-clockwork", "Clockwork Gears", THINGS, social.tbone.R.drawable.ascii_clockwork_gears, "gears", "mechanical"),
        imageItem("magic-ferris-wheel", "Ferris Wheel", THINGS, social.tbone.R.drawable.ascii_ferris_wheel, "fair", "night"),

        // Original 7-bit keyboard art, authored for this app. Kept separate from
        // the full-colour gallery and rasterized through the same image-only flow.
        item("classic-cat", "Window cat", CLASSIC_ASCII, """
            |\_/|
            | @ @   Meow!
            |   \
            |  _|
            |_/\
        """.trimIndent(), "cat", "window", credit = "Original artwork · T-Bone"),
        item("classic-owl", "Night owl", CLASSIC_ASCII, """
             ,_,
            (O,O)
            (   )
             "-"
        """.trimIndent(), "owl", "night", credit = "Original artwork · T-Bone"),
        item("classic-fish", "Little fish", CLASSIC_ASCII, """
                   /`\
              ____/   `\\___
             /    o       o  `>
             \________________/
        """.trimIndent(), "fish", "ocean", credit = "Original artwork · T-Bone"),
        item("classic-turtle", "Slow and steady", CLASSIC_ASCII, """
                 __
            .-""|  |
           /___|__|___
           \  o    o /
            `-.____.-'
              /    \\__
             /_________\\
        """.trimIndent(), "turtle", "slow", credit = "Original artwork · T-Bone"),
        item("classic-butterfly", "Butterfly", CLASSIC_ASCII, """
            .==-.                   .-==.
             \()8`-._  `.   .'  _.-'8()/
             (88"   ::.  \./  .::   "88)
              \_.'`-:::::(#):::::-'`._/
                `._... .q(_)p. ..._.'
        """.trimIndent(), "butterfly", "garden", credit = "Original artwork · T-Bone"),
        item("classic-tree", "Pine tree", CLASSIC_ASCII, """
                  /\
                 /**\
                /****\
               /******\
              /********\
                  ||
                  ||
        """.trimIndent(), "tree", "forest", credit = "Original artwork · T-Bone"),
        item("classic-mountain", "Mountain sunrise", CLASSIC_ASCII, """
                      \  |  /
                    `.  .-.  .'
                 ---- (   ) ----
                    .' `-' `.
                      / | \\n                   /\     /\
                  /  \   /  \
                 /____\_/____\
        """.trimIndent(), "mountain", "sunrise", credit = "Original artwork · T-Bone"),
        item("classic-moon", "Crescent moon", CLASSIC_ASCII, """
                    _..._
                 .:::::::.'
                :::::::'
                :::::::
                `:::::::.
                  `:::::::.
                    `-::-'
        """.trimIndent(), "moon", "night", credit = "Original artwork · T-Bone"),
        item("classic-rocket", "Rocket launch", CLASSIC_ASCII, """
                   /\
                  /  \
                 |    |
                 |NASA|
                 |    |
                /|    |\
               /_|____|_\
                  / /\ \
                 /_/  \_\
                  /_/\_\
                 /_/  \_\
                   ^^ ^^
        """.trimIndent(), "rocket", "space", credit = "Original artwork · T-Bone"),
        item("classic-house", "Little house", CLASSIC_ASCII, """
                  /\
                 /  \
                /____\
                | [] |
                |    |
                | __ |
                ||  ||
                |____|
        """.trimIndent(), "house", "home", credit = "Original artwork · T-Bone"),
        item("classic-sailboat", "Sailboat", CLASSIC_ASCII, """
                    |\
                    | \
                    |  \
                   /|   \
                  / |    \
                 /__|_____\
                   /_______\
                    \
                     `-._
        """.trimIndent(), "sailboat", "sea", credit = "Original artwork · T-Bone"),
        item("classic-coffee", "Coffee break", CLASSIC_ASCII, """
                 ( (
                  ) )
               ._______.
               |       |]
               \       /
                `-----'
              COFFEE TIME
        """.trimIndent(), "coffee", "break", credit = "Original artwork · T-Bone"),
        item("classic-heart", "Heart in a box", CLASSIC_ASCII, """
             .--------.
             |  .-.   |
             | (   )  |
             |  `-'   |
             |   /\  |
             |  /__\ |
             `--------'
        """.trimIndent(), "heart", "gift", credit = "Original artwork · T-Bone"),

        // Unicode/kaomoji are intentionally retained; personal saved art is device-local.
        item("face-grin", "Bright grin", UNICODE, "(•‿•)", "smile", "happy"),
        item("face-shrug", "Shrug", UNICODE, "¯\\_(ツ)_/¯", "shrug", "mood"),
        item("face-tableflip", "Table flip", UNICODE, "(╯°□°)╯︵ ┻━┻", "table", "dramatic"),
        item("face-unflip", "Table restore", UNICODE, "┬─┬ ノ( ゜-゜ノ)", "table", "calm"),
        item("face-hug", "A little hug", UNICODE, "(づ｡◕‿‿◕｡)づ", "hug", "care"),
        item("face-sparkle", "Sparkle eyes", UNICODE, "(☆▽☆)", "excited", "stars"),
        item("face-coffee", "Need coffee", UNICODE, "( -_-)旦~", "coffee", "tired"),
        item("face-thinking", "Thinking", UNICODE, "(¬_¬) ?", "thinking", "question"),
        item("face-wave", "Hello there", UNICODE, "ヽ(・∀・)ﾉ", "hello", "wave"),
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

    private fun imageItem(id: String, title: String, category: String, resource: Int, vararg tags: String) =
        AsciiArtItem(id, title, category, "", tags.toList(), credit = "ASCII Magic · MIT License", imageResource = resource)

    private fun item(
        id: String,
        title: String,
        category: String,
        art: String,
        vararg tags: String,
        credit: String? = null,
    ) = AsciiArtItem(id, title, category, art, tags.toList(), credit = credit)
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
