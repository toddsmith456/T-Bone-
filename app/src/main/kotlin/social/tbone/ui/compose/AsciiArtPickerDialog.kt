package social.tbone.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import android.net.Uri
import android.graphics.Bitmap
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import social.tbone.ui.theme.appBorder
import dev.meadowmark.theme.Meadowmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AsciiArtPickerDialog(
    onDismiss: () -> Unit,
    onUseImage: (uri: Uri) -> Unit,
) {
    val context = LocalContext.current
    var customItems by remember { mutableStateOf(AsciiArtStore.userItems(context)) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var favoriteIds by remember { mutableStateOf(AsciiArtStore.favorites(context)) }
    var recentIds by remember { mutableStateOf(AsciiArtStore.recents(context)) }
    var category by remember { mutableStateOf(AsciiArtLibrary.FEATURED) }
    var query by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var editItem by remember { mutableStateOf<AsciiArtItem?>(null) }
    var creatingArt by remember { mutableStateOf(false) }

    val allItems = remember(customItems) { AsciiArtLibrary.builtIns + customItems }
    val filtered = remember(allItems, category, query, favoriteIds, recentIds) {
        val base = when (category) {
            AsciiArtLibrary.FEATURED -> allItems.filter { it.id in FEATURED_IDS }
            AsciiArtLibrary.MY_ART -> customItems
            AsciiArtLibrary.FAVORITES -> allItems.filter { it.id in favoriteIds }
            AsciiArtLibrary.RECENT -> recentIds.mapNotNull { id -> allItems.firstOrNull { it.id == id } }
            else -> allItems.filter { it.category == category }
        }
        val q = query.trim().lowercase()
        val source = if (q.isEmpty()) base else allItems
        if (q.isEmpty()) source else source.filter { item ->
            item.title.lowercase().contains(q) || item.category.lowercase().contains(q) ||
                item.tags.any { it.lowercase().contains(q) } || item.art.lowercase().contains(q)
        }
    }
    val selected = filtered.firstOrNull { it.id == selectedId } ?: filtered.firstOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 560.dp)
                .heightIn(max = 760.dp)
                .background(if (Meadowmark.active) Meadowmark.colors.birch else BonyColors.Bg, RoundedCornerShape(18.dp))
                .appBorder(1.dp, if (Meadowmark.active) Meadowmark.colors.brass.copy(alpha = 0.7f) else BonyColors.Rule)
                .padding(16.dp),
        ) {
            if (editItem == null && !creatingArt) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ASCII ART IMAGES", style = BonyType.button.copy(color = BonyColors.Text))
                        Text("Offline collection · personal art stays on this device", style = BonyType.caption.copy(color = BonyColors.TextMute))
                    }
                    Text("×", style = BonyType.body.copy(color = BonyColors.TextMute), modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search art") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    AsciiArtLibrary.categories.forEach { name ->
                        val count = when (name) {
                            AsciiArtLibrary.MY_ART -> customItems.size
                            AsciiArtLibrary.FAVORITES -> favoriteIds.size
                            AsciiArtLibrary.RECENT -> recentIds.size
                            else -> null
                        }
                        val label = if (count != null) "$name $count" else name
                        Text(
                            label,
                            style = BonyType.caption.copy(color = if (category == name) BonyColors.Accent else BonyColors.TextMute),
                            modifier = Modifier
                                .appBorder(1.dp, if (category == name) BonyColors.AccentDim else BonyColors.Rule)
                                .clickable { category = name; selectedId = null }
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (category == AsciiArtLibrary.MY_ART) {
                    Text(
                        "+ Create my art",
                        style = BonyType.tag.copy(color = BonyColors.Accent),
                        modifier = Modifier.clickable { editItem = null; creatingArt = true }.padding(vertical = 6.dp),
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val isSelected = selectedId == item.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) BonyColors.Accent.copy(alpha = 0.08f) else BonyColors.Surface, RoundedCornerShape(10.dp))
                                .border(1.dp, if (isSelected) BonyColors.AccentDim else BonyColors.Rule, RoundedCornerShape(10.dp))
                                .clickable { selectedId = item.id }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = BonyType.tag.copy(color = BonyColors.Text))
                                Text(item.category, style = BonyType.caption.copy(color = BonyColors.TextMute), maxLines = 1)
                            }
                            Text(
                                if (item.id in favoriteIds) "★" else "☆",
                                style = BonyType.body.copy(color = BonyColors.Accent),
                                modifier = Modifier.clickable {
                                    favoriteIds = AsciiArtStore.toggleFavorite(context, item.id)
                                }.padding(8.dp),
                            )
                        }
                    }
                    if (filtered.isEmpty()) {
                        item { Text("No matches here yet.", style = BonyType.caption.copy(color = BonyColors.TextMute), modifier = Modifier.padding(10.dp)) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                selected?.let { item ->
                    val previewResult by produceState<Result<Bitmap>?>(null, item.id, item.art, item.credit, item.imageResource) {
                        value = withContext(Dispatchers.Default) {
                            runCatching { AsciiArtImageRenderer.render(context, item) }
                        }
                    }
                    val preview = previewResult?.getOrNull()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, style = BonyType.tag.copy(color = BonyColors.Text), modifier = Modifier.weight(1f))
                        Text(if (item.imageResource != null) "Full-colour ASCII image" else "${item.art.lines().size} lines · ${item.art.lines().maxOfOrNull(String::length) ?: 0} columns", style = BonyType.caption.copy(color = BonyColors.TextMute))
                    }
                    Spacer(Modifier.height(6.dp))
                    if (preview != null) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = if (item.imageResource != null) "${item.title}, full-colour ASCII art" else "${item.title}, white art on black",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                                .background(androidx.compose.ui.graphics.Color.Black, RoundedCornerShape(8.dp))
                                .border(1.dp, BonyColors.Rule, RoundedCornerShape(8.dp)),
                        )
                    } else {
                        Text(
                            if (previewResult?.isFailure == true) "Preview could not be rendered." else "Preparing image preview…",
                            style = BonyType.caption.copy(color = BonyColors.TextMute),
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    Text(if (item.imageResource != null) "Full colour · lossless PNG · preview before adding" else "White on black · lossless PNG · preview before adding", style = BonyType.caption.copy(color = BonyColors.TextMute), modifier = Modifier.padding(top = 5.dp))
                    item.credit?.let { Text(it, style = BonyType.caption.copy(color = BonyColors.TextMute), modifier = Modifier.padding(top = 2.dp)) }
                    imageError?.let { Text(it, style = BonyType.caption.copy(color = BonyColors.Danger)) }
                    if (item.custom) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Edit", style = BonyType.caption.copy(color = BonyColors.Accent), modifier = Modifier.clickable { editItem = item }.padding(vertical = 5.dp))
                            Text("Delete", style = BonyType.caption.copy(color = BonyColors.Danger), modifier = Modifier.clickable {
                                AsciiArtStore.deleteUserItem(context, item.id)
                                customItems = AsciiArtStore.userItems(context)
                                selectedId = null
                                favoriteIds = AsciiArtStore.favorites(context)
                            }.padding(vertical = 5.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val chosen = selected ?: return@Button
                            imageError = null
                            val rendered = preview ?: return@Button
                            runCatching { AsciiArtImageRenderer.savePng(rendered, context.cacheDir) }
                                .onSuccess { file ->
                                    AsciiArtStore.markRecent(context, chosen.id)
                                    recentIds = AsciiArtStore.recents(context)
                                    onUseImage(Uri.fromFile(file))
                                }
                                .onFailure { imageError = "Could not prepare this image. Please try again." }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = preview != null,
                    ) { Text("Add image to post") }
                }
            } else {
                ArtEditor(
                    initial = editItem,
                    onCancel = { editItem = null; creatingArt = false },
                    onSave = { title, art, existingId ->
                        val saved = AsciiArtStore.saveUserItem(context, title, art, existingId)
                        if (saved == null) return@ArtEditor false
                        customItems = AsciiArtStore.userItems(context)
                        category = AsciiArtLibrary.MY_ART
                        selectedId = saved.id
                        editItem = null
                        creatingArt = false
                        true
                    },
                )
            }
        }
    }
}

