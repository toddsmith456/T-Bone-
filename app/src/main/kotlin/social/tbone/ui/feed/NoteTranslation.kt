package social.tbone.ui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import social.tbone.nostr.Event
import social.tbone.translation.NoteTranslationState
import social.tbone.translation.NoteTranslationViewModel
import social.tbone.translation.TranslationDeviceSupport
import social.tbone.translation.TranslationKey
import social.tbone.translation.TranslationStatus
import social.tbone.translation.sha256Text
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType

/** Observes only this event's cache entry, not the whole translation map. */
@Composable
fun rememberNoteTranslation(
    event: Event,
    sourceText: String,
    viewModel: NoteTranslationViewModel = hiltViewModel(),
): NoteTranslationState {
    val key = remember(event.id, event.content) { TranslationKey.forEvent(event) }
    val sourceHash = remember(sourceText) { sha256Text(sourceText) }
    val flow = remember(key, viewModel) { viewModel.stateFor(key) }
    val state by flow.collectAsStateWithLifecycle(initialValue = viewModel.snapshot(key))
    // A card can render a quote-stripped variant of the same Event. Never show
    // a translation produced for a different display source under that variant.
    return if (state.status == TranslationStatus.TRANSLATED && state.sourceTextHash != sourceHash) {
        state.copy(status = TranslationStatus.IDLE, translatedText = null, visible = false, sourceTextHash = sourceHash)
    } else {
        state
    }
}

/** Compact inline control below a note's prose; absent entirely on API 26–27. */
@Composable
fun NoteTranslationFooter(
    event: Event,
    sourceText: String,
    state: NoteTranslationState,
    modifier: Modifier = Modifier,
    viewModel: NoteTranslationViewModel = hiltViewModel(),
) {
    if (!TranslationDeviceSupport.isSupported() ||
        !TranslationDeviceSupport.isPublicNote(event.kind) ||
        sourceText.isBlank()
    ) return

    Column(modifier = modifier.fillMaxWidth().padding(top = 4.dp)) {
        when {
            state.isBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(end = 6.dp),
                    strokeWidth = 1.5.dp,
                    color = BonyColors.Accent,
                )
                Text(
                    text = state.message ?: "Preparing on-device translation…",
                    style = BonyType.meta.copy(color = BonyColors.TextMute),
                )
            }
            state.isTranslated -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Translated from ${state.sourceLanguage ?: "unknown"} · ",
                    style = BonyType.meta.copy(color = BonyColors.TextMute),
                )
                Text(
                    text = "show original",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                    modifier = Modifier.clickable { viewModel.showOriginal(state.key) },
                )
            }
            state.canTranslate || state.status == TranslationStatus.IDLE || state.status == TranslationStatus.ERROR -> {
                Text(
                    text = if (state.status == TranslationStatus.ERROR) "retry translation" else "translate to English",
                    style = BonyType.tag.copy(color = BonyColors.Accent),
                    modifier = Modifier.clickable { viewModel.translate(event, sourceText) },
                )
            }
        }
        if (!state.isBusy && !state.message.isNullOrBlank() &&
            (state.status == TranslationStatus.ERROR || state.status == TranslationStatus.UNSUPPORTED ||
                state.status == TranslationStatus.READY && !state.canTranslate)
        ) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = state.message,
                style = BonyType.meta.copy(color = if (state.status == TranslationStatus.ERROR) BonyColors.Warn else BonyColors.TextMute),
            )
        }
    }
}
