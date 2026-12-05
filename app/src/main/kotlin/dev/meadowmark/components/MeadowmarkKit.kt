// SPDX-License-Identifier: MIT
package dev.meadowmark.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.meadowmark.theme.Meadowmark

/** A translucent, softly lit material panel shared by Meadowmark's component kit. */
@Composable
public fun MeadowmarkGlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val colors = Meadowmark.colors
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to colors.surface.copy(alpha = 0.82f),
                    0.18f to colors.surface.copy(alpha = 0.94f),
                    1f to colors.surface.copy(alpha = 0.88f),
                ),
                shape,
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.48f), colors.rule.copy(alpha = 0.72f)),
                ),
                shape = shape,
            ),
        content = content,
    )
}

/** Glass pill action with standard touch target and button semantics. */
@Composable
public fun MeadowmarkPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = Meadowmark.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(colors.accentContainer.copy(alpha = 0.94f), colors.surface.copy(alpha = 0.92f)),
                ),
                shape,
            )
            .border(1.dp, colors.accent.copy(alpha = if (enabled) 0.32f else 0.12f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Palette-aware outlined field used by Meadowmark dialogs and sheets. */
@Composable
public fun MeadowmarkOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    textStyle: androidx.compose.ui.text.TextStyle = androidx.compose.ui.text.TextStyle.Default,
) {
    val colors = Meadowmark.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        textStyle = textStyle,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.ruleStrong,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.textMute,
            cursorColor = colors.accent,
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            focusedContainerColor = colors.surface.copy(alpha = 0.64f),
            unfocusedContainerColor = colors.surface.copy(alpha = 0.48f),
        ),
    )
}

/** Palette-aware dialog shell. Existing labels and actions are supplied unchanged by the app. */
@Composable
public fun MeadowmarkAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
) {
    val colors = Meadowmark.colors
    val active = Meadowmark.active
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        shape = if (active) RoundedCornerShape(28.dp) else MaterialTheme.shapes.extraLarge,
        containerColor = if (active) colors.surface.copy(alpha = 0.98f) else MaterialTheme.colorScheme.surface,
        iconContentColor = if (active) colors.accent else MaterialTheme.colorScheme.primary,
        titleContentColor = if (active) colors.text else MaterialTheme.colorScheme.onSurface,
        textContentColor = if (active) colors.textDim else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Palette-aware bottom sheet; existing content, labels and dismiss behavior are preserved.
 * Callers may pass an existing SheetState to retain their current interaction policy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun MeadowmarkModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = Meadowmark.colors
    val active = Meadowmark.active
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = if (active) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else MaterialTheme.shapes.extraLarge,
        containerColor = if (active) colors.surface.copy(alpha = 0.98f) else MaterialTheme.colorScheme.surface,
        contentColor = if (active) colors.text else MaterialTheme.colorScheme.onSurface,
        content = content,
    )
}

/** Meadowmark menu shell. Material's menu items inherit the active theme's text and accent roles. */
@Composable
public fun MeadowmarkDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = Meadowmark.colors
    val active = Meadowmark.active
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = if (active) Modifier
            .background(colors.surface.copy(alpha = 0.98f), RoundedCornerShape(18.dp))
            .border(1.dp, colors.rule, RoundedCornerShape(18.dp)) else Modifier,
        content = content,
    )
}

/** Organic, high-contrast snackbar used wherever a screen exposes a Compose snackbar host. */
@Composable
public fun MeadowmarkSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val colors = Meadowmark.colors
    SnackbarHost(hostState = hostState, modifier = modifier) { data: SnackbarData ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surfaceHigh,
            contentColor = colors.text,
            actionColor = colors.accent,
            dismissActionContentColor = colors.textMute,
        )
    }
}
