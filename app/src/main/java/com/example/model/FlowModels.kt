package com.example.model

import com.squareup.moshi.JsonClass

enum class TonePreset(
    val displayName: String,
    val shortBadge: String,
    val description: String,
    val systemPrompt: String,
) {
    CASUAL(
        displayName = "Casual",
        shortBadge = "Casual",
        description = "Natural, relaxed texting style with clean punctuation.",
        systemPrompt = "Clean up this voice transcript into natural, relaxed everyday writing. Remove filler words (um, uh, like, you know), resolve spoken self-corrections cleanly, fix punctuation and capitalization, and keep the speaker's friendly voice intact. Return ONLY the final polished text without quotes or commentary.",
    ),
    WORK(
        displayName = "Work",
        shortBadge = "Work",
        description = "Crisp, clear professional prose for email, Slack, and docs.",
        systemPrompt = "Transform this voice transcript into crisp, polished professional prose suitable for Slack, email, or executive memos. Remove filler words, resolve spoken self-corrections, tighten phrasing, and format cleanly. Return ONLY the final polished text without quotes or commentary.",
    ),
    CODE(
        displayName = "Code",
        shortBadge = "Code",
        description = "Technical precision preserving identifiers, syntax, and terms.",
        systemPrompt = "Clean up this technical voice transcript for engineering notes, PR comments, or IDE prompts. Remove filler words and resolve self-corrections while preserving camelCase, snake_case, API names, CLI flags, and code symbols accurately. Return ONLY the final polished text without quotes or commentary.",
    ),
    RAW(
        displayName = "Raw",
        shortBadge = "Raw",
        description = "Direct Whisper transcript with zero LLM rewriting.",
        systemPrompt = "",
    ),
}

enum class PillScale(val label: String, val scaleFactor: Float) {
    COMPACT("Compact", 0.88f),
    STANDARD("Balanced", 1.0f),
    COMFORT("Comfort", 1.14f),
}

enum class TriggerMode(val label: String, val hint: String) {
    TAP_TO_TOGGLE("Tap to Talk", "Tap once to start, tap again to insert"),
    HOLD_TO_TALK("Hold to Talk", "Press and hold mic, release to insert"),
}

enum class TtsEngine(val label: String, val subtitle: String) {
    ANDROID_ON_DEVICE("On-Device Voice", "Instant zero-latency Android speech playback"),
    GROQ_ORPHEUS("Groq TTS API", "Cloud neural voice using your Groq API key"),
}

enum class ModelCategory {
    WHISPER_STT,
    LLM_POLISH,
    TTS_SPEECH,
}

data class GroqModelInfo(
    val id: String,
    val ownedBy: String,
    val category: ModelCategory,
)

@JsonClass(generateAdapter = true)
data class VoiceSnippet(
    val id: String,
    val trigger: String,
    val expansion: String,
)

data class PillStyleConfig(
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.56f,
    val scale: PillScale = PillScale.STANDARD,
    val restingOpacity: Float = 0.94f,
    val snapToEdge: Boolean = true,
    val triggerMode: TriggerMode = TriggerMode.TAP_TO_TOGGLE,
    val showToneChipOnPill: Boolean = true,
)

data class GroundingSource(
    val title: String,
    val uri: String,
)

data class FactCheckResult(
    val summary: String,
    val verdict: String,
    val sources: List<GroundingSource>,
    val isPlaceholder: Boolean = false,
    val notice: String? = null,
)

data class DeepRefineResult(
    val refinedText: String,
    val highlights: List<String>,
    val isPlaceholder: Boolean = false,
    val notice: String? = null,
)

enum class InsertionMethod(val label: String) {
    NONE("Not inserted"),
    ACCESSIBILITY("Auto-inserted above Gboard"),
    CLIPBOARD("Copied to clipboard"),
    SANDBOX("Ready in ephemeral sandbox"),
}

sealed interface DictationPhase {
    data object Idle : DictationPhase
    data class Listening(val elapsedMs: Long) : DictationPhase
    data object Transcribing : DictationPhase
    data object Polishing : DictationPhase
    data object FactChecking : DictationPhase
    data object DeepRefining : DictationPhase
    data object Speaking : DictationPhase
    data class Error(val message: String) : DictationPhase
}

data class EphemeralDraft(
    val rawTranscript: String = "",
    val polishedText: String = "",
    val appliedTone: TonePreset = TonePreset.WORK,
    val latencyMs: Long = 0L,
    val snippetsExpanded: Int = 0,
    val insertionMethod: InsertionMethod = InsertionMethod.NONE,
    val factCheckResult: FactCheckResult? = null,
    val deepRefineResult: DeepRefineResult? = null,
) {
    val activeText: String
        get() = deepRefineResult?.refinedText?.takeIf { it.isNotBlank() }
            ?: polishedText.takeIf { it.isNotBlank() }
            ?: rawTranscript

    val hasContent: Boolean
        get() = rawTranscript.isNotBlank() || polishedText.isNotBlank()
}

data class FlowSettings(
    val rememberKeyOnDevice: Boolean = false,
    val selectedSttModel: String = "whisper-large-v3-turbo",
    val selectedPolishModel: String = "llama-3.3-70b-versatile",
    val selectedTtsModel: String = "canopylabs/orpheus-v1-english",
    val smartPolishEnabled: Boolean = true,
    val autoReadAloud: Boolean = false,
    val ttsEngine: TtsEngine = TtsEngine.ANDROID_ON_DEVICE,
    val tonePreset: TonePreset = TonePreset.WORK,
    val dictionaryTerms: List<String> = listOf("Wispr Flow", "Groq", "Gboard", "FlowMic"),
    val voiceSnippets: List<VoiceSnippet> = listOf(
        VoiceSnippet("snip_calendar", "my booking link", "https://cal.com/your-handle"),
        VoiceSnippet("snip_signoff", "my sign off", "Best regards,\nSent hands-free with FlowMic"),
    ),
    val pillStyle: PillStyleConfig = PillStyleConfig(),
)
