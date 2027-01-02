package social.tbone.translation

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import social.tbone.nostr.Event
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates local CLD2 detection, optional pack installation, and Fast
 * Bergamot inference. Translations are deliberately memory-only display state;
 * no translated text is written to Room, DataStore, relays, or signed events.
 */
@Singleton
class NoteTranslationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: TranslationModelStore,
    private val catalog: TranslationModelCatalog,
) {
    companion object {
        private const val MAX_CACHED_NOTES = 64
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nativeMutex = Mutex()
    private val jobLock = Any()
    private val jobs = mutableMapOf<TranslationKey, Job>()
    private var nativeEngine: TranslationNativeEngine? = null

    private val _states = MutableStateFlow<Map<TranslationKey, NoteTranslationState>>(emptyMap())
    val states: StateFlow<Map<TranslationKey, NoteTranslationState>> = _states.asStateFlow()

    fun stateFor(key: TranslationKey): NoteTranslationState =
        _states.value[key] ?: NoteTranslationState(key)

    /** Starts local detection once for this exact event content. */
    fun detect(event: Event, sourceText: String) {
        if (!canHandle(event, sourceText)) return
        val key = TranslationKey.forEvent(event)
        val sourceHash = sha256Text(sourceText)
        val current = stateFor(key)
        if (current.sourceTextHash == sourceHash &&
            current.status in setOf(
                TranslationStatus.READY,
                TranslationStatus.TRANSLATING,
                TranslationStatus.TRANSLATED,
            )
        ) return
        if (current.status == TranslationStatus.DETECTING && jobs[key]?.isActive == true) return

        updateState(key) {
            it.copy(
                status = TranslationStatus.DETECTING,
                sourceTextHash = sourceHash,
                canTranslate = false,
                message = "Detecting language on this device…",
            )
        }
        launch(key) {
            try {
                val detected = detectNative(sourceText)
                val language = TranslationModelCatalog.normalizeLanguage(detected.code)
                val pack = catalog.forSource(language)
                val canTranslate = detected.reliable && language != "en" && pack != null
                val message = when {
                    !detected.reliable -> "The language could not be determined reliably"
                    language == "en" || language.isBlank() -> null
                    pack == null -> "No Fast English pack is available for $language"
                    else -> null
                }
                updateState(key) {
                    it.copy(
                        status = TranslationStatus.READY,
                        sourceLanguage = language.ifBlank { null },
                        canTranslate = canTranslate,
                        sourceTextHash = sourceHash,
                        message = message,
                        progressPercent = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                translationFailed(key, sourceHash, error, canRetry = false)
            }
        }
    }

    /** Detects if needed, installs the Fast pack, and translates display prose. */
    fun translate(event: Event, sourceText: String) {
        if (!canHandle(event, sourceText)) return
        val key = TranslationKey.forEvent(event)
        val sourceHash = sha256Text(sourceText)
        val cached = stateFor(key)
        if (cached.sourceTextHash == sourceHash && cached.status == TranslationStatus.TRANSLATED &&
            !cached.translatedText.isNullOrEmpty()
        ) {
            updateState(key) { it.copy(visible = true, message = null) }
            return
        }

        updateState(key) {
            it.copy(
                status = TranslationStatus.TRANSLATING,
                sourceTextHash = sourceHash,
                visible = false,
                message = "Preparing on-device translation…",
                progressPercent = null,
            )
        }
        launch(key) {
            val job = currentCoroutineContext()[Job]
            try {
                val detected = detectNative(sourceText)
                val language = TranslationModelCatalog.normalizeLanguage(detected.code)
                val pack = catalog.forSource(language)
                if (!detected.reliable || language == "en" || language.isBlank() || pack == null) {
                    updateState(key) {
                        it.copy(
                            status = TranslationStatus.READY,
                            sourceLanguage = language.ifBlank { null },
                            canTranslate = false,
                            message = when {
                                !detected.reliable -> "The language could not be determined reliably"
                                language == "en" || language.isBlank() -> null
                                else -> "No Fast English pack is available for $language"
                            },
                        )
                    }
                    return@launch
                }

                updateState(key) {
                    it.copy(
                        status = TranslationStatus.TRANSLATING,
                        sourceLanguage = language,
                        canTranslate = true,
                        message = "Downloading the Fast language pack…",
                    )
                }
                val installed = store.ensureInstalled(pack) { progress ->
                    if (job?.isActive != false) {
                        when (progress) {
                            is TranslationPackInstallState.Downloading -> updateState(key) {
                                it.copy(
                                    status = TranslationStatus.TRANSLATING,
                                    progressPercent = progress.progressPercent,
                                    message = "Downloading Fast pack · ${progress.progressPercent}%",
                                )
                            }
                            is TranslationPackInstallState.Error -> Unit
                            else -> Unit
                        }
                    }
                }
                if (job?.isActive == false) return@launch
                updateState(key) {
                    it.copy(message = "Translating on this device…", progressPercent = null)
                }
                val translated = translateNative(installed, sourceText)
                updateState(key) {
                    it.copy(
                        status = TranslationStatus.TRANSLATED,
                        sourceLanguage = language,
                        canTranslate = true,
                        translatedText = translated,
                        visible = true,
                        sourceTextHash = sourceHash,
                        progressPercent = null,
                        message = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                translationFailed(key, sourceHash, error, canRetry = true)
            }
        }
    }

    fun showOriginal(key: TranslationKey) {
        updateState(key) { it.copy(visible = false) }
    }

    /** Closes mmap'd models before private model files are deleted. */
    suspend fun wipeForDuress() = withContext(Dispatchers.IO) {
        synchronized(jobLock) {
            jobs.values.forEach { it.cancel() }
            jobs.clear()
        }
        try {
            nativeMutex.withLock {
                runCatching { nativeEngine?.close() }
                nativeEngine = null
            }
        } catch (error: Throwable) {
            Timber.w(error, "Could not close translation engine during wipe")
        }
        store.wipeForDuress()
        _states.value = emptyMap()
    }

    private fun canHandle(event: Event, sourceText: String): Boolean =
        TranslationDeviceSupport.isSupported() &&
            TranslationDeviceSupport.isPublicNote(event.kind) &&
            sourceText.isNotBlank()

    private suspend fun detectNative(sourceText: String): DetectedLanguage = withContext(Dispatchers.IO) {
        nativeMutex.withLock { engine().detect(context, sourceText) }
    }

    private suspend fun translateNative(pack: InstalledTranslationPack, sourceText: String): String =
        withContext(Dispatchers.IO) {
            nativeMutex.withLock { engine().translate(context, pack, sourceText) }
        }

    private fun engine(): TranslationNativeEngine {
        check(TranslationDeviceSupport.isSupported()) { "Translation is unavailable on this device" }
        return nativeEngine ?: createNativeEngine().also { nativeEngine = it }
    }

    private fun launch(key: TranslationKey, block: suspend CoroutineScope.() -> Unit) {
        lateinit var job: Job
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } finally {
                synchronized(jobLock) {
                    if (jobs[key] === job) jobs.remove(key)
                }
            }
        }
        synchronized(jobLock) {
            jobs[key]?.cancel()
            jobs[key] = job
        }
        job.start()
    }

    private fun translationFailed(
        key: TranslationKey,
        sourceHash: String,
        error: Throwable,
        canRetry: Boolean,
    ) {
        if (error is UnsatisfiedLinkError) {
            Timber.w(error, "translate-kit is unavailable on this ABI")
        } else {
            Timber.w(error, "On-device translation failed")
        }
        val message = when (error) {
            is UnsatisfiedLinkError -> "Translation is unavailable on this device's processor"
            else -> error.message?.takeIf { it.isNotBlank() } ?: "On-device translation failed"
        }
        updateState(key) {
            it.copy(
                status = if (canRetry) TranslationStatus.ERROR else TranslationStatus.UNSUPPORTED,
                sourceTextHash = sourceHash,
                canTranslate = canRetry,
                visible = false,
                progressPercent = null,
                message = message,
            )
        }
    }

    private fun updateState(key: TranslationKey, transform: (NoteTranslationState) -> NoteTranslationState) {
        _states.update { current ->
            val updated = LinkedHashMap(current)
            val previous = updated[key] ?: NoteTranslationState(key)
            updated[key] = transform(previous)
            while (updated.size > MAX_CACHED_NOTES) {
                val eldest = updated.keys.first()
                updated.remove(eldest)
            }
            updated
        }
    }
}

