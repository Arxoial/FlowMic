package com.example.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

@JsonClass(generateAdapter = true)
data class GroqModelsResponse(
    val data: List<GroqModelDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GroqModelDto(
    val id: String,
    @Json(name = "owned_by") val ownedBy: String = "Groq",
    val active: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class GroqTranscriptionResponse(
    val text: String = "",
)

@JsonClass(generateAdapter = true)
data class GroqChatMessage(
    val role: String,
    val content: String,
)

@JsonClass(generateAdapter = true)
data class GroqChatRequest(
    val model: String,
    val messages: List<GroqChatMessage>,
    val temperature: Double = 0.2,
    @Json(name = "max_tokens") val maxTokens: Int = 1024,
)

@JsonClass(generateAdapter = true)
data class GroqChatChoice(
    val index: Int = 0,
    val message: GroqChatMessage? = null,
)

@JsonClass(generateAdapter = true)
data class GroqChatResponse(
    val choices: List<GroqChatChoice> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GroqSpeechRequest(
    val model: String,
    val input: String,
    val voice: String = "tara",
    @Json(name = "response_format") val responseFormat: String = "wav",
)

interface GroqApiService {

    @GET("models")
    suspend fun listModels(
        @Header("Authorization") authHeader: String,
    ): Response<GroqModelsResponse>

    @Multipart
    @POST("audio/transcriptions")
    suspend fun transcribeAudio(
        @Header("Authorization") authHeader: String,
        @Part file: MultipartBody.Part,
        @Part("model") model: RequestBody,
        @Part("response_format") responseFormat: RequestBody,
        @Part("prompt") prompt: RequestBody? = null,
    ): Response<GroqTranscriptionResponse>

    @POST("chat/completions")
    suspend fun chatCompletion(
        @Header("Authorization") authHeader: String,
        @Body request: GroqChatRequest,
    ): Response<GroqChatResponse>

    @POST("audio/speech")
    suspend fun synthesizeSpeech(
        @Header("Authorization") authHeader: String,
        @Body request: GroqSpeechRequest,
    ): Response<ResponseBody>
}
