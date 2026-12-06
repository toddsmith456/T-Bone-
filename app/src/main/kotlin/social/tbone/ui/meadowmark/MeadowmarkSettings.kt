package social.tbone.ui.meadowmark

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.MeadowmarkAccent
import dev.meadowmark.theme.MeadowmarkAmbient
import dev.meadowmark.theme.MeadowmarkMode
import dev.meadowmark.theme.MeadowmarkThemeState
import social.tbone.ui.settings.BonyToggle
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import social.tbone.ui.theme.appCornerShape

/**
 * Meadowmark's settings, shown in Appearance while Meadowmark is the active
 * engine. Written in the same plain voice and layout as the other engines'
 * appearance controls; Phase 7 gives Settings its Birch & Ivy material.
 */
@Composable
fun MeadowmarkAppearanceControls(state: MeadowmarkThemeState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Meadowmark theme", style = BonyType.body.copy(color = BonyColors.Text))
        Text(
            "Sky and meadow by day, Spring Night after dark. Everything below saves instantly.",
            style = BonyType.meta.copy(color = BonyColors.TextMute),
        )

        Text("time of day", style = BonyType.meta.copy(color = BonyColors.TextMute))
        SegmentRow(
            options = MeadowmarkMode.entries,
            selected = state.mode,
            label = { it.label },
            onSelect = state::updateMode,
        )

        Text("ambient motion", style = BonyType.meta.copy(color = BonyColors.TextMute))
        SegmentRow(
            options = MeadowmarkAmbient.entries,
            selected = state.ambient,
            label = { it.label },
            onSelect = state::updateAmbient,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("reduce motion", style = BonyType.body.copy(color = BonyColors.Text))
                Text(
                    "Keeps the theme still. Also follows the system animation setting.",
                    style = BonyType.meta.copy(color = BonyColors.TextMute),
                )
            }
            Spacer(Modifier.width(8.dp))
            BonyToggle(
                checked = state.reduceMotion,
                enabled = true,
                onCheckedChange = state::updateReduceMotion,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("reduce dock transparency", style = BonyType.body.copy(color = BonyColors.Text))
                Text(
                    "Makes the home dock more opaque for clearer separation.",
                    style = BonyType.meta.copy(color = BonyColors.TextMute),
                )
            }
            Spacer(Modifier.width(8.dp))
            BonyToggle(
                checked = state.reduceTransparency,
                enabled = true,
                onCheckedChange = state::updateReduceTransparency,
            )
        }

        Text("accent color", style = BonyType.meta.copy(color = BonyColors.TextMute))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MeadowmarkAccent.entries.forEach { accent ->
                val selected = accent == state.accent
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .semantics {
                            this.selected = selected
                            contentDescription = accent.label
                        }
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) BonyColors.Text else BonyColors.Rule,
                            shape = CircleShape,
                        )
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(accent.color, CircleShape)
                        .clickable(role = Role.RadioButton) { state.updateAccent(accent) },
                )
            }
        }
    }
}

@Composable
private fun <T> SegmentRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val active = option == selected
            val shape = appCornerShape(MaterialTheme.shapes.small)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .semantics { this.selected = active }
                    .clip(shape)
                    .border(1.dp, if (active) BonyColors.Accent else BonyColors.TextDim, shape)
                    .clickable(role = Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = BonyType.tag.copy(color = if (active) BonyColors.Accent else BonyColors.TextMute),
                )
            }
        }
    }
}
