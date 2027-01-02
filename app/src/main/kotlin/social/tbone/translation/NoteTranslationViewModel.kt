package social.tbone.translation

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import social.tbone.nostr.Event
import javax.inject.Inject

@HiltViewModel
class NoteTranslationViewModel @Inject constructor(
    private val manager: NoteTranslationManager,
) : ViewModel() {
    fun stateFor(key: TranslationKey): Flow<NoteTranslationState> = manager.states
        .map { it[key] ?: NoteTranslationState(key) }
        .distinctUntilChanged()

    fun snapshot(key: TranslationKey): NoteTranslationState = manager.stateFor(key)

    fun translate(event: Event, sourceText: String) = manager.translate(event, sourceText)

    fun showOriginal(key: TranslationKey) = manager.showOriginal(key)
}
