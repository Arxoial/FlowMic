package com.example.session

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.ai.GeminiRefinementRepository
import com.example.ai.PlaceholderGeminiRefinementRepository
import com.example.audio.AudioCaptureEngine
import com.example.audio.SpeechPlaybackEngine
import com.example.data.FlowPreferencesStore
import com.example.model.DictationPhase
import com.example.model.EphemeralDraft
import com.example.model.FlowSettings
import com.example.model.GroqModelInfo
import com.example.model.InsertionMethod
import com.example.model.ModelCategory
import com.example.model.PillStyleConfig
import com.example.model.TonePreset
import com.example.model.TtsEngine
import com.example.model.VoiceSnippet
import com.example.network.GroqRepository
import com.example.service.FlowMicAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "FlowSessionCoordinator"

/**
 * Lightweight singleton coordinator binding the Foreground Service, Floating Pill overlay,
 * Accessibility auto-insert bridge, and main Compose Studio together.
 * All dictated transcripts live strictly in RAM (Ephemeral Mode) and are never written to disk.
 */
object FlowSessionCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var prefsStore: FlowPreferencesStore? = null
    private var playbackEngine: SpeechPlaybackEngine? = null

    private val groqRepository = GroqRepository()
    private val audioEngine = AudioCaptureEngine()
    val geminiRepository: GeminiRefinementRepository = PlaceholderGeminiRefinementRepository()

    private val _groqApiKey = MutableStateFlow("")
    val groqApiKey: StateFlow<String> = _groqApiKey.asStateFlow()

    private val _isConnectingKey = MutableStateFlow(false)
    val isConnectingKey: StateFlow<Boolean> = _isConnectingKey.asStateFlow()

    private val _isKeyVerified = MutableStateFlow(false)
    val isKeyVerified: StateFlow<Boolean> = _isKeyVerified.asStateFlow()

    private val _keyError = MutableStateFlow<String?>(null)
    val keyError: StateFlow<String?> = _keyError.asStateFlow()

    private val _availableModels = MutableStateFlow<List<GroqModelInfo>>(emptyList())
    val availableModels: StateFlow<List<GroqModelInfo>> = _availableModels.asStateFlow()

    private val _settings = MutableStateFlow(FlowSettings())
    val settings: StateFlow<FlowSettings> = _settings.asStateFlow()

    private val _phase = MutableStateFlow<DictationPhase>(DictationPhase.Idle)
    val phase: StateFlow<DictationPhase> = _phase.asStateFlow()

    private val _draft = MutableStateFlow(EphemeralDraft())
    val draft: StateFlow<EphemeralDraft> = _draft.asStateFlow()

    val waveformBars: StateFlow<List<Float>> = audioEngine.waveformBars

    private val _isFloatingPillRunning = MutableStateFlow(false)
    val isFloatingPillRunning: StateFlow<Boolean> = _isFloatingPillRunning.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private var initialized = false
    private var elapsedObserverJob: Job? = null
    private var insertIntoExternalAppOnFinish = true

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val ctx = context.applicationContext
        appContext = ctx
        val store = FlowPreferencesStore(ctx)
        prefsStore = store
        val player = SpeechPlaybackEngine(ctx)
        playbackEngine = player

        scope.launch {
            store.settingsFlow.collect { loaded ->
                _settings.value = loaded
            }
        }
        scope.launch {
            player.isSpeaking.collect { speaking ->
                _isSpeaking.value = speaking
                if (!speaking && _phase.value is DictationPhase.Speaking) {
                    _phase.value = DictationPhase.Idle
                }
            }
        }
        scope.launch {
            val savedKey = store.loadSavedGroqApiKey()
            if (!savedKey.isNullOrBlank()) {
                _groqApiKey.value = savedKey
                verifyAndConnectKey(savedKey, rememberOnDevice = true)
            }
        }
    }

    fun setFloatingPillRunning(running: Boolean) {
        _isFloatingPillRunning.value = running
        if (!running) {
            audioEngine.cancelRecording()
            playbackEngine?.stop()
            if (_phase.value is DictationPhase.Listening || _phase.value is DictationPhase.Speaking) {
                _phase.value = DictationPhase.Idle
            }
        }
    }

    fun verifyAndConnectKey(apiKey: String, rememberOnDevice: Boolean) {
        val trimmed = apiKey.trim()
        _groqApiKey.value = trimmed
        _keyError.value = null
        if (trimmed.isEmpty()) {
            _keyError.value = "Paste your Groq API key (starts with gsk_)."
            return
        }

        scope.launch {
            _isConnectingKey.value = true
            val result = groqRepository.fetchAccountModels(trimmed)
            _isConnectingKey.value = false

            result.onSuccess { models ->
                _availableModels.value = models
                _isKeyVerified.value = true
                _keyError.value = null
                prefsStore?.saveGroqKeyPreference(trimmed, rememberOnDevice)

                // Pick valid defaults from user's actual Groq account models
                val current = _settings.value
                val sttModels = models.filter { it.category == ModelCategory.WHISPER_STT }
                val llmModels = models.filter { it.category == ModelCategory.LLM_POLISH }
                val ttsModels = models.filter { it.category == ModelCategory.TTS_SPEECH }

                val chosenStt = sttModels.firstOrNull { it.id == current.selectedSttModel }?.id
                    ?: sttModels.firstOrNull { it.id.contains("turbo") }?.id
                    ?: sttModels.firstOrNull()?.id
                    ?: current.selectedSttModel

                val chosenLlm = llmModels.firstOrNull { it.id == current.selectedPolishModel }?.id
                    ?: llmModels.firstOrNull { it.id.contains("llama-3.3-70b") }?.id
                    ?: llmModels.firstOrNull { it.id.contains("8b-instant") }?.id
                    ?: llmModels.firstOrNull()?.id
                    ?: current.selectedPolishModel

                val chosenTts = ttsModels.firstOrNull { it.id == current.selectedTtsModel }?.id
                    ?: ttsModels.firstOrNull()?.id
                    ?: current.selectedTtsModel

                prefsStore?.updateSelectedModels(chosenStt, chosenLlm, chosenTts)
                showToast("Connected • ${models.size} Groq models ready")
            }.onFailure { err ->
                _isKeyVerified.value = false
                _keyError.value = err.message ?: "Unable to connect to Groq API."
            }
        }
    }

    fun refreshModels() {
        val key = _groqApiKey.value
        if (key.isNotBlank()) {
            verifyAndConnectKey(key, _settings.value.rememberKeyOnDevice)
        }
    }

    fun disconnectSession() {
        audioEngine.cancelRecording()
        playbackEngine?.stop()
        _groqApiKey.value = ""
        _isKeyVerified.value = false
        _availableModels.value = emptyList()
        _draft.value = EphemeralDraft()
        _phase.value = DictationPhase.Idle
        _keyError.value = null
        scope.launch {
            prefsStore?.clearSavedGroqKey()
        }
        showToast("Session disconnected and RAM cleared")
    }

    fun startListening(insertIntoExternalApp: Boolean) {
        if (_groqApiKey.value.isBlank()) {
            _phase.value = DictationPhase.Error("Connect your Groq API key in FlowMic first.")
            return
        }
        if (_phase.value is DictationPhase.Listening) return

        playbackEngine?.stop()
        insertIntoExternalAppOnFinish = insertIntoExternalApp

        val started = audioEngine.startRecording(scope) {
            scope.launch { stopListeningAndProcess() }
        }
        if (!started) {
            _phase.value = DictationPhase.Error("Microphone unavailable. Grant RECORD_AUDIO permission.")
            return
        }

        triggerHapticTick()
        _phase.value = DictationPhase.Listening(0L)
        elapsedObserverJob?.cancel()
        elapsedObserverJob = scope.launch {
            audioEngine.elapsedMs.collect { ms ->
                if (_phase.value is DictationPhase.Listening) {
                    _phase.value = DictationPhase.Listening(ms)
                }
            }
        }
    }

    fun cancelListening() {
        elapsedObserverJob?.cancel()
        audioEngine.cancelRecording()
        _phase.value = DictationPhase.Idle
        showToast("Dictation cancelled")
    }

    fun stopListeningAndProcess() {
        if (_phase.value !is DictationPhase.Listening) return
        elapsedObserverJob?.cancel()
        triggerHapticTick()

        scope.launch {
            val startMs = System.currentTimeMillis()
            _phase.value = DictationPhase.Transcribing

            val wavBytes = audioEngine.stopAndBuildWav()
            val currentSettings = _settings.value
            val key = _groqApiKey.value

            val sttResult = groqRepository.transcribeWavAudio(
                apiKey = key,
                wavBytes = wavBytes,
                sttModelId = currentSettings.selectedSttModel,
                dictionaryTerms = currentSettings.dictionaryTerms,
            )

            val rawTranscript = sttResult.getOrElse { err ->
                _phase.value = DictationPhase.Error(err.message ?: "Transcription failed.")
                return@launch
            }

            if (rawTranscript.isBlank()) {
                _phase.value = DictationPhase.Error("Didn't catch any speech. Try speaking clearly.")
                return@launch
            }

            val (afterSnippets, expandedCount) = applyVoiceSnippets(rawTranscript, currentSettings.voiceSnippets)

            val finalText = if (currentSettings.smartPolishEnabled && currentSettings.tonePreset != TonePreset.RAW) {
                _phase.value = DictationPhase.Polishing
                groqRepository.polishTranscript(
                    apiKey = key,
                    rawText = afterSnippets,
                    polishModelId = currentSettings.selectedPolishModel,
                    tone = currentSettings.tonePreset,
                    dictionaryTerms = currentSettings.dictionaryTerms,
                ).getOrElse { err ->
                    Log.w(TAG, "Smart polish failed, falling back to Whisper transcript: ${err.message}")
                    afterSnippets
                }
            } else {
                afterSnippets
            }

            val latencyMs = System.currentTimeMillis() - startMs
            val insertionMethod = deliverText(finalText, insertIntoExternalAppOnFinish)

            _draft.value = EphemeralDraft(
                rawTranscript = rawTranscript,
                polishedText = finalText,
                appliedTone = currentSettings.tonePreset,
                latencyMs = latencyMs,
                snippetsExpanded = expandedCount,
                insertionMethod = insertionMethod,
                factCheckResult = null,
                deepRefineResult = null,
            )
            _phase.value = DictationPhase.Idle

            when (insertionMethod) {
                InsertionMethod.ACCESSIBILITY -> showToast("Inserted above Gboard (${latencyMs}ms)")
                InsertionMethod.CLIPBOARD -> showToast("Copied to clipboard — tap paste in Gboard")
                InsertionMethod.SANDBOX -> showToast("Dictated in ${latencyMs}ms")
                InsertionMethod.NONE -> Unit
            }

            if (currentSettings.autoReadAloud) {
                readAloud(finalText)
            }
        }
    }

    fun insertActiveDraftIntoApp() {
        val text = _draft.value.activeText
        if (text.isBlank()) {
            showToast("No active dictation to insert")
            return
        }
        val method = deliverText(text, insertIntoExternalApp = true)
        _draft.update { it.copy(insertionMethod = method) }
        if (method == InsertionMethod.ACCESSIBILITY) {
            showToast("Inserted directly into focused input")
        } else {
            showToast("Copied to clipboard — paste in Gboard")
        }
    }

    fun copyActiveDraftToClipboard() {
        val text = _draft.value.activeText
        if (text.isBlank()) return
        val ctx = appContext ?: return
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("FlowMic Dictation", text))
        triggerHapticTick()
        showToast("Copied to clipboard")
    }

    fun updateSandboxDraftManually(text: String) {
        _draft.update { current ->
            current.copy(
                rawTranscript = if (current.rawTranscript.isBlank()) text else current.rawTranscript,
                polishedText = text,
                deepRefineResult = null,
                factCheckResult = null,
            )
        }
    }

    fun wipeEphemeralDraft() {
        playbackEngine?.stop()
        _draft.value = EphemeralDraft()
        if (_phase.value is DictationPhase.Error) {
            _phase.value = DictationPhase.Idle
        }
        showToast("Ephemeral session wiped")
    }

    fun runFactCheckOnActiveDraft() {
        val text = _draft.value.activeText
        if (text.isBlank()) {
            showToast("Dictate or type a draft first to fact-check")
            return
        }
        scope.launch {
            _phase.value = DictationPhase.FactChecking
            runCatching {
                geminiRepository.factCheck(text)
            }.onSuccess { result ->
                _draft.update { it.copy(factCheckResult = result) }
                _phase.value = DictationPhase.Idle
            }.onFailure { err ->
                _phase.value = DictationPhase.Error(err.message ?: "Fact-check failed.")
            }
        }
    }

    fun runDeepRefineOnActiveDraft() {
        val text = _draft.value.activeText
        if (text.isBlank()) {
            showToast("Dictate or type a draft first to refine")
            return
        }
        scope.launch {
            _phase.value = DictationPhase.DeepRefining
            runCatching {
                geminiRepository.deepRefine(text, _settings.value.tonePreset)
            }.onSuccess { result ->
                _draft.update { it.copy(deepRefineResult = result) }
                _phase.value = DictationPhase.Idle
            }.onFailure { err ->
                _phase.value = DictationPhase.Error(err.message ?: "Deep refine failed.")
            }
        }
    }

    fun readAloud(textOverride: String? = null) {
        val text = (textOverride ?: _draft.value.activeText).trim()
        if (text.isBlank()) {
            showToast("Nothing to read aloud")
            return
        }
        val currentSettings = _settings.value
        val player = playbackEngine ?: return

        if (currentSettings.ttsEngine == TtsEngine.ANDROID_ON_DEVICE || _groqApiKey.value.isBlank()) {
            _phase.value = DictationPhase.Speaking
            player.speakWithAndroidTts(text)
            return
        }

        scope.launch {
            _phase.value = DictationPhase.Speaking
            val audioResult = groqRepository.synthesizeSpeechWav(
                apiKey = _groqApiKey.value,
                text = text,
                ttsModelId = currentSettings.selectedTtsModel,
            )
            audioResult.onSuccess { wavBytes ->
                player.playWavBytes(wavBytes) { errMsg ->
                    _phase.value = DictationPhase.Idle
                    showToast("$errMsg Falling back to device voice.")
                    player.speakWithAndroidTts(text)
                }
            }.onFailure { err ->
                Log.w(TAG, "Groq TTS failed, falling back to Android TTS: ${err.message}")
                showToast("Groq TTS unavailable — using device voice")
                player.speakWithAndroidTts(text)
            }
        }
    }

    fun stopSpeaking() {
        playbackEngine?.stop()
        if (_phase.value is DictationPhase.Speaking) {
            _phase.value = DictationPhase.Idle
        }
    }

    fun clearError() {
        if (_phase.value is DictationPhase.Error) {
            _phase.value = DictationPhase.Idle
        }
    }

    fun clearToast() {
        _statusToast.value = null
    }

    // --- Preference Updates (Non-Transcript Settings Only) ---

    fun selectSttModel(modelId: String) {
        val current = _settings.value
        scope.launch {
            prefsStore?.updateSelectedModels(modelId, current.selectedPolishModel, current.selectedTtsModel)
        }
    }

    fun selectPolishModel(modelId: String) {
        val current = _settings.value
        scope.launch {
            prefsStore?.updateSelectedModels(current.selectedSttModel, modelId, current.selectedTtsModel)
        }
    }

    fun selectTtsModel(modelId: String) {
        val current = _settings.value
        scope.launch {
            prefsStore?.updateSelectedModels(current.selectedSttModel, current.selectedPolishModel, modelId)
        }
    }

    fun setSmartPolishEnabled(enabled: Boolean) {
        scope.launch { prefsStore?.updateSmartPolish(enabled) }
    }

    fun setAutoReadAloud(enabled: Boolean) {
        scope.launch { prefsStore?.updateAutoReadAloud(enabled) }
    }

    fun setTtsEngine(engine: TtsEngine) {
        scope.launch { prefsStore?.updateTtsEngine(engine) }
    }

    fun setTonePreset(tone: TonePreset) {
        scope.launch { prefsStore?.updateTonePreset(tone) }
    }

    fun cycleTonePreset() {
        val entries = TonePreset.entries
        val nextIndex = (entries.indexOf(_settings.value.tonePreset) + 1) % entries.size
        setTonePreset(entries[nextIndex])
        triggerHapticTick()
    }

    fun addDictionaryTerm(term: String) {
        val cleaned = term.trim()
        if (cleaned.isEmpty()) return
        val updated = (_settings.value.dictionaryTerms + cleaned).distinct().sorted()
        scope.launch { prefsStore?.updateDictionary(updated) }
    }

    fun removeDictionaryTerm(term: String) {
        val updated = _settings.value.dictionaryTerms.filterNot { it == term }
        scope.launch { prefsStore?.updateDictionary(updated) }
    }

    fun addVoiceSnippet(trigger: String, expansion: String) {
        val cleanTrigger = trigger.trim()
        val cleanExpansion = expansion.trim()
        if (cleanTrigger.isEmpty() || cleanExpansion.isEmpty()) return
        val updated = _settings.value.voiceSnippets + VoiceSnippet(
            id = UUID.randomUUID().toString(),
            trigger = cleanTrigger,
            expansion = cleanExpansion,
        )
        scope.launch { prefsStore?.updateSnippets(updated) }
    }

    fun removeVoiceSnippet(id: String) {
        val updated = _settings.value.voiceSnippets.filterNot { it.id == id }
        scope.launch { prefsStore?.updateSnippets(updated) }
    }

    fun updatePillStyle(transform: (PillStyleConfig) -> PillStyleConfig) {
        val updated = transform(_settings.value.pillStyle)
        _settings.update { it.copy(pillStyle = updated) }
        scope.launch { prefsStore?.updatePillStyle(updated) }
    }

    // --- Internal Helpers ---

    private fun applyVoiceSnippets(
        input: String,
        snippets: List<VoiceSnippet>,
    ): Pair<String, Int> {
        var result = input
        var count = 0
        for (snippet in snippets) {
            if (snippet.trigger.isBlank()) continue
            val regex = Regex("\\b${Regex.escape(snippet.trigger)}\\b", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(result)) {
                result = regex.replace(result, Regex.escapeReplacement(snippet.expansion))
                count++
            }
        }
        return result to count
    }

    private fun deliverText(text: String, insertIntoExternalApp: Boolean): InsertionMethod {
        val ctx = appContext ?: return InsertionMethod.SANDBOX
        if (!insertIntoExternalApp) {
            return InsertionMethod.SANDBOX
        }
        val insertedViaA11y = FlowMicAccessibilityService.insertTextIntoActiveField(ctx, text)
        if (insertedViaA11y) {
            triggerHapticTick()
            return InsertionMethod.ACCESSIBILITY
        }
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("FlowMic Dictation", text))
        triggerHapticTick()
        return InsertionMethod.CLIPBOARD
    }

    private fun showToast(message: String) {
        _statusToast.value = message
        scope.launch {
            delay(3200)
            if (_statusToast.value == message) {
                _statusToast.value = null
            }
        }
    }

    private fun triggerHapticTick() {
        val ctx = appContext ?: return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(18L)
            }
        }
    }
}
