package social.tbone.ui.settings

import dev.meadowmark.material.birchIvyPlaque
import dev.meadowmark.material.birchIvyRoom
import social.tbone.ui.theme.appBorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import social.tbone.settings.search.SettingsGroup
import social.tbone.settings.search.SettingsSearch as SettingsSearchIndex
import social.tbone.ui.settings.search.LocalSettingsJumpAnchor
import social.tbone.ui.settings.search.LocalSettingsScreenSearch
import social.tbone.ui.settings.search.SettingsAnchor
import social.tbone.ui.settings.search.SettingsSectionAnchor
import social.tbone.ui.settings.search.searchRowHighlight
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import social.tbone.ai.AiFilterConfig
import social.tbone.ai.AiModelCatalog
import social.tbone.ai.AiModelId
import social.tbone.ai.AiModelSpec
import social.tbone.ai.AiScanMode
import social.tbone.ai.AiSensitivity
import social.tbone.ai.ModelInstallState
import social.tbone.ui.lock.PinKeypad
import social.tbone.settings.FilterWord
import social.tbone.settings.NsfwMode
import social.tbone.settings.WordMatchMode
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType

/**
 * Content filters:
 *  - Hide NSFW (notes with a NIP-36 "content-warning" tag).
 *  - Bleep words (replaced with ****).
 *  - Hide words (notes containing them disappear entirely).
 *
 * A parental PIN can lock these settings: when set, the screen opens locked
 * and every control stays behind the pin until the correct 4-digit pin is
 * entered (session unlock). A parent configures filters, sets the pin, and a
 * child can't change them.
 */
