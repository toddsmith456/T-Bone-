package social.tbone.ui.onboarding

import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchIvyRoom
import social.tbone.ui.meadowmark.MeadowmarkAwareSnackbarHost

import social.tbone.ui.theme.appBorder
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import dev.youniversal.theme.YouniversalButton
import dev.youniversal.theme.YouniversalOutlinedButton
import dev.youniversal.theme.YouniversalTheme
import social.tbone.ui.theme.appCornerShape
import social.tbone.updates.AmberInstallState

@Composable
fun OnboardingScreen(
    onAccountAdded: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val torEnabled by viewModel.torEnabled.collectAsStateWithLifecycle()
    val transportBusy by viewModel.transportBusy.collectAsStateWithLifecycle()
    val settingsReady by viewModel.settingsReady.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val amberInstallState by viewModel.amberInstallState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(uiState.success) { if (uiState.success) onAccountAdded() }
    LaunchedEffect(uiState.error) {
        uiState.error?.let { snackbarHostState.showSnackbar(it); viewModel.clearError() }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshAmberInstallState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = uiState.showNsecBunkerForm) { viewModel.hideNsecBunkerForm() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 32.dp),
        ) {
            var torExpanded by rememberSaveable { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().appBorder(1.dp, BonyColors.Rule).padding(12.dp)) {
                Row(Modifier.fillMaxWidth().clickable { torExpanded = !torExpanded }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tor / Orbot · ${if (torEnabled) "on" else "off"}", modifier = Modifier.weight(1f), style = BonyType.body.copy(color = BonyColors.Text))
                    Text(if (torExpanded) "−" else "+", style = BonyType.body.copy(color = BonyColors.Accent))
                }
                if (torExpanded) {
                Text("Enable before choosing an account method. Remote relays use Orbot only, with no direct fallback. If Orbot is unavailable, connections stay blocked. This applies app-wide, including existing accounts.", style = BonyType.meta.copy(color = BonyColors.TextMute))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (torEnabled) "Tor only" else "Direct connections", style = BonyType.meta.copy(color = BonyColors.Text), modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = torEnabled, enabled = settingsReady && !transportBusy && !uiState.isLoading, onCheckedChange = viewModel::setTorBeforeConnect)
                }
                Row {
                    Text("OPEN ORBOT", style = BonyType.tag.copy(color = BonyColors.Accent), modifier = Modifier.clickable {
                        val intent = context.packageManager.getLaunchIntentForPackage(social.tbone.settings.ORBOT_PACKAGE)
                        if (intent != null) runCatching { context.startActivity(intent) }
                        else social.tbone.settings.openOrbotInstallPage(context)
                    }.padding(8.dp))
                    Text("GET ORBOT", style = BonyType.tag.copy(color = BonyColors.Accent), modifier = Modifier.clickable { social.tbone.settings.openOrbotInstallPage(context) }.padding(8.dp))
                }
                Text("Orbot must be running with its proxy enabled. Opening a download page uses your browser's own network settings.", style = BonyType.meta.copy(color = BonyColors.TextMute))
            }
            }
            Spacer(Modifier.height(18.dp))
            if (!settingsReady || transportBusy) {
                CircularProgressIndicator(color = BonyColors.Accent)
                return@Column
            }
            if (uiState.showNsecBunkerForm) {
                NsecBunkerForm(
                    isLoading = uiState.isLoading,
                    onConnect = viewModel::addAccountWithNsecBunker,
                    onBack = viewModel::hideNsecBunkerForm,
                )
            } else if (uiState.isLoading) {
                AmberHandoffView()
            } else {
                MethodPicker(
                    amberInstallState = amberInstallState,
                    onAmberClick = { viewModel.addAccountWithAmber(context.packageName) },
                    onGetAmber = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/greenart7c3/Amber/releases"))
                        runCatching { context.startActivity(intent) }.onFailure {
                            android.widget.Toast.makeText(context, "No browser available. Visit github.com/greenart7c3/Amber/releases", android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                    onNsecBunkerClick = viewModel::showNsecBunkerForm,
                    onLocalKeyClick = viewModel::addLocalKeyAccount,
                )
            }
        }

        MeadowmarkAwareSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

// ── Method picker ─────────────────────────────────────────────────────────────

@Composable
private fun MethodPicker(
    amberInstallState: AmberInstallState,
    onAmberClick: () -> Unit,
    onGetAmber: () -> Unit,
    onNsecBunkerClick: () -> Unit,
    onLocalKeyClick: () -> Unit,
) {
    // Wordmark — no version tag
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("t-bone", style = BonyType.wordmark.copy(color = BonyColors.Text))
    }

    Spacer(Modifier.height(24.dp))

    // Manifesto block
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appBorder(1.dp, BonyColors.Rule)
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
            .padding(14.dp),
    ) {
        Text("> sign in", style = BonyType.body.copy(color = BonyColors.TextDim))
        Text(
            "your private key never touches this app.",
            style = BonyType.body.copy(color = BonyColors.TextDim),
        )
        Text(
            "pick how you want to sign events.",
            style = BonyType.body.copy(color = BonyColors.TextDim),
        )
    }

    Spacer(Modifier.height(16.dp))

    // The privacy promise is deliberately above the account-method choices.
    // Five taps reveal the local-key fallback without presenting it as a default.
    var privacyStatementTaps by rememberSaveable { mutableStateOf(0) }
    Text(
        text = "no analytics · no google · no tracking",
        style = BonyType.caption.copy(color = BonyColors.TextMute),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { privacyStatementTaps = (privacyStatementTaps + 1).coerceAtMost(5) }
            .padding(vertical = 8.dp),
    )

    Spacer(Modifier.height(16.dp))

    // Amber — recommended
    SignerCard(
        name = "Amber",
        nipTag = "NIP-55",
        description = "Amber is a simple Signing app to keep your Nsec safe. It is recommended to always use it.",
        keyFooter = "key never leaves signer",
        keyFooterDanger = false,
        recommended = true,
        onClick = onAmberClick,
    )

    if (!amberInstallState.isInstalled) {
        Spacer(Modifier.height(8.dp))
        BonyButton(
            label = "GET AMBER",
            primary = true,
            onClick = onGetAmber,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Opens Amber's official GitHub releases in your browser. Download and install Amber there, then return here.",
            style = BonyType.caption.copy(color = BonyColors.TextMute),
        )
    }

    Spacer(Modifier.height(10.dp))

    SignerCard(
        name = "nsecBunker",
        nipTag = "NIP-46",
        description = "Connects to a remote bunker over a Nostr relay. Key stays on the bunker.",
        keyFooter = "key never leaves signer",
        keyFooterDanger = false,
        recommended = false,
        onClick = onNsecBunkerClick,
    )

    if (privacyStatementTaps >= 5) {
        Spacer(Modifier.height(10.dp))

        SignerCard(
            name = "Local key",
            nipTag = "NIP-06",
            description = "Generates and stores a key in Android Keystore. Last resort — use a signer app.",
            keyFooter = "! key stored on device",
            keyFooterDanger = true,
            recommended = false,
            onClick = onLocalKeyClick,
        )
    }

    Spacer(Modifier.height(32.dp))
}

