package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

private const val TAG = "AudioCaptureEngine"
private const val SAMPLE_RATE = 16_000
private const val WAVEFORM_BAR_COUNT = 18
private const val MAX_RECORDING_BYTES = SAMPLE_RATE * 2 * 180 // 3 minutes max in-memory cap

/**
 * Ultra-lightweight in-memory 16kHz Mono PCM audio recorder.
 * Never writes audio files to disk — encodes a standard RIFF WAV buffer purely in RAM.
 */
class AudioCaptureEngine {

    private val _waveformBars = MutableStateFlow(List(WAVEFORM_BAR_COUNT) { 0.12f })
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    @Volatile
    private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var pcmBuffer = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    fun startRecording(scope: CoroutineScope, onAutoStop: (() -> Unit)? = null): Boolean {
        if (isRecording) return true

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            Log.e(TAG, "Invalid AudioRecord minBufferSize: $minBuffer")
            return false
        }

        val bufferSize = maxOf(minBuffer * 2, 4096)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize AudioRecord", e)
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize")
            recorder.release()
            return false
        }

        audioRecord = recorder
        pcmBuffer = ByteArrayOutputStream(SAMPLE_RATE * 2 * 5)
        isRecording = true
        _elapsedMs.value = 0L
        _waveformBars.value = List(WAVEFORM_BAR_COUNT) { 0.14f }

        recorder.startRecording()
        val startTime = System.currentTimeMillis()

        captureJob = scope.launch(Dispatchers.IO) {
            val readBuffer = ShortArray(1024)
            val byteScratch = ByteArray(readBuffer.size * 2)

            while (isActive && isRecording) {
                val readCount = recorder.read(readBuffer, 0, readBuffer.size)
                if (readCount > 0) {
                    var sumSquares = 0.0
                    var byteIndex = 0
                    for (i in 0 until readCount) {
                        val sample = readBuffer[i].toInt()
                        sumSquares += sample.toDouble() * sample.toDouble()
                        byteScratch[byteIndex++] = (sample and 0xFF).toByte()
                        byteScratch[byteIndex++] = ((sample shr 8) and 0xFF).toByte()
                    }
                    synchronized(pcmBuffer) {
                        if (pcmBuffer.size() + byteIndex <= MAX_RECORDING_BYTES) {
                            pcmBuffer.write(byteScratch, 0, byteIndex)
                        } else {
                            isRecording = false
                            onAutoStop?.invoke()
                        }
                    }

                    val rms = sqrt(sumSquares / readCount).toFloat()
                    val normalized = (rms / 6500f).coerceIn(0.10f, 1.0f)
                    val currentBars = _waveformBars.value
                    val updated = currentBars.drop(1) + normalized
                    _waveformBars.value = updated
                    _elapsedMs.value = System.currentTimeMillis() - startTime
                }
            }
        }
        return true
    }

    suspend fun stopAndBuildWav(): ByteArray {
        isRecording = false
        captureJob?.join()
        captureJob = null

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        _waveformBars.value = List(WAVEFORM_BAR_COUNT) { 0.12f }

        val pcmData = synchronized(pcmBuffer) {
            val bytes = pcmBuffer.toByteArray()
            pcmBuffer.reset()
            bytes
        }
        return encodePcmToWav(pcmData)
    }

    fun cancelRecording() {
        isRecording = false
        captureJob?.cancel()
        captureJob = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        synchronized(pcmBuffer) { pcmBuffer.reset() }
        _waveformBars.value = List(WAVEFORM_BAR_COUNT) { 0.12f }
        _elapsedMs.value = 0L
    }

    private fun encodePcmToWav(pcmData: ByteArray): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = SAMPLE_RATE * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1.toShort()) // AudioFormat = PCM
            putShort(channels.toShort())
            putInt(SAMPLE_RATE)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return header + pcmData
    }
}
