package social.tbone.ui.settings

import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchIvyRoom
import social.tbone.ui.theme.appBorder
import social.tbone.settings.search.SettingsGroup
import social.tbone.ui.settings.search.SettingsAnchor
import social.tbone.ui.settings.search.searchRowHighlight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import social.tbone.settings.AppSettings
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton

/**
 * Blossom media upload settings:
 *  - enable/disable the default servers (nostr.download, blossom.data.haus,
 *    blossom.ditto.pub) and remove custom ones,
 *  - add your own Blossom server,
 *  - set any one server as the DEFAULT (used when none is chosen on the
 *    compose screen),
 *  - toggle compression of image/video uploads.
 * When no server is picked on the compose screen and no default is set, a
 * random server from the enabled pool is used.
 */
@Composable
fun BlossomSettingsScreen(
    onBack: () -> Unit,
    initialSearch: String = "",
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val jumpAnchor = remember(initialSearch) {
        if (initialSearch.isBlank()) null
        else social.tbone.settings.search.SettingsSearch.search(initialSearch).firstOrNull { it.entry.group == SettingsGroup.BLOSSOM }?.entry?.anchor
    }
    val servers by viewModel.blossomServers.collectAsStateWithLifecycle()
    val defaultServer by viewModel.blossomDefaultServer.collectAsStateWithLifecycle()
    val compress by viewModel.blossomCompress.collectAsStateWithLifecycle()
    val audioCompress by viewModel.blossomAudioCompress.collectAsStateWithLifecycle()
    val imageFormat by viewModel.blossomImageFormat.collectAsStateWithLifecycle()
    val videoProfile by viewModel.blossomVideoProfile.collectAsStateWithLifecycle()
    val syncState by viewModel.blossomSyncState.collectAsStateWithLifecycle()
    val beaverMode by viewModel.blossomBeaverMode.collectAsStateWithLifecycle()
    var customInput by remember { mutableStateOf("") }
    var syncChoiceOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg))
            .statusBarsPadding(),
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
            Text("blossom uploads", style = BonyType.body.copy(color = BonyColors.Text))
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

        androidx.compose.runtime.CompositionLocalProvider(
            social.tbone.ui.settings.search.LocalSettingsScreenSearch provides null,
            social.tbone.ui.settings.search.LocalSettingsJumpAnchor provides jumpAnchor,
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = "media (images & video) is uploaded to these Blossom servers. Pick one on the compose screen, or leave it random.",
                style = BonyType.metaDim.copy(color = BonyColors.TextMute),
            )
            Spacer(Modifier.height(12.dp))
            // Sync now asks merge-vs-replace instead of silently merging, because
            // replacing is the only way to drop servers you no longer publish.
        SettingsAnchor("blossom_sync_list") {
            Box(
                modifier = searchRowHighlight(Modifier
                    .appBorder(1.dp, if (syncState.syncing) BonyColors.Rule else BonyColors.AccentDim)
                    .clickable(enabled = !syncState.syncing) { syncChoiceOpen = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp), "blossom_sync_list"),
            ) {
                Text(
                    text = if (syncState.syncing) "SYNCING PUBLISHED LIST…" else "SYNC FROM PUBLISHED LIST",
                    style = BonyType.tag.copy(color = if (syncState.syncing) BonyColors.TextMute else BonyColors.Accent),
                )
            }
        }
            syncState.message?.let { message ->
                Text(
                    text = message,
                    style = BonyType.meta.copy(
                        color = if (syncState.isError) BonyColors.Danger else BonyColors.TextMute,
                    ),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(Modifier.height(16.dp))

            // ── Beaver Mode ───────────────────────────────────────────────────
        SettingsAnchor("blossom_beaver") {
            Row(
                modifier = searchRowHighlight(Modifier.fillMaxWidth(), "blossom_beaver"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Beaver Mode", style = BonyType.body.copy(color = BonyColors.Text))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "ignores the server list above and re-reads your published Blossom list every time you upload a file. " +
                            "Servers stay in sync with whatever your account publishes — including changes made in another client — " +
                            "at the cost of one extra relay lookup per upload. If the published list can't be read, the list above is used.",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                }
                Spacer(Modifier.width(12.dp))
                BonyToggle(
                    checked = beaverMode,
                    enabled = true,
                    onCheckedChange = { viewModel.setBlossomBeaverMode(it) },
                )
            }
        }

            Spacer(Modifier.height(12.dp))

            servers.sorted().forEach { server ->
                val isDefault = server == defaultServer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appBorder(1.dp, BonyColors.Rule)
                        .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = server,
                            style = BonyType.meta.copy(color = BonyColors.Text),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isDefault) "★ default" else "set default",
                            style = BonyType.tag.copy(
                                color = if (isDefault) BonyColors.Accent else BonyColors.TextMute,
                            ),
                            modifier = Modifier
                                .appBorder(1.dp, if (isDefault) BonyColors.AccentDim else BonyColors.Rule)
                                .clickable { viewModel.setBlossomDefaultServer(if (isDefault) null else server) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val enabled = server in servers
                        Text(
                            text = if (server in AppSettings.BLOSSOM_DEFAULTS) "default server" else "custom server",
                            style = BonyType.caption.copy(color = BonyColors.TextMute),
                            modifier = Modifier.weight(1f),
                        )
                        // Every server — including the built-in defaults — can now be
                        // turned off or removed outright. Previously the defaults had
                        // no controls at all and could never be removed.
                        Text(
                            text = if (enabled) "disable" else "enable",
                            style = BonyType.tag.copy(
                                color = if (enabled) BonyColors.TextMute else BonyColors.Accent,
                            ),
                            modifier = Modifier
                                .appBorder(1.dp, if (enabled) BonyColors.Rule else BonyColors.AccentDim)
                                .clickable { viewModel.setBlossomServerEnabled(server, !enabled) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "remove",
                            style = BonyType.tag.copy(color = BonyColors.Danger),
                            modifier = Modifier
                                .appBorder(1.dp, BonyColors.Danger)
                                .clickable { viewModel.removeBlossomServer(server) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(4.dp))

            // ── Add custom server ─────────────────────────────────────────────
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    placeholder = { Text("https://your-blossom.server", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
                    singleLine = true,
                    textStyle = BonyType.body.copy(color = BonyColors.Text),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ADD",
                    style = BonyType.tag.copy(
                        color = if (customInput.isNotBlank()) BonyColors.Accent else BonyColors.TextMute,
                    ),
                    modifier = Modifier
                        .appBorder(1.dp, if (customInput.isNotBlank()) BonyColors.AccentDim else BonyColors.Rule)
                        .clickable(enabled = customInput.isNotBlank()) {
                            viewModel.addBlossomServer(customInput)
                            customInput = ""
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── Compression toggle ────────────────────────────────────────────
        SettingsAnchor("blossom_compress_images") {
            Row(
                modifier = searchRowHighlight(Modifier.fillMaxWidth(), "blossom_compress_images"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("compress uploads", style = BonyType.meta.copy(color = BonyColors.Text))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Supported JPEG, PNG, WebP, and GIF images are cleaned before upload; animation is retained only when its container and orientation can be safely scrubbed (maximum 2048 px per side). Static images are re-encoded and capped at 2048 px, even when compression is off, orientation is baked into pixels, but downscaling, encoding quality, or color rendering may shift appearance. Video/audio cleanup is format-specific and does not guarantee every proprietary field is removed. Unsupported or malformed images are refused; this does not remove identifying content visible in the pixels.",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp, 22.dp)
                        .background(if (compress) BonyColors.AccentBg else BonyColors.Bg)
                        .appBorder(1.dp, if (compress) BonyColors.Accent else BonyColors.RuleStrong)
                        .clickable { viewModel.setBlossomCompress(!compress) }
                        .padding(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .align(if (compress) Alignment.CenterEnd else Alignment.CenterStart)
                            .background(if (compress) BonyColors.Accent else BonyColors.TextMute),
                    )
                }
            }
        }

            SettingsAnchor("blossom_image_format") {
                Column(modifier = searchRowHighlight(Modifier.fillMaxWidth(), "blossom_image_format")) {
                    Text("image upload format", style = BonyType.meta.copy(color = BonyColors.Text))
                    Spacer(Modifier.height(3.dp))
                    Text("JPEG remains the default for compatibility. WebP is an optional lossy encoding; output size and visual quality depend on the image.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("jpeg" to "JPEG", "webp" to "WebP").forEach { (value, label) ->
                            Text(label, modifier = Modifier.clickable { viewModel.setBlossomImageFormat(value) }
                                .background(if (imageFormat == value) BonyColors.AccentBg else BonyColors.Bg)
                                .appBorder(1.dp, if (imageFormat == value) BonyColors.Accent else BonyColors.RuleStrong)
                                .padding(horizontal = 10.dp, vertical = 5.dp), style = BonyType.meta.copy(color = BonyColors.Text))
                        }
                    }
                }
            }

            SettingsAnchor("blossom_video_profile") {
                Column(modifier = searchRowHighlight(Modifier.fillMaxWidth(), "blossom_video_profile")) {
                    Text("video upload profile", style = BonyType.meta.copy(color = BonyColors.Text))
                    Spacer(Modifier.height(3.dp))
                    Text("Smallest is selected by default: videos are prepared up to 360p, Balanced up to 480p, or Higher quality up to 720p. Clips already below the chosen cap are not enlarged. Re-encoding can reduce detail; actual size and quality vary by device. The setting is a target, not a guarantee.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("smallest" to "Smallest · 360p", "balanced" to "Balanced · 480p", "higher_quality" to "Higher quality · 720p").forEach { (value, label) ->
                            Text(label, modifier = Modifier.clickable { viewModel.setBlossomVideoProfile(value) }
                                .background(if (videoProfile == value) BonyColors.AccentBg else BonyColors.Bg)
                                .appBorder(1.dp, if (videoProfile == value) BonyColors.Accent else BonyColors.RuleStrong)
                                .padding(horizontal = 10.dp, vertical = 5.dp), style = BonyType.meta.copy(color = BonyColors.Text))
                        }
                    }
                }
            }

            // Audio compression is separate and opt-in; normal audio uploads
            // still attempt known-tag cleanup unless preserve-original is chosen.
        SettingsAnchor("blossom_compress_audio") {
            Row(
                modifier = searchRowHighlight(Modifier.fillMaxWidth(), "blossom_compress_audio"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("compress audio uploads", style = BonyType.meta.copy(color = BonyColors.Text))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "known standard tags are removed for supported MP3, FLAC, WAV, and MP4-family audio containers; other formats are refused unless you explicitly choose preserve-original. This is not a guarantee against every vendor-specific field. Preserve-original copies source bytes and tags unchanged.",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp, 22.dp)
                        .background(if (audioCompress) BonyColors.AccentBg else BonyColors.Bg)
                        .appBorder(1.dp, if (audioCompress) BonyColors.Accent else BonyColors.RuleStrong)
                        .clickable { viewModel.setBlossomAudioCompress(!audioCompress) }
                        .padding(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .align(if (audioCompress) Alignment.CenterEnd else Alignment.CenterStart)
                            .background(if (audioCompress) BonyColors.Accent else BonyColors.TextMute),
                    )
                }
            }
        }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "when no server is chosen on the compose screen and no default is set, a random enabled server is picked for each upload.",
                style = BonyType.caption.copy(color = BonyColors.TextMute),
            )
        }
        }
    }

    if (syncChoiceOpen) {
        AlertDialog(
            onDismissRequest = { syncChoiceOpen = false },
            containerColor = BonyColors.Surface,
            title = { Text("Sync published Blossom list", style = BonyType.body.copy(color = BonyColors.Text)) },
            text = {
                Text(
                    "MERGE adds the servers from your published list and keeps the ones you have here.\n\n" +
                        "REPLACE makes your list exactly what you publish — servers that are only on this device, including the built-in defaults, are removed.",
                    style = BonyType.meta.copy(color = BonyColors.TextDim),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    syncChoiceOpen = false
                    viewModel.syncBlossomServers(replace = false)
                }) { Text("MERGE", style = BonyType.button.copy(color = BonyColors.Accent)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        syncChoiceOpen = false
                        viewModel.syncBlossomServers(replace = true)
                    }) { Text("REPLACE", style = BonyType.button.copy(color = BonyColors.Danger)) }
                    TextButton(onClick = { syncChoiceOpen = false }) {
                        Text("CANCEL", style = BonyType.button.copy(color = BonyColors.TextMute))
                    }
                }
            },
        )
    }
}