@Composable
private fun SignerCard(
    name: String,
    nipTag: String,
    description: String,
    keyFooter: String,
    keyFooterDanger: Boolean,
    recommended: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .appBorder(1.dp, if (recommended) BonyColors.Accent else BonyColors.Rule)
            .background(if (recommended) BonyColors.AccentBg else BonyColors.Surface)
            .clickable { onClick() },
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = BonyType.body.copy(color = BonyColors.Text), modifier = Modifier.weight(1f))
                BonyTag(nipTag, color = BonyColors.TextMute)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .height(1.dp)
                    .background(BonyColors.Rule),
            )

            Text(description, style = BonyType.bodyDim.copy(color = BonyColors.TextDim))

            Spacer(Modifier.height(8.dp))

            Text(
                text = keyFooter,
                style = BonyType.meta.copy(
                    color = if (keyFooterDanger) BonyColors.Warn else BonyColors.TextMute,
                ),
            )
        }

        // RECOMMENDED corner ribbon
        if (recommended) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(BonyColors.Accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text("RECOMMENDED", style = BonyType.tag.copy(color = BonyColors.Bg))
            }
        }
    }
}

// ── Amber handoff view ────────────────────────────────────────────────────────

@Composable
private fun AmberHandoffView() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
        Text("← amber.handoff", style = BonyType.body.copy(color = BonyColors.Text))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .appBorder(1.dp, BonyColors.Accent)
            .background(BonyColors.AccentBg)
            .padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(14.dp)
                        .background(BonyColors.Accent),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "AWAITING SIGNER",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                "Approve the public-key request in Amber.",
                style = BonyType.body.copy(color = BonyColors.TextDim),
            )

            Spacer(Modifier.height(12.dp))

            // Progress bar (12 segments: 7 filled, 5 empty)
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                repeat(12) { i ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(if (i < 7) BonyColors.Accent else BonyColors.Rule),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Text("> requested: get_public_key", style = BonyType.meta.copy(color = BonyColors.TextMute))
            Text("> permissions: sign_event, nip04, nip44", style = BonyType.meta.copy(color = BonyColors.TextMute))
            Text("> timeout: 30s", style = BonyType.meta.copy(color = BonyColors.TextMute))
        }
    }

    Spacer(Modifier.height(12.dp))

    CircularProgressIndicator(
        modifier = Modifier.size(24.dp),
        color = BonyColors.Accent,
        strokeWidth = 1.dp,
    )
}

