package social.tbone.ui.notes

import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchIvyRoom
import dev.youniversal.theme.YouniversalEmptyState
import dev.youniversal.theme.YouniversalTheme
import social.tbone.ui.theme.appBorder
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import social.tbone.notes.NoteFolderUi
import social.tbone.notes.NoteKind
import social.tbone.notes.NoteUi
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.defaultMinSize

private sealed interface FabAction {
    data object NewNote : FabAction
    data object NewChecklist : FabAction
    data object NewFolder : FabAction
}

/**
 * The Notes tool — encrypted on-device notes, checklists and folders.
 * A single floating + button offers New Note / New Checklist / New Folder.
 * Folders can hold any number of notes + checklists; the long-press popup
 * moves items into folders, pins, reorders, copies, shares or deletes them.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotesScreen(
    onBack: () -> Unit,
    onNewNote: () -> Unit,
    onOpenNote: (String) -> Unit,
    onNewChecklist: () -> Unit,
    onOpenChecklist: (String) -> Unit,
    onOpenFolder: (String, String) -> Unit,
    onInfo: () -> Unit,
    onShare: (String) -> Unit,
    onPublish: (String) -> Unit = {},
    viewModel: NotesViewModel = hiltViewModel(),
) {

    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val encryptionVerified by viewModel.encryptionVerified.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var fabMenu by remember { mutableStateOf(false) }
    var newFolderDialog by remember { mutableStateOf(false) }
    var noteTarget by remember { mutableStateOf<NoteUi?>(null) }
    var folderTarget by remember { mutableStateOf<NoteFolderUi?>(null) }
    var chooseFolderFor by remember { mutableStateOf<String?>(null) }
    var renameFolderFor by remember { mutableStateOf<NoteFolderUi?>(null) }

    LaunchedEffect(error) {
        if (error != null) {
            delay(2_500)
            viewModel.clearError()
        }
    }

    // Side insets matter here: the app is edge-to-edge, and a side system bar or a
    // cutout in landscape previously overlapped this screen — the floating
    // add button ended up half off the edge and the top bar was clipped. Padding
    // the container is enough for both, because the button is aligned inside it.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ),
            ),
        // Alignment belongs on the container: a child-side align() depends on
        // the parent actually being a Box with this scope, and when that was not
        // the case the button was laid out from the wrong origin.
        contentAlignment = Alignment.BottomEnd,
    ) {
        NotesMainContent(
            notes = notes,
            folders = folders,
            encryptionVerified = encryptionVerified,
            error = error,
            onBack = onBack,
            onInfo = onInfo,
            onNewNote = onNewNote,
            onOpenNote = onOpenNote,
            onOpenChecklist = onOpenChecklist,
            onOpenFolder = onOpenFolder,
            onNoteLongClick = { noteTarget = it },
            onFolderLongClick = { folderTarget = it },
        )
        NotesAddButton(
            modifier = Modifier,
            onClick = { fabMenu = true },
        )
    }

    // ── + popup ────────────────────────────────────────────────────────────────
    if (fabMenu) {
        FabMenuOverlay(
            onDismiss = { fabMenu = false },
            onNewNote = { fabMenu = false; onNewNote() },
            onNewChecklist = { fabMenu = false; onNewChecklist() },
            onNewFolder = { fabMenu = false; newFolderDialog = true },
        )
    }

    // ── New-folder dialog ──────────────────────────────────────────────────────
    if (newFolderDialog) {
        NameDialog(
            title = "new folder",
            initial = "",
            confirmLabel = "create",
            onDismiss = { newFolderDialog = false },
            onConfirm = { name ->
                newFolderDialog = false
                if (name.isNotBlank()) viewModel.addFolder(name)
            },
        )
    }

    // ── Rename-folder dialog ───────────────────────────────────────────────────
    renameFolderFor?.let { folder ->
        NameDialog(
            title = "rename folder",
            initial = folder.name,
            confirmLabel = "rename",
            onDismiss = { renameFolderFor = null },
            onConfirm = { name ->
                renameFolderFor = null
                if (name.isNotBlank()) viewModel.renameFolder(folder.id, name)
            },
        )
    }

    // ── Note long-press popup ──────────────────────────────────────────────────
    noteTarget?.let { note ->
        NoteActionsOverlay(
            note = note,
            onDismiss = { noteTarget = null },
            onCopy = { copyToClipboard(context, note.shareText()); noteTarget = null },
            onShare = { onShare(note.shareText()); noteTarget = null },
            onPublish = { onPublish(note.shareText()); noteTarget = null },
            onPinToggle = { viewModel.pinToggle(note.id); noteTarget = null },
            onMoveUp = { viewModel.moveUp(note.id); noteTarget = null },
            onMoveDown = { viewModel.moveDown(note.id); noteTarget = null },
            onAddToFolder = { chooseFolderFor = note.id; noteTarget = null },
            onDelete = { viewModel.delete(note.id); noteTarget = null },
        )
    }

    // ── Folder long-press popup ────────────────────────────────────────────────
    folderTarget?.let { folder ->
        FolderActionsOverlay(
            folder = folder,
            onDismiss = { folderTarget = null },
            onRename = { folderTarget = null; renameFolderFor = folder },
            onPinToggle = { viewModel.pinFolderToggle(folder.id); folderTarget = null },
            onMoveUp = { viewModel.folderMoveUp(folder.id); folderTarget = null },
            onMoveDown = { viewModel.folderMoveDown(folder.id); folderTarget = null },
            onDelete = { viewModel.deleteFolder(folder.id); folderTarget = null },
        )
    }

    // ── Folder chooser (add to folder) ────────────────────────────────────────
    chooseFolderFor?.let { noteId ->
        FolderChooserOverlay(
            folders = folders,
            onDismiss = { chooseFolderFor = null },
            onPick = { folderId ->
                viewModel.moveToFolder(noteId, folderId)
                chooseFolderFor = null
            },
        )
    }
}

@Composable
private fun NotesMainContent(
    notes: List<NoteUi>,
    folders: List<NoteFolderUi>,
    encryptionVerified: Boolean,
    error: String?,
    onBack: () -> Unit,
    onInfo: () -> Unit,
    onNewNote: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenChecklist: (String) -> Unit,
    onOpenFolder: (String, String) -> Unit,
    onNoteLongClick: (NoteUi) -> Unit,
    onFolderLongClick: (NoteFolderUi) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg))
            .statusBarsPadding(),
    ) {
        NotesTopBar(encryptionVerified = encryptionVerified, onBack = onBack, onInfo = onInfo)
        NotesDivider()
        error?.let { NotesErrorBanner(it) }

        if (notes.isEmpty() && folders.isEmpty()) {
            NotesEmptyState(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onNewNote = onNewNote,
            )
        } else {
            NotesList(
                notes = notes,
                folders = folders,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onOpenNote = onOpenNote,
                onOpenChecklist = onOpenChecklist,
                onOpenFolder = onOpenFolder,
                onNoteLongClick = onNoteLongClick,
                onFolderLongClick = onFolderLongClick,
            )
        }
    }
}

@Composable
private fun NotesTopBar(
    encryptionVerified: Boolean,
    onBack: () -> Unit,
    onInfo: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "←",
            style = BonyType.body.copy(color = BonyColors.TextMute),
            modifier = Modifier.clickable { onBack() },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "notes",
            style = BonyType.body.copy(color = BonyColors.Text),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (encryptionVerified) "ⓘ encryption" else "ⓘ encryption ⚠",
            style = BonyType.tag.copy(
                color = if (encryptionVerified) BonyColors.Accent else BonyColors.Danger,
            ),
            modifier = Modifier
                .appBorder(1.dp, if (encryptionVerified) BonyColors.AccentDim else BonyColors.Danger)
                .clickable { onInfo() }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun NotesErrorBanner(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(BonyColors.Danger.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text = message, style = BonyType.meta.copy(color = BonyColors.Danger))
    }
}

@Composable
private fun NotesEmptyState(modifier: Modifier, onNewNote: () -> Unit) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (YouniversalTheme.enabled) {
            YouniversalEmptyState(
                title = "no notes yet",
                description = "encrypted on-device notes + checklists + folders",
                action = {
                    Box(
                        modifier = Modifier
                            .appBorder(1.dp, BonyColors.Accent)
                            .clickable { onNewNote() }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    ) {
                        Text("+ WRITE A NOTE", style = BonyType.button.copy(color = BonyColors.Accent))
                    }
                },
            )
            return@Box
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "no notes yet",
                style = BonyType.body.copy(color = BonyColors.TextDim),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "encrypted on-device notes + checklists + folders",
                style = BonyType.meta.copy(color = BonyColors.TextMute),
            )
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .appBorder(1.dp, BonyColors.Accent)
                    .clickable { onNewNote() }
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text("+ WRITE A NOTE", style = BonyType.button.copy(color = BonyColors.Accent))
            }
        }
    }
}

@Composable
private fun NotesList(
    notes: List<NoteUi>,
    folders: List<NoteFolderUi>,
    modifier: Modifier,
    onOpenNote: (String) -> Unit,
    onOpenChecklist: (String) -> Unit,
    onOpenFolder: (String, String) -> Unit,
    onNoteLongClick: (NoteUi) -> Unit,
    onFolderLongClick: (NoteFolderUi) -> Unit,
) {
    // Everything below is derived once per notes/folders change instead of on every
    // recomposition. These must live OUTSIDE LazyColumn: its content lambda is a
    // LazyListScope, not a composable scope, so `remember` cannot be called there.
    // Before this the sort, the per-folder count (a full O(notes) scan per folder,
    // so O(folders x notes)) and the unfiled filter ran on every pass; under
    // Youniversal the row content changes far more often, which made the list
    // stutter.
    val pinned = remember(notes) { notes.filter { it.pinned }.sortedBy { it.sortOrder } }
    val folderList = remember(folders) {
        folders.sortedWith(
            compareByDescending<NoteFolderUi> { it.pinned }.thenBy { it.sortOrder }.thenBy { it.name },
        )
    }
    val countsByFolder = remember(notes) { notes.groupingBy { it.folderId }.eachCount() }
    val unfiled = remember(notes) {
        notes.filter { !it.pinned && it.folderId.isNullOrBlank() }.sortedBy { it.sortOrder }
    }

    LazyColumn(modifier = modifier.navigationBarsPadding()) {
        // Pinned first (the very top), regardless of folder.
        items(pinned, key = { "n_${it.id}" }) { note ->
            NotesListNoteRow(
                note = note,
                onOpenNote = onOpenNote,
                onOpenChecklist = onOpenChecklist,
                onLongClick = { onNoteLongClick(note) },
            )
            NotesDivider()
        }

        // Folders in order, each with its unpinned children.
        folderList.forEach { folder ->
            val folderId = folder.id
            item(key = "f_$folderId") {
                FolderRow(
                    folder = folder,
                    count = countsByFolder[folderId] ?: 0,
                    onToggle = { onOpenFolder(folderId, folder.name) },
                    onLongClick = { onFolderLongClick(folder) },
                )
                NotesDivider()
            }
        }

        // Un-filed unpinned notes.
        items(unfiled, key = { "u_${it.id}" }) { note ->
            NotesListNoteRow(
                note = note,
                onOpenNote = onOpenNote,
                onOpenChecklist = onOpenChecklist,
                onLongClick = { onNoteLongClick(note) },
            )
            NotesDivider()
        }
        item { Spacer(Modifier.height(88.dp)) }
    }
}

@Composable
private fun NotesListNoteRow(
    note: NoteUi,
    onOpenNote: (String) -> Unit,
    onOpenChecklist: (String) -> Unit,
    onLongClick: () -> Unit,
) {
    NoteRow(
        note = note,
        onClick = {
            when (note.kind) {
                NoteKind.NOTE -> onOpenNote(note.id)
                NoteKind.CHECKLIST -> onOpenChecklist(note.id)
            }
        },
        onLongClick = onLongClick,
    )
}

@Composable
private fun NotesDivider() {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))
}

/**
 * The floating add button for the notes list.
 *
 * It used to take an `align(Alignment.BottomEnd)` from the caller and pad only
 * `end`, which meant a single wrong measurement or a resolved-to-start alignment
 * left the whole button hanging off the left edge of the screen. The margin is
 * now symmetric (`horizontal`, not `end`) and the box has a floor on its size,
 * so the button stays on screen no matter how the parent resolves its
 * alignment — and it is a real tap target rather than a thin chip.
 */
