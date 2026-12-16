package social.tbone.ui.profile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import social.tbone.profile.ProfileDraft
import social.tbone.ui.components.BonyTextField
import social.tbone.ui.media.ImageViewer
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import social.tbone.ui.theme.appBorder
import dev.meadowmark.theme.Meadowmark
import social.tbone.ui.meadowmark.MeadowmarkSocialViewport
import social.tbone.ui.meadowmark.meadowmarkSocialBackground

@Composable
fun ProfileEditScreen(onBack: () -> Unit, viewModel: ProfileEditViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var discard by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<String?>(null) }
    val leave = { if (!state.busy) { if (state.dirty) discard = true else onBack() } }
    BackHandler { leave() }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { viewModel.setImage(it, false) } }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { viewModel.setImage(it, true) } }
    MeadowmarkSocialViewport(modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(meadowmarkSocialBackground(BonyColors.Bg)).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            EditAction("←", !state.busy, leave)
            Text("edit profile", style = BonyType.body.copy(color = BonyColors.Text), modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            EditAction(if (state.saving) "SAVING…" else "SAVE", !state.busy && state.dirty, viewModel::save)
        }
        if (state.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BonyColors.Accent)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("changes are staged until Save. uploads go to Blossom; your profile is signed and published only after Save.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
            state.error?.let {
                Text(it, style = BonyType.meta.copy(color = BonyColors.Danger))
                if (!state.dirty && !state.busy) EditAction("RELOAD PROFILE", true, viewModel::reload)
            }
            if (state.done) Text("profile saved — confirmed by a relay", style = BonyType.meta.copy(color = BonyColors.Accent))
            if (state.owner != null && !state.loading) {
                val draft = state.draft
                ProfileEditField("username / name", draft.name, !state.busy) { value -> viewModel.edit { it.copy(name = value) } }
                ProfileEditField("display name", draft.displayName, !state.busy) { value -> viewModel.edit { it.copy(displayName = value) } }
                ProfileEditField("bio", draft.about, !state.busy, singleLine = false) { value -> viewModel.edit { it.copy(about = value) } }
                ProfileEditField("primary NIP-05 · name@domain", draft.nip05, !state.busy) { value -> viewModel.edit { it.copy(nip05 = value) } }
                ProfileEditField("second NIP-05 (optional)", draft.secondNip05, !state.busy) { value -> viewModel.edit { it.copy(secondNip05 = value) } }
                Text("the primary uses standard nip05. the extra address uses nip05s; other clients may only show the primary. entering an address does not register or verify it.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
                ProfileEditField("Lightning address · lud16", draft.lud16, !state.busy) { value -> viewModel.edit { it.copy(lud16 = value) } }
                ProfileEditField("LNURL · lud06 (optional)", draft.lud06, !state.busy) { value -> viewModel.edit { it.copy(lud06 = value) } }
                ProfileEditField("website", draft.website, !state.busy) { value -> viewModel.edit { it.copy(website = value) } }
                Text("profile picture", style = BonyType.caption.copy(color = BonyColors.Accent))
                if (draft.picture.isNotBlank()) AsyncImage(model = draft.picture, contentDescription = "view profile picture", contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp).appBorder(1.dp, BonyColors.Rule).clickable { viewer = draft.picture })
                ProfileEditField("picture URL (clear to remove)", draft.picture, !state.busy) { value -> viewModel.edit { it.copy(picture = value) } }
                EditAction(if (state.uploading) "UPLOADING…" else "UPLOAD PICTURE", !state.busy) { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                Text("banner", style = BonyType.caption.copy(color = BonyColors.Accent))
                if (draft.banner.isNotBlank()) AsyncImage(model = draft.banner, contentDescription = "view banner", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(120.dp).appBorder(1.dp, BonyColors.Rule).clickable { viewer = draft.banner })
                ProfileEditField("banner URL (clear to remove)", draft.banner, !state.busy) { value -> viewModel.edit { it.copy(banner = value) } }
                EditAction("UPLOAD BANNER", !state.busy) { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                Text("static images are re-encoded without source EXIF and compressed to the 800 KB upload cap. compatible GIFs retain their animation.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (discard) AlertDialog(
        onDismissRequest = { discard = false }, containerColor = BonyColors.Surface,
        title = { Text("discard profile changes?", style = BonyType.body.copy(color = BonyColors.Text)) },
        text = { Text("your profile has not been published. uploaded files may already exist on Blossom.", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
        confirmButton = { EditAction("DISCARD", true) { discard = false; onBack() } },
        dismissButton = { EditAction("KEEP EDITING", true) { discard = false } },
    )
    viewer?.let { url -> Dialog(onDismissRequest = { viewer = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) { ImageViewer(url, { viewer = null }, authorPubkey = state.owner) } }
    }
}

@Composable
private fun ProfileEditField(label: String, value: String, enabled: Boolean, singleLine: Boolean = true, onChange: (String) -> Unit) {
    BonyTextField(
        value, onChange, label,
        Modifier.fillMaxWidth().then(
            if (Meadowmark.active) Modifier.appBorder(1.dp, Meadowmark.colors.rule).background(Meadowmark.colors.surface.copy(alpha = 0.84f)) else Modifier,
        ),
        singleLine = singleLine, enabled = enabled,
    )
}

@Composable
private fun EditAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(label, style = BonyType.tag.copy(color = if (enabled) BonyColors.Accent else BonyColors.TextMute), modifier = Modifier.appBorder(1.dp, if (enabled) BonyColors.AccentDim else BonyColors.Rule).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp))
}