// ── nsecBunker form ────────────────────────────────────────────────────────────

@Composable
private fun NsecBunkerForm(
    isLoading: Boolean,
    onConnect: (String) -> Unit,
    onBack: () -> Unit,
) {
    var bunkerUrl by rememberSaveable { mutableStateOf("") }

    Row(
        modifier = Modifier.padding(bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "←",
            style = BonyType.body.copy(color = BonyColors.TextMute),
            modifier = Modifier.clickable { onBack() },
        )
        Spacer(Modifier.width(8.dp))
        Text("nsecBunker", style = BonyType.title.copy(color = BonyColors.Text))
    }

    Text(
        "Paste the bunker:// URI from your bunker app.",
        style = BonyType.body.copy(color = BonyColors.TextDim),
    )

    Spacer(Modifier.height(20.dp))

    if (isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            color = BonyColors.Accent,
            strokeWidth = 1.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text("connecting to bunker…", style = BonyType.meta.copy(color = BonyColors.TextMute))
    } else {
        OutlinedTextField(
            value = bunkerUrl,
            onValueChange = { bunkerUrl = it },
            label = { Text("bunker:// URL", style = BonyType.meta) },
            placeholder = { Text("bunker://pubkey?relay=wss://…", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (bunkerUrl.isNotBlank()) onConnect(bunkerUrl) }),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BonyColors.Accent,
                unfocusedBorderColor = BonyColors.Rule,
                focusedTextColor = BonyColors.Text,
                unfocusedTextColor = BonyColors.Text,
                cursorColor = BonyColors.Accent,
            ),
            textStyle = BonyType.body,
        )

        Spacer(Modifier.height(12.dp))

        BonyButton(
            label = "CONNECT",
            primary = true,
            enabled = bunkerUrl.isNotBlank(),
            onClick = { onConnect(bunkerUrl) },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        BonyButton(
            label = "BACK",
            primary = false,
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ── Shared UI atoms ───────────────────────────────────────────────────────────

@Composable
fun BonyTag(label: String, color: androidx.compose.ui.graphics.Color) {
    val shape = appCornerShape()
    Box(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, color.copy(alpha = 0.4f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(label, style = BonyType.tag.copy(color = color))
    }
}

@Composable
fun BonyButton(
    label: String,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Compact sizing for dense rows (e.g. the profile action buttons). Defaults
    // are the standard button metrics, so existing call sites are unchanged.
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    minHeight: Dp = 0.dp,
    shape: Shape = appCornerShape(),
) {
    val fg = if (primary) BonyColors.Bg else BonyColors.Text
    val disabledAlpha = if (enabled) 1f else 0.4f

    // The Youniversal *text* overloads do not expose contentPadding, so the kit
    // path has to use the slot overloads to honour the compact size. Both paths
    // therefore render the same label node.
    val labelContent: @Composable () -> Unit = {
        Text(
            text = label,
            style = BonyType.button.copy(color = fg.copy(alpha = disabledAlpha)),
        )
    }

    if (YouniversalTheme.enabled) {
        // Kit swap: modern filled/outlined buttons under Youniversal; classic
        // keeps the bordered box. Same parameters, so no call site changes.
        val sized = modifier.heightIn(min = minHeight)
        if (primary) {
            YouniversalButton(
                onClick = onClick,
                modifier = sized,
                enabled = enabled,
                shape = shape,
                contentPadding = contentPadding,
                content = { labelContent() },
            )
        } else {
            YouniversalOutlinedButton(
                onClick = onClick,
                modifier = sized,
                enabled = enabled,
                shape = shape,
                contentPadding = contentPadding,
                content = { labelContent() },
            )
        }
        return
    }

    val bg = if (primary) BonyColors.Accent else BonyColors.Bg
    val borderColor = if (primary) BonyColors.Accent else BonyColors.Rule

    Box(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(shape)
            .border(1.dp, borderColor.copy(alpha = disabledAlpha), shape)
            .background(bg.copy(alpha = disabledAlpha), shape)
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        labelContent()
    }
}
