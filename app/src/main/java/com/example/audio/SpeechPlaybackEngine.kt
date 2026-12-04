package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG = "SpeechPlaybackEngine"

/**
 * Handles optional voice read-aloud playback via either Android on-device TextToSpeech
 * or Groq TTS WAV audio buffers, cleaning up any transient playback buffer immediately.
 */
class SpeechPlaybackEngine(private val context: Context) {

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var androidTts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingUtterance: String? = null
    private var mediaPlayer: MediaPlayer? = null

    private fun ensureAndroidTts() {
        if (androidTts != null) return
        androidTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidTts?.language = Locale.getDefault()
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                    }
                })
                ttsReady = true
                pendingUtterance?.let { text ->
                    pendingUtterance = null
                    speakWithAndroidTts(text)
                }
            } else {
                Log.e(TAG, "Android TextToSpeech initialization failed: status=$status")
                _isSpeaking.value = false
            }
        }
    }

    fun speakWithAndroidTts(text: String) {
        if (text.isBlank()) return
        stop()
        ensureAndroidTts()
        if (!ttsReady) {
            pendingUtterance = text
            _isSpeaking.value = true
            return
        }
        _isSpeaking.value = true
        androidTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun playWavBytes(wavBytes: ByteArray, onError: (String) -> Unit) {
        stop()
        try {
            val ephemeralFile = File.createTempFile("flowmic_tts_", ".wav", context.cacheDir)
            ephemeralFile.writeBytes(wavBytes)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(ephemeralFile.absolutePath)
                setOnCompletionListener {
                    _isSpeaking.value = false
                    ephemeralFile.delete()
                    release()
                    mediaPlayer = null
                }
                setOnErrorListener { mp, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    _isSpeaking.value = false
                    ephemeralFile.delete()
                    mp.release()
                    mediaPlayer = null
                    onError("Audio playback error ($what).")
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _isSpeaking.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play Groq TTS WAV", e)
            _isSpeaking.value = false
            onError(e.localizedMessage ?: "Failed to play speech audio.")
        }
    }

    fun stop() {
        pendingUtterance = null
        runCatching { androidTts?.stop() }
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        runCatching { androidTts?.shutdown() }
        androidTts = null
        ttsReady = false
    }
}
