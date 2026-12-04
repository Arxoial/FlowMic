package com.example.ai

import com.example.model.DeepRefineResult
import com.example.model.FactCheckResult
import com.example.model.GroundingSource
import com.example.model.TonePreset
import kotlinx.coroutines.delay

/**
 * Single AI boundary for Gemini Search Grounding (Fact-Check) and High-Thinking Deep Refinement.
 * Can be backed by Firebase AI Logic (`gemini-4-hydrogen` + Google Search and `gemini-4-carbon` + ThinkingLevel.HIGH)
 * when Firebase is enabled, or by [PlaceholderGeminiRefinementRepository] when Firebase is disabled.
 */
interface GeminiRefinementRepository {
    val requiresFirebaseSetup: Boolean
    suspend fun factCheck(text: String): FactCheckResult
    suspend fun deepRefine(text: String, tone: TonePreset): DeepRefineResult
}

class PlaceholderGeminiRefinementRepository : GeminiRefinementRepository {
    override val requiresFirebaseSetup: Boolean = true

    override suspend fun factCheck(text: String): FactCheckResult {
        delay(450)
        val preview = text.trim().take(110).let { if (text.length > 110) "$it…" else it }
        return FactCheckResult(
            verdict = "Sample Preview (Firebase Disabled)",
            summary = "Sample fact-check for \"$preview\". Enable Firebase AI Logic to verify real-time dates, figures, and names using Gemini Google Search Grounding.",
            sources = listOf(
                GroundingSource(
                    title = "Firebase AI Logic — Grounding with Google Search",
                    uri = "https://firebase.google.com/docs/ai-logic/grounding-google-search",
                ),
            ),
            isPlaceholder = true,
            notice = "Live Gemini Search Grounding requires Firebase AI Logic. Showing sample output.",
        )
    }

    override suspend fun deepRefine(text: String, tone: TonePreset): DeepRefineResult {
        delay(550)
        val cleaned = text.trim().ifBlank { "No active dictation text to refine." }
        val formatted = when (tone) {
            TonePreset.WORK -> "[Sample High-Thinking ${tone.displayName} Draft]\n\nSummary: $cleaned\n\nNext Steps:\n• Confirm timeline and owner.\n• Share final update once reviewed."
            TonePreset.CODE -> "[Sample High-Thinking ${tone.displayName} Draft]\n\nContext: $cleaned\n\nImplementation Notes:\n- Verify edge cases and null safety.\n- Keep background latency minimal."
            TonePreset.CASUAL -> "[Sample High-Thinking ${tone.displayName} Draft]\n\n$cleaned"
            TonePreset.RAW -> "[Sample High-Thinking Draft]\n\n$cleaned"
        }
        return DeepRefineResult(
            refinedText = formatted,
            highlights = listOf(
                "Sample structural restructuring (${tone.displayName} tone)",
                "Connect Firebase AI Logic to run live Gemini High-Thinking refinement",
            ),
            isPlaceholder = true,
            notice = "Live Gemini Deep Thinking Refine requires Firebase AI Logic. Showing sample output.",
        )
    }
}
