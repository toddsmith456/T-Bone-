package social.tbone.ui.notes

import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchLetter
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import social.tbone.ui.theme.appBorder
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import social.tbone.notes.ChecklistCodec
import social.tbone.notes.ChecklistData
import social.tbone.notes.ChecklistItem
import social.tbone.notes.NoteKind
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import kotlinx.coroutines.delay

/**
 * Full-screen checklist editor. Encrypted with the exact same AES-256-GCM key
 * as notes (the checklist is serialized to JSON, then encrypted). The add-item
 * field is pinned above the keyboard via imePadding, so the typing space never
 * disappears under it. Auto-saves on a debounce and again when leaving. Item
 * text can contain web links — tinted, tap to open, long-press to copy.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChecklistEditorScreen(
    id: String,
    folderId: String? = null,
    onBack: () -> Unit,
    onShare: (String) -> Unit,
    onPublish: (String) -> Unit = {},
    viewModel: NotesViewModel = hiltViewModel(),
) {

    val context = LocalContext.current
    val editorEpoch = remember(viewModel, id) { viewModel.currentWipeEpoch() }
    var exiting by remember { mutableStateOf(false) }
    var skipDisposeSave by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<ChecklistItem>>(emptyList()) }
    var deleted by remember { mutableStateOf(false) }
    var savedId by remember { mutableStateOf<String?>(if (id.isBlank()) null else id) }
    var lastSavedJson by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editText by remember { mutableStateOf("") }

    // Never overwrite an existing note if loading or decoding failed.
    LaunchedEffect(id) {
        try {
            if (id.isNotBlank()) {
                val note = viewModel.getNote(id)
                    ?: throw IllegalStateException("Checklist not found")
                if (note.kind != NoteKind.CHECKLIST) throw IllegalStateException("Not a checklist")
                val data = ChecklistCodec.decodeOrNull(note.text) ?: throw IllegalStateException("Invalid checklist")
                title = data.title
                items = data.items
                lastSavedJson = ChecklistCodec.encode(ChecklistData(title, items))
                savedId = note.id
            }
            loaded = true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            loadFailed = true
            android.widget.Toast.makeText(context, "Could not load checklist. No changes will be saved.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun currentJson(): String = ChecklistCodec.encode(
        ChecklistData(title, items.filter { it.text.isNotBlank() })
    )

    fun performSave(force: Boolean = false, onError: (Exception) -> Unit = {
        android.widget.Toast.makeText(context, "Could not save checklist; please try again.", android.widget.Toast.LENGTH_LONG).show()
    }, onDone: () -> Unit = {}) {
        if (deleted || !loaded) return
        val json = currentJson()
        if ((!force && json == lastSavedJson) || (savedId == null && title.isBlank() && items.none { it.text.isNotBlank() })) {
            onDone()
            return
        }
        val noteId = savedId ?: java.util.UUID.randomUUID().toString().also { savedId = it }
        viewModel.saveChecklist(noteId, title, items, folderId, epoch = editorEpoch, onError = onError) { newId ->
            savedId = newId
            lastSavedJson = json
            onDone()
        }
    }

    LaunchedEffect(title, items, loaded) {
        if (loaded) {
            delay(1_200)
            performSave()
        }
    }

    val saveOnExit by rememberUpdatedState({ if (!skipDisposeSave) performSave() })
    DisposableEffect(Unit) { onDispose { saveOnExit() } }

    fun back() {
        if (exiting || deleted) return
        if (!loaded) { skipDisposeSave = true; onBack(); return }
        exiting = true
        fun saveBeforeLeaving() {
            val submitted = currentJson()
            performSave(force = true, onError = {
                exiting = false
                android.widget.Toast.makeText(context, "Could not save checklist; please try again.", android.widget.Toast.LENGTH_LONG).show()
            }) {
                if (currentJson() != submitted) saveBeforeLeaving()
                else { skipDisposeSave = true; onBack() }
            }
        }
        saveBeforeLeaving()
    }
    BackHandler { back() }

    fun addItem() {
        val t = draft.trim()
        if (t.isEmpty()) return
        items = items + ChecklistItem(text = t)
        draft = ""
    }

    if (!loaded) {
        Box(Modifier.fillMaxSize().then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchLetter(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (loadFailed) "checklist unavailable" else "loading checklist…", color = BonyColors.TextMute)
                Text("← back", Modifier.clickable { back() }.padding(16.dp), color = BonyColors.Accent)
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchLetter(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg))
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        // ── Top bar: back · title · share / delete ────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "←",
                style = BonyType.body.copy(color = BonyColors.TextMute),
                modifier = Modifier.clickable { back() },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (id.isBlank()) "new checklist" else "checklist",
                style = BonyType.body.copy(color = BonyColors.Text),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "share",
                style = BonyType.tag.copy(color = BonyColors.Accent),
                modifier = Modifier
                    .appBorder(1.dp, BonyColors.AccentDim)
                    .clickable { onShare(ChecklistData(title, items).toDisplayText()) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "delete",
                style = BonyType.tag.copy(color = BonyColors.Danger),
                modifier = Modifier
                    .appBorder(1.dp, BonyColors.Danger)
                    .clickable {
                        if (!deleted && !exiting) {
                            deleted = true
                            val target = savedId
                            if (target == null) { skipDisposeSave = true; onBack() }
                            else viewModel.delete(target, epoch = editorEpoch, onError = {
                                deleted = false
                                android.widget.Toast.makeText(context, "Could not delete checklist; please try again.", android.widget.Toast.LENGTH_LONG).show()
                            }) { skipDisposeSave = true; onBack() }
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

        // ── Title + progress ──────────────────────────────────────────────────
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = { Text("checklist title", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
            singleLine = true,
            textStyle = BonyType.body.copy(color = BonyColors.Text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val done = items.count { it.checked }
            Text(
                text = if (items.isEmpty()) "no items yet"
                    else "$done/${items.size} done",
                style = BonyType.caption.copy(color = BonyColors.TextMute),
                modifier = Modifier.weight(1f),
            )
        }

        // ── Items ─────────────────────────────────────────────────────────────
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "add your first item below",
                    style = BonyType.meta.copy(color = BonyColors.TextMute),
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(items, key = { index, item -> item.text to index }) { index, item ->
                    ChecklistItemRow(
                        item = item,
                        onToggle = {
                            items = items.mapIndexed { i, it ->
                                if (i == index) it.copy(checked = !it.checked) else it
                            }
                        },
                        onDelete = {
                            items = items.filterIndexed { i, _ -> i != index }
                        },
                        onEdit = {
                            editingIndex = index
                            editText = item.text
                        },
                    )
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))
                }
                // Bottom buffer so the last item never hugs the add bar.
                item { Spacer(Modifier.height(48.dp)) }
            }
        }

        // ── Add-item field: pinned above the keyboard ─────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("add an item…", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
                singleLine = true,
                textStyle = BonyType.body.copy(color = BonyColors.Text),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { addItem() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .appBorder(1.dp, if (draft.isNotBlank()) BonyColors.Accent else BonyColors.Rule)
                    .clickable(enabled = draft.isNotBlank()) { addItem() }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "ADD",
                    style = BonyType.tag.copy(
                        color = if (draft.isNotBlank()) BonyColors.Accent else BonyColors.TextMute,
                    ),
                )
            }
        }
    }

    // Item edit overlay.
    editingIndex?.let { index ->
        ItemEditOverlay(
            initial = editText,
            onDismiss = { editingIndex = null },
            onSave = { newText ->
                val t = newText.trim()
                if (t.isNotEmpty()) {
                    items = items.mapIndexed { i, it ->
                        if (i == index) it.copy(text = t) else it
                    }
                }
                editingIndex = null
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChecklistItemRow(
    item: ChecklistItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onToggle, onLongClick = onEdit)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Custom checkbox matching the app's text/border style.
        Box(
            modifier = Modifier
                .size(18.dp)
                .appBorder(1.dp, if (item.checked) BonyColors.Accent else BonyColors.RuleStrong)
                .background(if (item.checked) BonyColors.AccentBg else BonyColors.Bg)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (item.checked) {
                Text(
                    text = "✓",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // Each task expands independently; long lists never share one global
        // expand/collapse control. Links remain tappable in both states.
        var expanded by remember(item.text) { mutableStateOf(false) }
        var canExpand by remember(item.text) { mutableStateOf(false) }
        Column(modifier = Modifier.weight(1f)) {
            LinkSegmentedText(
                text = item.text,
                style = BonyType.body.copy(
                    color = if (item.checked) BonyColors.TextMute else BonyColors.Text,
                ),
                modifier = Modifier.fillMaxWidth(),
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    if (!expanded && layout.hasVisualOverflow) canExpand = true
                },
            )
            if (canExpand || expanded) {
                Text(
                    text = if (expanded) "See less" else "See more",
                    style = BonyType.meta.copy(color = BonyColors.Accent),
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "✎",
            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
            modifier = Modifier
                .padding(6.dp)
                .clickable(onClick = onEdit),
        )
        Text(
            text = "×",
            style = BonyType.body.copy(color = BonyColors.Danger),
            modifier = Modifier
                .padding(6.dp)
                .clickable(onClick = onDelete),
        )
    }
}

/** Centered overlay to edit a single checklist item. */
@Composable
private fun ItemEditOverlay(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BonyColors.Bg.copy(alpha = 0.75f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .appBorder(1.dp, BonyColors.RuleStrong)
                .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
                .clickable(enabled = false) {}
                .padding(16.dp),
        ) {
            Text(
                text = "edit item",
                style = BonyType.body.copy(color = BonyColors.Text),
                modifier = Modifier.padding(bottom = 10.dp),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = BonyType.body.copy(color = BonyColors.Text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "cancel",
                    style = BonyType.tag.copy(color = BonyColors.TextMute),
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(8.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "save",
                    style = BonyType.tag.copy(
                        color = if (text.isNotBlank()) BonyColors.Accent else BonyColors.TextMute,
                    ),
                    modifier = Modifier
                        .clickable(enabled = text.isNotBlank()) { onSave(text) }
                        .padding(8.dp),
                )
            }
        }
    }
}