@Composable
private fun NotesAddButton(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .appBorder(1.dp, BonyColors.AccentDim)
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+",
            style = BonyType.button.copy(color = BonyColors.Accent),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

/** The floating + popup — three actions in the same corner. */
@Composable
private fun FabMenuOverlay(
    onDismiss: () -> Unit,
    onNewNote: () -> Unit,
    onNewChecklist: () -> Unit,
    onNewFolder: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BonyColors.Bg.copy(alpha = 0.6f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .appBorder(1.dp, BonyColors.RuleStrong)
                .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
                .clickable(enabled = false) {}
                .padding(vertical = 6.dp),
        ) {
            FabMenuAction("+ new note", onNewNote)
            FabMenuAction("+ new checklist", onNewChecklist)
            FabMenuAction("+ new folder", onNewFolder)
        }
    }
}

@Composable
private fun FabMenuAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = BonyType.body.copy(color = BonyColors.Text),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

/** Simple name entry dialog (new/rename folder). */
@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BonyColors.Bg.copy(alpha = 0.85f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp)
                .appBorder(1.dp, BonyColors.RuleStrong)
                .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
                .clickable(enabled = false) {}
                .padding(16.dp),
        ) {
            Text(text = title, style = BonyType.body.copy(color = BonyColors.Text))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = BonyType.body.copy(color = BonyColors.Text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "cancel",
                    style = BonyType.tag.copy(color = BonyColors.TextMute),
                    modifier = Modifier.clickable(onClick = onDismiss).padding(10.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = confirmLabel,
                    style = BonyType.tag.copy(
                        color = if (name.isNotBlank()) BonyColors.Accent else BonyColors.TextMute,
                    ),
                    modifier = Modifier
                        .appBorder(1.dp, if (name.isNotBlank()) BonyColors.AccentDim else BonyColors.Rule)
                        .clickable(enabled = name.isNotBlank()) { onConfirm(name) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Folder header row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    folder: NoteFolderUi,
    count: Int,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onToggle, onLongClick = onLongClick)
            .background(BonyColors.SurfaceAlt)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (folder.pinned) {
            Icon(
                imageVector = Icons.Outlined.PushPin,
                contentDescription = "pinned folder",
                tint = BonyColors.Accent,
                modifier = Modifier.height(14.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = folder.name,
            style = BonyType.body.copy(color = BonyColors.Accent),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$count",
            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
        )
    }
}

/** A note/checklist row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(
    note: NoteUi,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    indented: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = if (indented) 26.dp else 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (note.pinned) {
            Icon(
                imageVector = Icons.Outlined.PushPin,
                contentDescription = "pinned",
                tint = BonyColors.Accent,
                modifier = Modifier.height(14.dp),
            )
            Spacer(Modifier.width(8.dp))
        } else {
            Text(
                text = if (note.kind == NoteKind.NOTE) "✎" else "☑",
                style = BonyType.meta.copy(color = BonyColors.TextMute),
            )
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            val checklist = note.checklist()
            val title = note.displayTitle()
            LinkSegmentedText(
                text = title,
                style = BonyType.body.copy(color = BonyColors.Text),
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            val subtitle = when {
                note.kind == NoteKind.CHECKLIST && checklist != null ->
                    "${checklist.doneCount}/${checklist.items.size} done · ${note.updatedAt.formatNoteDate()}"
                else -> note.updatedAt.formatNoteDate()
            }
            Text(
                text = subtitle,
                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NoteActionsOverlay(
    note: NoteUi,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onPublish: () -> Unit,
    onPinToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onAddToFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    PopupOverlay(onDismiss = onDismiss) {
        Text(
            text = (if (note.kind == NoteKind.NOTE) "note" else "checklist") +
                if (note.pinned) " · pinned" else "",
            style = BonyType.caption.copy(color = BonyColors.TextMute),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        PopupAction("copy") { onCopy() }
        PopupAction("share outside of app") { onShare() }
        PopupAction("publish type 1") { onPublish() }
        PopupAction("add to folder →") { onAddToFolder() }
        PopupAction(if (note.pinned) "unpin" else "pin") { onPinToggle() }
        PopupAction("move up") { onMoveUp() }
        PopupAction("move down") { onMoveDown() }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))
        PopupAction("delete", destructive = true) { onDelete() }
    }
}

/** Long-press popup for a folder. */
@Composable
private fun FolderActionsOverlay(
    folder: NoteFolderUi,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onPinToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    PopupOverlay(onDismiss = onDismiss) {
        Text(
            text = "folder" + if (folder.pinned) " · pinned" else "",
            style = BonyType.caption.copy(color = BonyColors.TextMute),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        PopupAction("rename") { onRename() }
        PopupAction(if (folder.pinned) "unpin" else "pin") { onPinToggle() }
        PopupAction("move up") { onMoveUp() }
        PopupAction("move down") { onMoveDown() }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))
        PopupAction("delete folder (keeps notes)", destructive = true) { onDelete() }
    }
}

/** Folder chooser — assign a note/checklist to a folder or un-file it. */
@Composable
private fun FolderChooserOverlay(
    folders: List<NoteFolderUi>,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    PopupOverlay(onDismiss = onDismiss) {
        Text(
            text = "move to folder",
            style = BonyType.caption.copy(color = BonyColors.TextMute),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        PopupAction("(no folder)") { onPick(null) }
        folders.forEach { folder ->
            PopupAction(folder.name) { onPick(folder.id) }
        }
    }
}

@Composable
private fun PopupOverlay(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BonyColors.Bg.copy(alpha = 0.75f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .appBorder(1.dp, BonyColors.RuleStrong)
                .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
                .clickable(enabled = false) {}
                .padding(vertical = 6.dp),
            content = content,
        )
    }
}

@Composable
private fun PopupAction(label: String, destructive: Boolean = false, onClick: () -> Unit) {
    Text(
        text = label,
        style = BonyType.body.copy(
            color = if (destructive) BonyColors.Danger else BonyColors.Text,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("note", text))
    }
}

private fun Long.formatNoteDate(): String =
    Instant.ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d · HH:mm"))
