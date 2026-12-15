package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "guddu_settings")

enum class AssistantLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val samplePrompt: String
) {
    HINDI("hi-IN", "Hindi", "हिन्दी", "Guddu, मुझे कल सुबह 7 बजे जगाना।"),
    ENGLISH("en-IN", "English", "English", "Hey Guddu, summarize my daily priorities."),
    MARATHI("mr-IN", "Marathi", "मराठी", "Guddu, उद्या सकाळी 8 वाजता आठवण करून दे."),
    BENGALI("bn-IN", "Bengali", "বাংলা", "গুড্ডু, আজকের কাজের তালিকা তৈরি করো।"),
    GUJARATI("gu-IN", "Gujarati", "ગુજરાતી", "ગુડ્ડુ, આજનું હવામાન અને પ્લાન જણાવો."),
    TAMIL("ta-IN", "Tamil", "தமிழ்", "குட்டு, இன்றைய பணிகளை நினைவூட்டு."),
    TELUGU("te-IN", "Telugu", "తెలుగు", "గుడ్డు, నాకు ఒక కొత్త నోట్ సేవ్ చెయ్యి."),
    KANNADA("kn-IN", "Kannada", "ಕನ್ನಡ", "ಗುಡ್ಡು, ನಾಳೆ ಬೆಳಿಗ್ಗೆ 7 ಗಂಟೆಗೆ ಅಲಾರಂ ಇಡು."),
    MALAYALAM("ml-IN", "Malayalam", "മലയാളം", "ഗുഡ്ഡു, ഇന്നത്തെ പ്രധാന കാര്യങ്ങൾ പറയൂ."),
    PUNJABI("pa-IN", "Punjabi", "ਪੰਜਾਬੀ", "ਗੁੱਡੂ, ਮੇਰੇ ਲਈ ਇੱਕ ਰੀਮਾਈਂਡਰ ਸੈੱਟ ਕਰੋ।"),
    URDU("ur-IN", "Urdu", "اردو", "گڈو، مجھے آج کے کاموں کی فہرست بنا دو۔"),
    AUTO("auto", "Auto-Detect", "Auto", "Explain quantum computing in simple words.");

    companion object {
        fun fromCode(code: String?): AssistantLanguage =
            entries.firstOrNull { it.code == code } ?: HINDI
    }
}

enum class VoiceGender(val label: String) {
    FEMALE("Female"),
    MALE("Male");

    companion object {
        fun fromName(name: String?): VoiceGender =
            entries.firstOrNull { it.name == name } ?: FEMALE
    }
}

data class UserSettings(
    val language: AssistantLanguage = AssistantLanguage.HINDI,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val voiceResponsesEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val wakeWordEnabled: Boolean = false,
    val handsFreeMode: Boolean = false,
    val darkTheme: Boolean = true,
    val autoDetectLanguage: Boolean = true
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val VOICE_GENDER = stringPreferencesKey("voice_gender")
        val VOICE_RESPONSES = booleanPreferencesKey("voice_responses_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val HANDS_FREE = booleanPreferencesKey("hands_free_mode")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_DETECT = booleanPreferencesKey("auto_detect_language")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            language = AssistantLanguage.fromCode(prefs[Keys.LANGUAGE]),
            voiceGender = VoiceGender.fromName(prefs[Keys.VOICE_GENDER]),
            voiceResponsesEnabled = prefs[Keys.VOICE_RESPONSES] ?: true,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.8f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: 1.0f).coerceIn(0.6f, 1.5f),
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            handsFreeMode = prefs[Keys.HANDS_FREE] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoDetectLanguage = prefs[Keys.AUTO_DETECT] ?: true
        )
    }

    suspend fun setLanguage(language: AssistantLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setVoiceGender(gender: VoiceGender) {
        context.settingsDataStore.edit { it[Keys.VOICE_GENDER] = gender.name }
    }

    suspend fun setVoiceResponsesEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.VOICE_RESPONSES] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.settingsDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.settingsDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setHandsFreeMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HANDS_FREE] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoDetectLanguage(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_DETECT] = enabled }
    }
}