@Composable
private fun ArtEditor(
    initial: AsciiArtItem?,
    onCancel: () -> Unit,
    onSave: (title: String, art: String, existingId: String?) -> Boolean,
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var art by remember(initial?.id) { mutableStateOf(initial?.art.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    Text(if (initial == null) "CREATE MY ART" else "EDIT MY ART", style = BonyType.button.copy(color = BonyColors.Text))
    Spacer(Modifier.height(8.dp))
    Text("Saved only on this device · max 80 columns and 40 lines", style = BonyType.caption.copy(color = BonyColors.TextMute))
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(value = title, onValueChange = { title = it.take(48) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = art,
        onValueChange = { art = it.replace('\t', ' '); error = null },
        label = { Text("Paste or type multiline art") },
        modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 330.dp),
        textStyle = BonyType.caption.copy(color = BonyColors.Text, fontFamily = FontFamily.Monospace, lineHeight = 17.sp),
    )
    Spacer(Modifier.height(5.dp))
    Text("${art.lines().size} lines · ${art.lines().maxOfOrNull(String::length) ?: 0}/80 columns · ${art.length}/2400 chars", style = BonyType.caption.copy(color = BonyColors.TextMute))
    error?.let { Text(it, style = BonyType.caption.copy(color = BonyColors.Danger)) }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Cancel", style = BonyType.tag.copy(color = BonyColors.TextMute), modifier = Modifier.clickable(onClick = onCancel).padding(8.dp))
        Button(onClick = {
            val success = onSave(title, art, initial?.id)
            if (!success) error = "Art must be non-empty, max 80 columns / 40 lines, with no tabs or control characters."
        }) { Text("Save locally") }
    }
}

private val FEATURED_IDS = setOf("magic-sleeping-cat", "magic-torii-gate", "magic-spiral-galaxy", "magic-clockwork", "magic-hummingbird", "magic-venice", "magic-penguins", "magic-snow-fox", "kaomoji-joy", "face-shrug", "face-hug", "kaomoji-love")
