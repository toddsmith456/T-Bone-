package social.tbone.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.youniversal.theme.YouniversalSwitch
import social.tbone.ui.theme.*

@Composable
internal fun ChristmasThemeSettings(initiallyExpanded: Boolean, viewModel: ThemeViewModel = hiltViewModel()) {
    val config by viewModel.holidays.config.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).appBorder(1.dp, BonyColors.Rule).background(BonyColors.Surface)) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (expanded) "▾" else "▸", color = BonyColors.Accent)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Christmas themes", style = BonyType.body.copy(color = BonyColors.Text))
                Text(config.style?.title ?: "off · five Level 3 styles", style = BonyType.meta.copy(color = BonyColors.TextDim))
            }
        }
        if (expanded) Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Choose a style to enable it. Your regular theme, font and corners are preserved. Off restores them. The snowy launcher icon is a separate option below.", style = BonyType.meta.copy(color = BonyColors.TextDim))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (config.style == null) "● OFF · regular theme" else "○ OFF · regular theme",
                    style = BonyType.body.copy(color = BonyColors.Text),
                    modifier = Modifier.fillMaxWidth().selectable(config.style == null, role = Role.RadioButton) { viewModel.holidays.select(null) }.padding(vertical = 12.dp))
                HolidayStyle.entries.forEach { style ->
                    Column(Modifier.fillMaxWidth().appBorder(1.dp, if (config.style == style) BonyColors.Accent else BonyColors.Rule)
                        .selectable(config.style == style, role = Role.RadioButton) { viewModel.holidays.select(style) }
                        .padding(12.dp)) {
                        Text((if (config.style == style) "● " else "○ ") + style.title,
                            style = BonyType.body.copy(color = BonyColors.Text))
                        Text(style.description, style = BonyType.meta.copy(color = BonyColors.TextDim))
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(style.page, style.card, style.ink, style.accent, style.ornament).forEach { color ->
                                Box(Modifier.size(22.dp).background(color))
                            }
                        }
                    }
                }
            }
            HolidayToggle("gentle header lights / motion", config.motion, viewModel.holidays::motion)
            HolidayToggle("snow at header edges", config.snow, viewModel.holidays::snow)
            HolidayToggle("brief accepted-steak sparkle", config.celebrations, viewModel.holidays::celebrations)
            Text("Motion pauses in the background, under battery saver, and when system animations are disabled. Switch motion off for a static version. Snow starts off; no effects cover note images or the image viewer.", style = BonyType.meta.copy(color = BonyColors.TextDim))
        }
    }
}

@Composable
private fun HolidayToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = BonyType.meta.copy(color = BonyColors.Text), modifier = Modifier.weight(1f))
        YouniversalSwitch(checked = checked, onCheckedChange = change)
    }
}

/** Composed only on the unlocked real feed. Dismissal is durable too, not a recurring nag. */
@Composable
fun ChristmasWelcome(promptYear: Int, onChoose: () -> Unit, viewModel: ThemeViewModel = hiltViewModel()) {
    val config by viewModel.holidays.config.collectAsStateWithLifecycle()
    var visible by remember(promptYear) { mutableStateOf(config.promptedYear != promptYear) }
    LaunchedEffect(promptYear) { if (visible) viewModel.holidays.markPrompted(promptYear) }
    if (visible) AlertDialog(
        onDismissRequest = { visible = false }, containerColor = BonyColors.Surface,
        title = { Text("Christmas in T-Bone", style = BonyType.body.copy(color = BonyColors.Text)) },
        text = { Text("Try five Christmas themes with gentle lights, optional edge snow and accepted-steak sparkles. Choose a style in Settings → Themes; nothing is enabled until you choose.", style = BonyType.body.copy(color = BonyColors.Text)) },
        confirmButton = { TextButton(onClick = { visible = false; onChoose() }) { Text("CHOOSE A THEME", color = BonyColors.Accent) } },
        dismissButton = { TextButton(onClick = { visible = false }) { Text("NOT NOW", color = BonyColors.TextDim) } },
    )
}