@Composable
fun ContentFiltersScreen(
    onBack: () -> Unit,
    onScreenTime: () -> Unit = {},
    initialSearch: String = "",
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    // This screen is the gate of the Content Filters folder: leaving it
    // (popping it off the back stack) relocks the whole folder.
    LaunchedEffect(Unit) { viewModel.markAsParentalGate() }
    val screenTimeOn by viewModel.screenTimeEnabled.collectAsStateWithLifecycle()
    val screenTimeMinutes by viewModel.screenTimeMinutes.collectAsStateWithLifecycle()
    val nsfwMode by viewModel.nsfwMode.collectAsStateWithLifecycle()
    val bleepWords by viewModel.bleepWords.collectAsStateWithLifecycle()
    val hideWords by viewModel.hideWords.collectAsStateWithLifecycle()
    val advanced by viewModel.advancedFilters.collectAsStateWithLifecycle()
    val lookalikeOn by viewModel.lookalikeFilterOn.collectAsStateWithLifecycle()
    val templateOn by viewModel.templateFilterOn.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiFilterConfig.collectAsStateWithLifecycle()
    val aiModelStates by viewModel.aiModelStates.collectAsStateWithLifecycle()
    val aiHasInstalledModel by viewModel.aiHasInstalledModel.collectAsStateWithLifecycle()
    val aiStatusMessage by viewModel.aiStatusMessage.collectAsStateWithLifecycle()
    val parentalEnabled by viewModel.parentalPinEnabled.collectAsStateWithLifecycle()
    val filtersUnlocked by viewModel.filtersUnlocked.collectAsStateWithLifecycle()

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importAiModel(uri)
    }

    var showSetPin by remember { mutableStateOf(false) }

    // Locked: the whole screen is a pin entry — the filters themselves are
    // never composed, so a child can't even see (let alone change) them.
    if (parentalEnabled && !filtersUnlocked) {
        ParentalPinLock(onBack = onBack, viewModel = viewModel)
        return
    }

    // Flash only the row an incoming jump handed over — typing in this
    // screen's own field shows every matching row instead of one target.
    val jumpAnchor = remember(initialSearch) {
        if (initialSearch.isBlank()) null
        else SettingsSearchIndex.search(initialSearch)
            .firstOrNull { it.entry.group == SettingsGroup.CONTENT_FILTERS }?.entry?.anchor
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val jumpSection = remember(initialSearch) {
        SettingsSearchIndex.search(initialSearch).firstOrNull { it.entry.group == SettingsGroup.CONTENT_FILTERS }?.entry?.section
    }
    LaunchedEffect(jumpSection) {
        val index = social.tbone.settings.search.SettingsSections.forGroup(SettingsGroup.CONTENT_FILTERS)
            .indexOfFirst { it.id == jumpSection }
        if (index >= 0) listState.scrollToItem(index)
    }

    var bleepInput by remember { mutableStateOf("") }
    var bleepNewMode by remember { mutableStateOf(WordMatchMode.WHOLE_WORD) }
    var hideInput by remember { mutableStateOf("") }
    var hideNewMode by remember { mutableStateOf(WordMatchMode.WHOLE_WORD) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors) else Modifier.then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyRoom(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg)))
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
            Text("content filters", style = BonyType.body.copy(color = BonyColors.Text))
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

        if (showSetPin) {
            ParentalPinSetup(
                onCancel = { showSetPin = false },
                viewModel = viewModel,
            )
            return
        }

        CompositionLocalProvider(
            LocalSettingsScreenSearch provides null,
            LocalSettingsJumpAnchor provides jumpAnchor,
        ) {
        LazyColumn(state = listState, modifier = Modifier.weight(1f).imePadding().navigationBarsPadding()) {
            // ── Parental: screen time (lives inside the pin-locked folder so a
            // child can't turn the limit off without the parental pin) ──────
            item {
                SettingsSectionAnchor("cf_parental_controls") {
                FilterSection("parental controls") {
                SettingsAnchor("screen_time") {
                    Row(
                        modifier = searchRowHighlight(Modifier
                            .fillMaxWidth()
                            .clickable { onScreenTime() }
                            .padding(vertical = 4.dp), "screen_time"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("screen time", style = BonyType.body.copy(color = BonyColors.TextDim))
                            Text(
                                text = if (screenTimeOn) {
                                    "on · ${screenTimeMinutes / 60}h ${screenTimeMinutes % 60}m per day"
                                } else {
                                    "off"
                                },
                                style = BonyType.meta.copy(
                                    color = if (screenTimeOn) BonyColors.Accent else BonyColors.TextMute,
                                ),
                            )
                        }
                        Text("→", style = BonyType.body.copy(color = BonyColors.TextMute))
                    }
                }
                }
                }
            }

            // ── NSFW / content-warning handling ───────────────────────────
            item {
                SettingsSectionAnchor("cf_nsfw_warnings") {
                SettingsAnchor("nsfw_mode") {
                FilterSection("nsfw / content warnings") {
                    Text(
                        text = "what happens to notes labelled with a NIP-36 content-warning tag",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            NsfwMode.OFF to "off",
                            NsfwMode.COVER to "cover",
                            NsfwMode.HIDE to "hide",
                        ).forEach { (mode, label) ->
                            val active = nsfwMode == mode
                            Text(
                                text = if (active) "● $label" else "○ $label",
                                style = BonyType.meta.copy(
                                    color = if (active) BonyColors.Accent else BonyColors.TextMute,
                                ),
                                modifier = Modifier
                                    .appBorder(1.dp, if (active) BonyColors.AccentDim else BonyColors.Rule)
                                    .clickable { viewModel.setNsfwMode(mode) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when (nsfwMode) {
                            NsfwMode.OFF -> "labelled notes show like any other note"
                            NsfwMode.COVER -> "labelled notes stay in your timeline behind a tap-to-reveal cover, with the author's reason"
                            NsfwMode.HIDE -> "labelled notes are removed entirely"
                        },
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                }
                }
                }
            }

            // ── Offline AI NSFW media scanner (optional add-on models) ───────
            item {
                SettingsSectionAnchor("cf_ai_scanner") {
                OfflineAiScannerSection(
                    config = aiConfig,
                    modelStates = aiModelStates,
                    hasInstalledModel = aiHasInstalledModel,
                    statusMessage = aiStatusMessage,
                    parentalEnabled = parentalEnabled,
                    onSetMode = viewModel::setAiNsfwMode,
                    onSetSensitivity = viewModel::setAiSensitivity,
                    onSetScanMode = viewModel::setAiScanMode,
                    onSetScanAvatars = viewModel::setAiScanAvatars,
                    onSetScanBanners = viewModel::setAiScanBanners,
                    onSetExemptFollows = viewModel::setAiExemptFollows,
                    onSetRequirePin = viewModel::setAiRequirePinToReveal,
                    onDownloadModel = viewModel::downloadAiModel,
                    onCancelDownload = viewModel::cancelAiModelDownload,
                    onRemoveModel = viewModel::removeAiModel,
                    onImportLocal = { importModelLauncher.launch(arrayOf("*/*")) },
                    onClearCache = viewModel::clearAiScanCache,
                )
                }
            }

            // ── Bleep words ────────────────────────────────────────────────────
            item {
                SettingsSectionAnchor("cf_bleep_words") {
                SettingsAnchor("bleep_words") {
                FilterSection("bleep words") {
                    Text(
                        text = "these words are replaced with asterisks in notes (the note still shows). exact word = on its own only; anywhere = even inside other words",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = bleepInput,
                            onValueChange = { bleepInput = it },
                            placeholder = { Text("add word", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
                            singleLine = true,
                            textStyle = BonyType.body.copy(color = BonyColors.Text),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ADD",
                            style = BonyType.tag.copy(
                                color = if (bleepInput.isNotBlank()) BonyColors.Accent else BonyColors.TextMute,
                            ),
                            modifier = Modifier
                                .appBorder(1.dp, if (bleepInput.isNotBlank()) BonyColors.AccentDim else BonyColors.Rule)
                                .clickable(enabled = bleepInput.isNotBlank()) {
                                    viewModel.addBleepWord(bleepInput, bleepNewMode)
                                    bleepInput = ""
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    MatchModeSelector(bleepNewMode) { bleepNewMode = it }
                    if (bleepWords.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FilterWordChips(
                            words = bleepWords.toList().sortedBy { it.word },
                            onToggleMode = { viewModel.toggleBleepWordMode(it) },
                            onRemove = { viewModel.removeBleepWord(it) },
                        )
                    }
                }
                }
                }
            }

            // ── Hide words ─────────────────────────────────────────────────────
            item {
                SettingsSectionAnchor("cf_hide_words") {
                SettingsAnchor("hide_words") {
                FilterSection("hide words") {
                    Text(
                        text = "any note matching these words is hidden entirely. exact word = on its own only; anywhere = even inside other words (may hide innocent posts)",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = hideInput,
                            onValueChange = { hideInput = it },
                            placeholder = { Text("add word", style = BonyType.meta.copy(color = BonyColors.TextMute)) },
                            singleLine = true,
                            textStyle = BonyType.body.copy(color = BonyColors.Text),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ADD",
                            style = BonyType.tag.copy(
                                color = if (hideInput.isNotBlank()) BonyColors.Accent else BonyColors.TextMute,
                            ),
                            modifier = Modifier
                                .appBorder(1.dp, if (hideInput.isNotBlank()) BonyColors.AccentDim else BonyColors.Rule)
                                .clickable(enabled = hideInput.isNotBlank()) {
                                    viewModel.addHideWord(hideInput, hideNewMode)
                                    hideInput = ""
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    MatchModeSelector(hideNewMode) { hideNewMode = it }
                    if (hideWords.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FilterWordChips(
                            words = hideWords.toList().sortedBy { it.word },
                            onToggleMode = { viewModel.toggleHideWordMode(it) },
                            onRemove = { viewModel.removeHideWord(it) },
                        )
                    }
                }
                }
                }
            }

            // ── Spam signals (opt-in, default OFF) ─────────────────────────────
            item {
                SettingsSectionAnchor("cf_spam_signals") {
                SettingsAnchor("spam_signals") {
                FilterSection("spam signals") {
                    Text(
                        text = "automatic spam checks for authors outside your follows and your own account. off by default — notes they catch are hidden everywhere your content filters apply, and in threads they go in the expandable likely-spam drawer",
                        style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsAnchor("spam_lookalike") {
                            AiToggleRow(
                                title = "lookalike characters",
                                subtitle = "hide notes that mix alphabets inside a word (e.g. latin + cyrillic \"ReΑl-time\")",
                                checked = lookalikeOn,
                                onToggle = { viewModel.setLookalikeFilterOn(!lookalikeOn) },
                            )
                        }
                        SettingsAnchor("spam_template") {
                            AiToggleRow(
                                title = "same message from many accounts",
                                subtitle = "hide identical posts once 3+ different accounts outside your network send them",
                                checked = templateOn,
                                onToggle = { viewModel.setTemplateFilterOn(!templateOn) },
                            )
                        }
                    }
                }
                }
                }
            }

            // ── Parental pin ───────────────────────────────────────────────────
            item {
                SettingsSectionAnchor("cf_parental_pin") {
                SettingsAnchor("parental_pin") {
                FilterSection("parental pin") {
                    if (parentalEnabled) {
                        Text(
                            text = "these filter settings are locked behind a pin — a child can't change them",
                            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (filtersUnlocked) "pin: on · unlocked" else "pin: on · locked",
                                style = BonyType.meta.copy(
                                    color = if (filtersUnlocked) BonyColors.Accent else BonyColors.TextMute,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "LOCK",
                                style = BonyType.tag.copy(
                                    color = if (filtersUnlocked) BonyColors.Accent else BonyColors.TextMute,
                                ),
                                modifier = Modifier
                                    .appBorder(1.dp, BonyColors.Rule)
                                    .clickable(enabled = filtersUnlocked) { viewModel.relockFilters() }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "REMOVE",
                                style = BonyType.tag.copy(color = BonyColors.Danger),
                                modifier = Modifier
                                    .appBorder(1.dp, BonyColors.Danger)
                                    .clickable { viewModel.disableParentalPin() }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        Text(
                            text = "not set — filters are freely editable. Set a pin to lock them.",
                            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "SET PIN",
                            style = BonyType.tag.copy(color = BonyColors.Accent),
                            modifier = Modifier
                                .appBorder(1.dp, BonyColors.AccentDim)
                                .clickable { showSetPin = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                }
                }
            }

            item {
                SettingsSectionAnchor("cf_advanced") {
                    SettingsAnchor("advanced_filters") {
                        AdvancedFiltersSection(advanced, viewModel::setAdvancedFilters)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }
}

// ── Parental pin: lock entry ─────────────────────────────────────────────────

@Composable
internal fun ParentalPinLock(
    onBack: () -> Unit,
    viewModel: SettingsViewModel,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(pin) {
        if (pin.length == 4) {
            val ok = viewModel.verifyParentalPin(pin)
            if (ok) {
                viewModel.unlockFilters()
            } else {
                error = true
                pin = ""
            }
        }
    }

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
            Text("content filters", style = BonyType.body.copy(color = BonyColors.Text))
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "🔒",
                style = BonyType.title.copy(color = BonyColors.Accent),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "filters locked",
                style = BonyType.body.copy(color = BonyColors.Text),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (error) "wrong pin — try again" else "enter parental pin to open content filters",
                style = BonyType.meta.copy(
                    color = if (error) BonyColors.Danger else BonyColors.TextMute,
                ),
            )

            Spacer(Modifier.height(28.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i ->
                    val filled = i < pin.length
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .border(
                                1.dp,
                                if (filled) (if (error) BonyColors.Danger else BonyColors.Accent) else BonyColors.Rule,
                            )
                            .background(if (filled) (if (error) BonyColors.Danger else BonyColors.Accent) else BonyColors.Bg),
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            PinKeypad(
                onDigit = { d -> if (pin.length < 4) { pin += d; error = false } },
                onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
            )
        }
    }
}

// ── Parental pin: set-up (enter + confirm) ───────────────────────────────────

@Composable
private fun ParentalPinSetup(
    onCancel: () -> Unit,
    viewModel: SettingsViewModel,
) {
    var stage by remember { mutableStateOf(0) } // 0 = enter, 1 = confirm
    var firstPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }

    LaunchedEffect(pin) {
        if (pin.length == 4) {
            when (stage) {
                0 -> { firstPin = pin; pin = ""; stage = 1 }
                1 -> {
                    if (pin == firstPin) {
                        viewModel.setParentalPin(pin)
                        onCancel()
                    } else {
                        mismatch = true
                        pin = ""
                        stage = 0
                    }
                }
            }
        }
    }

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
                modifier = Modifier.clickable { onCancel() },
            )
            Spacer(Modifier.width(8.dp))
            Text("set parental pin", style = BonyType.body.copy(color = BonyColors.Text))
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = if (stage == 0) "choose a 4-digit pin" else "confirm the pin",
                style = BonyType.meta.copy(
                    color = if (mismatch && stage == 0) BonyColors.Danger else BonyColors.TextMute,
                ),
            )
            if (mismatch && stage == 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "pins didn't match — start over",
                    style = BonyType.meta.copy(color = BonyColors.Danger),
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i ->
                    val filled = i < pin.length
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .appBorder(1.dp, if (filled) BonyColors.Accent else BonyColors.Rule)
                            .background(if (filled) BonyColors.Accent else BonyColors.Bg),
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            PinKeypad(
                onDigit = { d -> if (pin.length < 4) { pin += d; mismatch = false } },
                onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
            )
        }
    }
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .appBorder(1.dp, BonyColors.Rule)
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyPlaque(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Surface))
            .padding(12.dp),
    ) {
        Text(
            text = title,
            style = BonyType.caption.copy(color = BonyColors.Accent),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        content()
    }
}

@Composable
private fun MatchModeSelector(selected: WordMatchMode, onSelect: (WordMatchMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            WordMatchMode.WHOLE_WORD to "exact word",
            WordMatchMode.ANYWHERE to "anywhere",
        ).forEach { (mode, label) ->
            val active = selected == mode
            Text(
                text = if (active) "● $label" else "○ $label",
                style = BonyType.meta.copy(
                    color = if (active) BonyColors.Accent else BonyColors.TextMute,
                ),
                modifier = Modifier
                    .appBorder(1.dp, if (active) BonyColors.AccentDim else BonyColors.Rule)
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun FilterWordChips(
    words: List<FilterWord>,
    onToggleMode: (FilterWord) -> Unit,
    onRemove: (FilterWord) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        words.forEach { word ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .appBorder(1.dp, BonyColors.Rule)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = word.word,
                    style = BonyType.meta.copy(color = BonyColors.Text),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (word.mode == WordMatchMode.WHOLE_WORD) "exact word" else "anywhere",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                    modifier = Modifier
                        .appBorder(1.dp, BonyColors.AccentDim)
                        .clickable { onToggleMode(word) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "✕",
                    style = BonyType.body.copy(color = BonyColors.Danger),
                    modifier = Modifier.clickable { onRemove(word) }.padding(4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflineAiScannerSection(
    config: AiFilterConfig,
    modelStates: Map<AiModelId, ModelInstallState>,
    hasInstalledModel: Boolean,
    statusMessage: String?,
    parentalEnabled: Boolean,
    onSetMode: (NsfwMode) -> Unit,
    onSetSensitivity: (AiSensitivity) -> Unit,
    onSetScanMode: (AiScanMode) -> Unit,
    onSetScanAvatars: (Boolean) -> Unit,
    onSetScanBanners: (Boolean) -> Unit,
    onSetExemptFollows: (Boolean) -> Unit,
    onSetRequirePin: (Boolean) -> Unit,
    onDownloadModel: (AiModelId) -> Unit,
    onCancelDownload: (AiModelId) -> Unit,
    onRemoveModel: (AiModelId) -> Unit,
    onImportLocal: () -> Unit,
    onClearCache: () -> Unit,
) {
    val fastInstalled = modelStates[AiModelId.FAST_MNV2] is ModelInstallState.Installed
    val accurateInstalled = modelStates[AiModelId.ACCURATE_MARQO] is ModelInstallState.Installed
    val bothInstalled = fastInstalled && accurateInstalled

    FilterSection("offline ai media scanner") {
        Text(
            text = "scans unlabelled feed images on-device for nudity & explicit content. zero cloud calls; models are optional add-ons stored locally and erased on duress wipe.",
            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
        )
        Spacer(Modifier.height(8.dp))

        // Action mode: off / cover / hide
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                NsfwMode.OFF to "off",
                NsfwMode.COVER to "cover",
                NsfwMode.HIDE to "hide",
            ).forEach { (mode, label) ->
                val active = config.action == mode
                Text(
                    text = if (active) "● $label" else "○ $label",
                    style = BonyType.meta.copy(
                        color = if (active) BonyColors.Accent else BonyColors.TextMute,
                    ),
                    modifier = Modifier
                        .appBorder(1.dp, if (active) BonyColors.AccentDim else BonyColors.Rule)
                        .clickable { onSetMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                config.action == NsfwMode.OFF -> "offline ai scanning is off"
                !hasInstalledModel -> "install at least one add-on model below to begin scanning"
                config.action == NsfwMode.COVER -> "detected explicit media is hidden behind a veil before it can appear on screen"
                else -> "detected explicit media is collapsed with no reveal button"
            },
            style = BonyType.metaDim.copy(
                color = if (config.active && !hasInstalledModel) BonyColors.Warn else BonyColors.TextMute,
            ),
        )

        // ── Add-on model packs ──────────────────────────────────────────────
        Spacer(Modifier.height(14.dp))
        Text(
            text = "add-on models (not bundled in apk)",
            style = BonyType.tag.copy(color = BonyColors.TextDim),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "install high-accuracy alone for best accuracy, fast alone for speed, or both for automatic 2-stage cascade. downloads follow your tor setting and verify sha-256.",
            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
        )
        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AiModelCatalog.all.forEach { spec ->
                val state = modelStates[spec.id] ?: ModelInstallState.NotInstalled
                AiModelAddonCard(
                    spec = spec,
                    state = state,
                    onDownload = { onDownloadModel(spec.id) },
                    onCancel = { onCancelDownload(spec.id) },
                    onRemove = { onRemoveModel(spec.id) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "[ import local .tflite ]",
                style = BonyType.meta.copy(color = BonyColors.TextDim),
                modifier = Modifier
                    .appBorder(1.dp, BonyColors.Rule)
                    .clickable(onClick = onImportLocal)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                text = "[ clear scan cache ]",
                style = BonyType.meta.copy(color = BonyColors.TextDim),
                modifier = Modifier
                    .appBorder(1.dp, BonyColors.Rule)
                    .clickable(onClick = onClearCache)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        if (!statusMessage.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = statusMessage,
                style = BonyType.metaDim.copy(color = BonyColors.Accent),
            )
        }

        // ── Sensitivity ─────────────────────────────────────────────────────
        Spacer(Modifier.height(14.dp))
        Text(
            text = "sensitivity",
            style = BonyType.tag.copy(color = BonyColors.TextDim),
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AiSensitivity.entries.forEach { level ->
                val active = config.sensitivity == level
                Text(
                    text = if (active) "● ${level.label}" else "○ ${level.label}",
                    style = BonyType.meta.copy(
                        color = if (active) BonyColors.Accent else BonyColors.TextMute,
                    ),
                    modifier = Modifier
                        .appBorder(1.dp, if (active) BonyColors.AccentDim else BonyColors.Rule)
                        .clickable { onSetSensitivity(level) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }

        // ── Scan engine routing (shown when both models are installed) ──────
        if (bothInstalled) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "engine mode",
                style = BonyType.tag.copy(color = BonyColors.TextDim),
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiScanMode.entries.forEach { mode ->
                    val active = config.scanMode == mode
                    Text(
                        text = if (active) "● ${mode.label}" else "○ ${mode.label}",
                        style = BonyType.meta.copy(
                            color = if (active) BonyColors.Accent else BonyColors.TextMute,
                        ),
                        modifier = Modifier
                            .appBorder(1.dp, if (active) BonyColors.AccentDim else BonyColors.Rule)
                            .clickable { onSetScanMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // ── Scope & parental controls ───────────────────────────────────────
        Spacer(Modifier.height(14.dp))
        Text(
            text = "scope",
            style = BonyType.tag.copy(color = BonyColors.TextDim),
        )
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AiToggleRow(
                title = "scan profile banners",
                subtitle = "fall back to stripe banner if explicit",
                checked = config.scanBanners,
                onToggle = { onSetScanBanners(!config.scanBanners) },
            )
            AiToggleRow(
                title = "scan profile avatars",
                subtitle = "fall back to initial square if explicit",
                checked = config.scanAvatars,
                onToggle = { onSetScanAvatars(!config.scanAvatars) },
            )
            if (!parentalEnabled) {
                AiToggleRow(
                    title = "exempt followed accounts",
                    subtitle = "skip ai scan for profiles you follow (disabled under parental pin)",
                    checked = config.exemptFollowedAuthors,
                    onToggle = { onSetExemptFollows(!config.exemptFollowedAuthors) },
                )
            } else {
                AiToggleRow(
                    title = "require parental pin to reveal",
                    subtitle = "entering your 4-digit parental pin is required to un-veil covered images",
                    checked = config.requirePinToReveal,
                    onToggle = { onSetRequirePin(!config.requirePinToReveal) },
                )
            }
        }
    }
}

@Composable
private fun AiModelAddonCard(
    spec: AiModelSpec,
    state: ModelInstallState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    val sizeMb = String.format(java.util.Locale.US, "%.1f MB", spec.expectedSizeBytes / (1024.0 * 1024.0))
    val borderColor = when (state) {
        is ModelInstallState.Installed -> BonyColors.AccentDim
        is ModelInstallState.Error -> BonyColors.Danger
        else -> BonyColors.Rule
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appBorder(1.dp, borderColor)
            .background(BonyColors.SurfaceAlt)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = spec.displayName,
                style = BonyType.meta.copy(
                    color = BonyColors.Text,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$sizeMb · ${spec.license}",
                style = BonyType.caption.copy(color = BonyColors.TextMute),
            )
        }
        Text(
            text = spec.badge,
            style = BonyType.metaDim.copy(color = BonyColors.Accent),
        )
        Text(
            text = spec.description,
            style = BonyType.metaDim.copy(color = BonyColors.TextMute),
        )

        Spacer(Modifier.height(4.dp))
        when (state) {
            is ModelInstallState.NotInstalled -> {
                Text(
                    text = "[ download ($sizeMb) ]",
                    style = BonyType.meta.copy(color = BonyColors.Accent),
                    modifier = Modifier
                        .appBorder(1.dp, BonyColors.AccentDim)
                        .clickable(onClick = onDownload)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            is ModelInstallState.Downloading -> {
                LinearProgressIndicator(
                    progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = BonyColors.Accent,
                    trackColor = BonyColors.Rule,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "downloading… ${state.progressPercent}%",
                        style = BonyType.metaDim.copy(color = BonyColors.TextDim),
                    )
                    Text(
                        text = "[ cancel ]",
                        style = BonyType.meta.copy(color = BonyColors.Danger),
                        modifier = Modifier
                            .clickable(onClick = onCancel)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
            is ModelInstallState.Installed -> {
                val installedMb = String.format(java.util.Locale.US, "%.1f MB", state.sizeBytes / (1024.0 * 1024.0))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "● installed · $installedMb · verified sha-256",
                        style = BonyType.metaDim.copy(color = BonyColors.Accent),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "[ remove ]",
                        style = BonyType.meta.copy(color = BonyColors.Danger),
                        modifier = Modifier
                            .appBorder(1.dp, BonyColors.Rule)
                            .clickable(onClick = onRemove)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            is ModelInstallState.Error -> {
                Text(
                    text = state.message,
                    style = BonyType.metaDim.copy(color = BonyColors.Danger),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "[ retry download ]",
                    style = BonyType.meta.copy(color = BonyColors.Accent),
                    modifier = Modifier
                        .appBorder(1.dp, BonyColors.AccentDim)
                        .clickable(onClick = onDownload)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun AiToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appBorder(1.dp, if (checked) BonyColors.AccentDim else BonyColors.Rule)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = BonyType.meta.copy(color = BonyColors.TextDim))
            Text(subtitle, style = BonyType.metaDim.copy(color = BonyColors.TextMute))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (checked) "ON" else "OFF",
            style = BonyType.tag.copy(
                color = if (checked) BonyColors.Accent else BonyColors.TextMute,
            ),
        )
    }
}


@Composable
private fun AdvancedFiltersSection(
    config: social.tbone.spam.AdvancedFilterConfig,
    onChange: (social.tbone.spam.AdvancedFilterConfig) -> Unit,
) {
    val jump = LocalSettingsJumpAnchor.current
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(jump) { if (jump == "advanced_filters") expanded = true }
    FilterSection("advanced filtering") {
        AiToggleRow("show advanced options", "device-local rules · opening this panel does not enable filters", expanded) { expanded = !expanded }
        if (expanded) {
            Spacer(Modifier.height(12.dp))
            Text("off until enabled or configured. your own notes are exempt. explicit author / profile rules also apply to follows.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
            Spacer(Modifier.height(16.dp))
            Text("Mute Profile Notifications", style = BonyType.caption.copy(color = BonyColors.Accent))
            Text("Mute all notification types from an npub. Their notes remain visible in feeds and profiles. Device-local; remove below to undo.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
            var notificationAuthor by remember { mutableStateOf("") }
            var invalidNotificationAuthor by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                social.tbone.ui.components.BonyTextField(notificationAuthor, { notificationAuthor = it; invalidNotificationAuthor = false }, "npub or hex public key", Modifier.weight(1f), isError = invalidNotificationAuthor)
                Spacer(Modifier.width(8.dp))
                AdvancedAction("ADD", notificationAuthor.isNotBlank()) {
                    val pk = social.tbone.lists.ListFileFormat.normalise(notificationAuthor)
                    if (pk == null) invalidNotificationAuthor = true
                    else { onChange(config.copy(notificationMutedAuthors = config.notificationMutedAuthors + pk)); notificationAuthor = "" }
                }
            }
            if (invalidNotificationAuthor) Text("Enter a valid npub or hex public key", style = BonyType.meta.copy(color = BonyColors.Danger))
            config.notificationMutedAuthors.sorted().forEach { pk ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(social.tbone.nostr.Nip19.hexToNpub(pk), style = BonyType.meta.copy(color = BonyColors.Text), modifier = Modifier.weight(1f))
                    AdvancedAction("REMOVE") { onChange(config.copy(notificationMutedAuthors = config.notificationMutedAuthors - pk)) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("hide link notes from selected people", style = BonyType.caption.copy(color = BonyColors.Accent))
            Text("HTTP(S) and www links, including media URLs. other notes stay visible.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
            var author by remember { mutableStateOf("") }
            var invalid by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                social.tbone.ui.components.BonyTextField(author, { author = it; invalid = false }, "npub or hex public key", Modifier.weight(1f), isError = invalid)
                Spacer(Modifier.width(8.dp))
                AdvancedAction("ADD", author.isNotBlank()) {
                    val pk = social.tbone.lists.ListFileFormat.normalise(author)
                    if (pk == null) invalid = true else { onChange(config.copy(linkAuthors = config.linkAuthors + pk)); author = "" }
                }
            }
            if (invalid) Text("enter a valid npub or hex public key", style = BonyType.meta.copy(color = BonyColors.Danger))
            config.linkAuthors.sorted().forEach { pk ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).appBorder(1.dp, BonyColors.Rule).padding(10.dp)) {
                    Text(pk.take(16) + "…", style = BonyType.meta.copy(color = BonyColors.Text), modifier = Modifier.weight(1f))
                    AdvancedAction("REMOVE") { onChange(config.copy(linkAuthors = config.linkAuthors - pk)) }
                }
            }
            AdvancedWordEditor("display name", config.displayWords) { onChange(config.copy(displayWords = it)) }
            AdvancedWordEditor("username", config.usernameWords) { onChange(config.copy(usernameWords = it)) }
            AdvancedWordEditor("bio", config.bioWords) { onChange(config.copy(bioWords = it)) }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiToggleRow("disguised link destinations", "flag domain-like text before @ in a web link; no links are visited", config.disguisedLinks) { onChange(config.copy(disguisedLinks = !config.disguisedLinks)) }
                AiToggleRow("invisible-character obfuscation", "conservative hidden separators / overrides; ordinary multilingual text and emoji joiners are allowed", config.invisibleCharacters) { onChange(config.copy(invisibleCharacters = !config.invisibleCharacters)) }
                AiToggleRow("repeated messages from one author", "collapse the third and later copy within 30 minutes · at least 40 letters · relay duplicates do not count", config.repeatedAuthor) { onChange(config.copy(repeatedAuthor = !config.repeatedAuthor)) }
                AiToggleRow("hide instant replies", "0–" + config.instantSeconds + " seconds after the immediate parent. fast humans may match; missing parents are not spam.", config.instantReplies) { onChange(config.copy(instantReplies = !config.instantReplies)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                AdvancedAction("−", config.instantSeconds > 1) { onChange(config.copy(instantSeconds = (config.instantSeconds - 1).coerceAtLeast(1))) }
                Text("  " + config.instantSeconds + " seconds (1–30)  ", style = BonyType.meta.copy(color = BonyColors.Text))
                AdvancedAction("+", config.instantSeconds < 30) { onChange(config.copy(instantSeconds = (config.instantSeconds + 1).coerceAtMost(30))) }
            }
            Spacer(Modifier.height(8.dp))
            Text("heuristic replies go in the likely-spam drawer. explicit rules stay hidden. timestamps are author-controlled, not proof of automation.", style = BonyType.metaDim.copy(color = BonyColors.TextMute))
        }
    }
}

@Composable
private fun AdvancedAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(label, style = BonyType.tag.copy(color = if (enabled) BonyColors.Accent else BonyColors.TextMute), modifier = Modifier.appBorder(1.dp, if (enabled) BonyColors.AccentDim else BonyColors.Rule).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp))
}

@Composable
private fun AdvancedWordEditor(title: String, words: Set<FilterWord>, onChange: (Set<FilterWord>) -> Unit) {
    var input by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(WordMatchMode.WHOLE_WORD) }
    Spacer(Modifier.height(16.dp))
    Text("hide users by $title keyword", style = BonyType.caption.copy(color = BonyColors.Accent))
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        social.tbone.ui.components.BonyTextField(input, { input = it }, "add word", Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        AdvancedAction("ADD", input.isNotBlank()) {
            val clean = input.trim().lowercase(java.util.Locale.ROOT)
            onChange(words.filterNot { it.word == clean }.toSet() + FilterWord(clean, mode)); input = ""
        }
    }
    Spacer(Modifier.height(8.dp))
    MatchModeSelector(mode) { mode = it }
    Spacer(Modifier.height(8.dp))
    FilterWordChips(words.sortedBy { it.word }, onToggleMode = { word -> onChange(words - word + word.copy(mode = if (word.mode == WordMatchMode.WHOLE_WORD) WordMatchMode.ANYWHERE else WordMatchMode.WHOLE_WORD)) }, onRemove = { onChange(words - it) })
}
