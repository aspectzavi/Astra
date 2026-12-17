package com.envisio.astra.core.config

import android.content.Context
import android.content.SharedPreferences
import com.envisio.astra.domain.model.QuizCaptureMode

class AppConfig(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var nvidiaBaseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    var nvidiaModel: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString(KEY_MODEL, value).apply()

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, API_KEY_PLACEHOLDER) ?: API_KEY_PLACEHOLDER
        set(value) = prefs.edit().putString(KEY_API_KEY, value).apply()

    var ocrLanguage: String
        get() = prefs.getString(KEY_OCR_LANGUAGE, OCR_LATIN) ?: OCR_LATIN
        set(value) = prefs.edit().putString(KEY_OCR_LANGUAGE, value).apply()

    var quizCaptureMode: QuizCaptureMode
        get() = runCatching {
            QuizCaptureMode.valueOf(prefs.getString(KEY_QUIZ_CAPTURE_MODE, QuizCaptureMode.MANUAL.name)!!)
        }.getOrDefault(QuizCaptureMode.MANUAL)
        set(value) = prefs.edit().putString(KEY_QUIZ_CAPTURE_MODE, value.name).apply()

    var studyNotes: String
        get() = prefs.getString(KEY_STUDY_NOTES, "") ?: ""
        set(value) = prefs.edit().putString(KEY_STUDY_NOTES, value).apply()

    val temperature: Double = 0.2
    val maxTokens: Int = 1024
    val connectTimeoutMs: Long = 15000L
    val requestTimeoutMs: Long = 30000L

    fun isApiKeyConfigured(): Boolean {
        val currentKey = apiKey.trim()
        return currentKey.isNotEmpty() && currentKey != API_KEY_PLACEHOLDER
    }

    companion object {
        private const val PREFS_NAME = "astra_app_config"
        private const val KEY_BASE_URL = "nvidia_base_url"
        private const val KEY_MODEL = "nvidia_model"
        private const val KEY_API_KEY = "nvidia_api_key"
        private const val KEY_OCR_LANGUAGE = "ocr_language"
        private const val KEY_QUIZ_CAPTURE_MODE = "quiz_capture_mode"
        private const val KEY_STUDY_NOTES = "study_notes"

        const val OCR_LATIN = "latin"
        const val OCR_CHINESE = "chinese"
        const val OCR_DEVANAGARI = "devanagari"
        const val OCR_JAPANESE = "japanese"
        const val OCR_KOREAN = "korean"

        const val DEFAULT_BASE_URL = "https://integrate.api.nvidia.com/v1/chat/completions"
        const val DEFAULT_MODEL = "nvidia/nemotron-3.5-bolt-e4b"
        const val API_KEY_PLACEHOLDER = "NV_API_KEY_PLACEHOLDER"
    }
}
