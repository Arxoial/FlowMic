package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FlowSettings
import com.example.model.PillScale
import com.example.model.PillStyleConfig
import com.example.model.TonePreset
import com.example.model.TriggerMode
import com.example.model.TtsEngine
import com.example.model.VoiceSnippet
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "FlowPreferencesStore"
private const val KEYSTORE_ALIAS = "flowmic_groq_key_aes_v1"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"

private val Context.flowDataStore by preferencesDataStore(name = "flowmic_settings")

/**
 * Lightweight settings-only DataStore.
 * Strictly NEVER stores dictation transcripts or audio history (Ephemeral Mode).
 * When the user opts to remember their Groq API key on-device, it is encrypted with Android Keystore AES-256-GCM.
 */
class FlowPreferencesStore(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder().build()
    private val snippetListAdapter = moshi.adapter<List<VoiceSnippet>>(
        Types.newParameterizedType(List::class.java, VoiceSnippet::class.java)
    )

    private object Keys {
        val ENCRYPTED_GROQ_KEY = stringPreferencesKey("encrypted_groq_key")
        val REMEMBER_KEY = booleanPreferencesKey("remember_key")
        val STT_MODEL = stringPreferencesKey("stt_model")
        val POLISH_MODEL = stringPreferencesKey("polish_model")
        val TTS_MODEL = stringPreferencesKey("tts_model")
        val SMART_POLISH = booleanPreferencesKey("smart_polish")
        val AUTO_READ_ALOUD = booleanPreferencesKey("auto_read_aloud")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val TONE_PRESET = stringPreferencesKey("tone_preset")
        val DICTIONARY_TERMS = stringSetPreferencesKey("dictionary_terms")
        val VOICE_SNIPPETS_JSON = stringPreferencesKey("voice_snippets_json")
        val PILL_X = floatPreferencesKey("pill_x")
        val PILL_Y = floatPreferencesKey("pill_y")
        val PILL_SCALE = stringPreferencesKey("pill_scale")
        val PILL_OPACITY = floatPreferencesKey("pill_opacity")
        val PILL_SNAP_EDGE = booleanPreferencesKey("pill_snap_edge")
        val PILL_TRIGGER_MODE = stringPreferencesKey("pill_trigger_mode")
        val PILL_SHOW_TONE = booleanPreferencesKey("pill_show_tone")
    }

    val settingsFlow: Flow<FlowSettings> = context.flowDataStore.data.map { prefs ->
        val defaultSettings = FlowSettings()
        val snippets = prefs[Keys.VOICE_SNIPPETS_JSON]?.let { json ->
            runCatching { snippetListAdapter.fromJson(json) }.getOrNull()
        } ?: defaultSettings.voiceSnippets

        val dictionary = prefs[Keys.DICTIONARY_TERMS]?.toList()?.sorted()
            ?: defaultSettings.dictionaryTerms

        FlowSettings(
            rememberKeyOnDevice = prefs[Keys.REMEMBER_KEY] ?: false,
            selectedSttModel = prefs[Keys.STT_MODEL] ?: defaultSettings.selectedSttModel,
            selectedPolishModel = prefs[Keys.POLISH_MODEL] ?: defaultSettings.selectedPolishModel,
            selectedTtsModel = prefs[Keys.TTS_MODEL] ?: defaultSettings.selectedTtsModel,
            smartPolishEnabled = prefs[Keys.SMART_POLISH] ?: true,
            autoReadAloud = prefs[Keys.AUTO_READ_ALOUD] ?: false,
            ttsEngine = prefs[Keys.TTS_ENGINE]?.let { name ->
                TtsEngine.entries.firstOrNull { it.name == name }
            } ?: TtsEngine.ANDROID_ON_DEVICE,
            tonePreset = prefs[Keys.TONE_PRESET]?.let { name ->
                TonePreset.entries.firstOrNull { it.name == name }
            } ?: TonePreset.WORK,
            dictionaryTerms = dictionary,
            voiceSnippets = snippets,
            pillStyle = PillStyleConfig(
                normalizedX = prefs[Keys.PILL_X] ?: 0.5f,
                normalizedY = prefs[Keys.PILL_Y] ?: 0.56f,
                scale = prefs[Keys.PILL_SCALE]?.let { name ->
                    PillScale.entries.firstOrNull { it.name == name }
                } ?: PillScale.STANDARD,
                restingOpacity = prefs[Keys.PILL_OPACITY] ?: 0.94f,
                snapToEdge = prefs[Keys.PILL_SNAP_EDGE] ?: true,
                triggerMode = prefs[Keys.PILL_TRIGGER_MODE]?.let { name ->
                    TriggerMode.entries.firstOrNull { it.name == name }
                } ?: TriggerMode.TAP_TO_TOGGLE,
                showToneChipOnPill = prefs[Keys.PILL_SHOW_TONE] ?: true,
            ),
        )
    }

    suspend fun loadSavedGroqApiKey(): String? {
        val prefs = context.flowDataStore.data.first()
        val remember = prefs[Keys.REMEMBER_KEY] ?: false
        val encoded = prefs[Keys.ENCRYPTED_GROQ_KEY] ?: return null
        if (!remember) return null
        return decryptSecret(encoded)
    }

    suspend fun saveGroqKeyPreference(apiKey: String, rememberOnDevice: Boolean) {
        context.flowDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_KEY] = rememberOnDevice
            if (rememberOnDevice && apiKey.isNotBlank()) {
                val encrypted = encryptSecret(apiKey)
                if (encrypted != null) {
                    prefs[Keys.ENCRYPTED_GROQ_KEY] = encrypted
                }
            } else {
                prefs.remove(Keys.ENCRYPTED_GROQ_KEY)
            }
        }
    }

    suspend fun clearSavedGroqKey() {
        context.flowDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_GROQ_KEY)
            prefs[Keys.REMEMBER_KEY] = false
        }
    }

    suspend fun updateSelectedModels(sttModel: String, polishModel: String, ttsModel: String) {
        context.flowDataStore.edit { prefs ->
            prefs[Keys.STT_MODEL] = sttModel
            prefs[Keys.POLISH_MODEL] = polishModel
            prefs[Keys.TTS_MODEL] = ttsModel
        }
    }

    suspend fun updateSmartPolish(enabled: Boolean) {
        context.flowDataStore.edit { it[Keys.SMART_POLISH] = enabled }
    }

    suspend fun updateAutoReadAloud(enabled: Boolean) {
        context.flowDataStore.edit { it[Keys.AUTO_READ_ALOUD] = enabled }
    }

    suspend fun updateTtsEngine(engine: TtsEngine) {
        context.flowDataStore.edit { it[Keys.TTS_ENGINE] = engine.name }
    }

    suspend fun updateTonePreset(tone: TonePreset) {
        context.flowDataStore.edit { it[Keys.TONE_PRESET] = tone.name }
    }

    suspend fun updateDictionary(terms: List<String>) {
        context.flowDataStore.edit { it[Keys.DICTIONARY_TERMS] = terms.toSet() }
    }

    suspend fun updateSnippets(snippets: List<VoiceSnippet>) {
        context.flowDataStore.edit {
            it[Keys.VOICE_SNIPPETS_JSON] = snippetListAdapter.toJson(snippets)
        }
    }

    suspend fun updatePillStyle(style: PillStyleConfig) {
        context.flowDataStore.edit { prefs ->
            prefs[Keys.PILL_X] = style.normalizedX.coerceIn(0f, 1f)
            prefs[Keys.PILL_Y] = style.normalizedY.coerceIn(0.05f, 0.92f)
            prefs[Keys.PILL_SCALE] = style.scale.name
            prefs[Keys.PILL_OPACITY] = style.restingOpacity.coerceIn(0.45f, 1.0f)
            prefs[Keys.PILL_SNAP_EDGE] = style.snapToEdge
            prefs[Keys.PILL_TRIGGER_MODE] = style.triggerMode.name
            prefs[Keys.PILL_SHOW_TONE] = style.showToneChipOnPill
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptSecret(plainText: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.onFailure {
        Log.e(TAG, "Failed to encrypt Groq key via Keystore", it)
    }.getOrNull()

    private fun decryptSecret(encoded: String): String? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= 12) return null
        val iv = combined.copyOfRange(0, 12)
        val ciphertext = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.onFailure {
        Log.e(TAG, "Failed to decrypt Groq key via Keystore", it)
    }.getOrNull()
}
