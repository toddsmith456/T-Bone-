package social.tbone.ui.components

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType

/** Explicit palette: never inherit Material's black text in the classic dark theme. */
@Composable
fun BonyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange,
        label = { Text(label, style = BonyType.meta.copy(color = BonyColors.TextMute)) },
        textStyle = BonyType.body.copy(color = BonyColors.Text),
        singleLine = singleLine, minLines = if (singleLine) 1 else 4,
        enabled = enabled, isError = isError, modifier = modifier,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = BonyColors.Text, unfocusedTextColor = BonyColors.Text,
            disabledTextColor = BonyColors.TextMute, errorTextColor = BonyColors.Text,
            cursorColor = BonyColors.Accent, errorCursorColor = BonyColors.Danger,
            focusedBorderColor = BonyColors.AccentDim, unfocusedBorderColor = BonyColors.Rule,
            disabledBorderColor = BonyColors.Rule, errorBorderColor = BonyColors.Danger,
            focusedContainerColor = BonyColors.Surface, unfocusedContainerColor = BonyColors.Surface,
            disabledContainerColor = BonyColors.Surface,
        ),
    )
}
