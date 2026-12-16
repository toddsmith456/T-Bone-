// SPDX-License-Identifier: MIT
package social.tbone.ui.meadowmark

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.meadowmark.components.MeadowmarkSnackbarHost
import dev.meadowmark.theme.Meadowmark
import dev.youniversal.theme.YouniversalSnackbarHost

/** Routes the shared snackbar component through the active engine without changing messages/actions. */
@Composable
fun MeadowmarkAwareSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    if (Meadowmark.active) MeadowmarkSnackbarHost(hostState, modifier)
    else YouniversalSnackbarHost(hostState, modifier)
}
