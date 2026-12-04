package com.example.network

import android.util.Log
import com.example.model.GroqModelInfo
import com.example.model.ModelCategory
import com.example.model.TonePreset
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

private const val TAG = "GroqRepository"
private const val GROQ_BASE_URL = "https://api.groq.com/openai/v1/"

class GroqRepository {

    private val moshi: Moshi = Moshi.Builder().build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: GroqApiService = Retrofit.Builder()
        .baseUrl(GROQ_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GroqApiService::class.java)

    suspend fun fetchAccountModels(apiKey: String): Result<List<GroqModelInfo>> =
        withContext(Dispatchers.IO) {
            val cleanedKey = apiKey.trim()
            if (cleanedKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Enter your Groq API key to connect."))
            }

            runCatching {
                val response = api.listModels("Bearer $cleanedKey")
                if (!response.isSuccessful) {
                    val code = response.code()
                    val detail = when (code) {
                        401 -> "Invalid Groq API key (HTTP 401). Double-check your key from console.groq.com."
                        429 -> "Groq rate limit reached (HTTP 429). Wait a moment and try again."
                        else -> "Groq API error (HTTP $code): ${response.message()}"
                    }
                    throw IllegalStateException(detail)
                }

                val body = response.body() ?: throw IllegalStateException("Empty response from Groq /models.")
                body.data
                    .filter { it.active }
                    .mapNotNull { dto ->
                        val lower = dto.id.lowercase()
                        val category = when {
                            "whisper" in lower -> ModelCategory.WHISPER_STT
                            "orpheus" in lower || "tts" in lower || "playai" in lower -> ModelCategory.TTS_SPEECH
                            "guard" in lower || "safeguard" in lower || "embed" in lower -> null
                            else -> ModelCategory.LLM_POLISH
                        } ?: return@mapNotNull null

                        GroqModelInfo(
                            id = dto.id,
                            ownedBy = dto.ownedBy,
                            category = category,
                        )
                    }
                    .sortedWith(
                        compareBy<GroqModelInfo> { it.category.ordinal }
                            .thenByDescending { it.id.contains("turbo") || it.id.contains("70b") || it.id.contains("instant") }
                            .thenBy { it.id }
                    )
            }.onFailure {
                Log.e(TAG, "fetchAccountModels failed", it)
            }
        }

    suspend fun transcribeWavAudio(
        apiKey: String,
        wavBytes: ByteArray,
        sttModelId: String,
        dictionaryTerms: List<String>,
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Groq API key is missing."))
        }
        if (wavBytes.size <= 44) {
            return@withContext Result.failure(IllegalStateException("No speech audio captured. Speak closer to the mic."))
        }

        runCatching {
            val audioBody = wavBytes.toRequestBody("audio/wav".toMediaType())
            val filePart = MultipartBody.Part.createFormData("file", "dictation.wav", audioBody)
            val modelBody = sttModelId.toRequestBody("text/plain".toMediaType())
            val formatBody = "json".toRequestBody("text/plain".toMediaType())
            val promptBody = dictionaryTerms
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
                ?.let { "Key vocabulary and names: $it." }
                ?.toRequestBody("text/plain".toMediaType())

            val response = api.transcribeAudio(
                authHeader = "Bearer $cleanedKey",
                file = filePart,
                model = modelBody,
                responseFormat = formatBody,
                prompt = promptBody,
            )

            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string().orEmpty().take(240)
                val msg = when (response.code()) {
                    401 -> "Groq API key rejected (HTTP 401)."
                    404 -> "Selected Whisper model '$sttModelId' is unavailable on your account."
                    429 -> "Groq transcription rate limit hit (HTTP 429)."
                    else -> "Transcription failed (HTTP ${response.code()}): $errBody"
                }
                throw IllegalStateException(msg)
            }

            response.body()?.text?.trim().orEmpty()
        }.onFailure {
            Log.e(TAG, "transcribeWavAudio failed", it)
        }
    }

    suspend fun polishTranscript(
        apiKey: String,
        rawText: String,
        polishModelId: String,
        tone: TonePreset,
        dictionaryTerms: List<String>,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (tone == TonePreset.RAW || rawText.isBlank()) {
            return@withContext Result.success(rawText)
        }
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Groq API key is missing."))
        }

        runCatching {
            val vocabHint = dictionaryTerms
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
                ?.let { " Always preserve these exact spellings when mentioned: $it." }
                .orEmpty()

            val request = GroqChatRequest(
                model = polishModelId,
                messages = listOf(
                    GroqChatMessage(
                        role = "system",
                        content = tone.systemPrompt + vocabHint,
                    ),
                    GroqChatMessage(
                        role = "user",
                        content = rawText,
                    ),
                ),
                temperature = if (tone == TonePreset.CODE) 0.1 else 0.25,
                maxTokens = 1024,
            )

            val response = api.chatCompletion("Bearer $cleanedKey", request)
            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string().orEmpty().take(240)
                throw IllegalStateException("Smart Polish failed (HTTP ${response.code()}): $errBody")
            }

            val polished = response.body()
                ?.choices
                ?.firstOrNull()
                ?.message
                ?.content
                ?.trim()
                .orEmpty()

            polished.ifBlank { rawText }
        }.onFailure {
            Log.e(TAG, "polishTranscript failed", it)
        }
    }

    suspend fun synthesizeSpeechWav(
        apiKey: String,
        text: String,
        ttsModelId: String,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Groq API key is missing."))
        }
        if (text.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Nothing to read aloud."))
        }

        runCatching {
            val request = GroqSpeechRequest(
                model = ttsModelId,
                input = text.take(1200),
                voice = "tara",
                responseFormat = "wav",
            )
            val response = api.synthesizeSpeech("Bearer $cleanedKey", request)
            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string().orEmpty().take(200)
                throw IllegalStateException("Groq TTS failed (HTTP ${response.code()}): $errBody")
            }
            response.body()?.bytes()
                ?: throw IllegalStateException("Groq TTS returned empty audio.")
        }.onFailure {
            Log.e(TAG, "synthesizeSpeechWav failed", it)
        }
    }
}
