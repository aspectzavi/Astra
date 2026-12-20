package com.envisio.astra.presentation.home

import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.domain.model.QuizFormat

data class HomeUiState(
    val isOverlayPermissionGranted: Boolean = false,
    val isNotificationPermissionGranted: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isScreenCaptureAuthorized: Boolean = false,
    val isApiKeyConfigured: Boolean = false,
    val apiKeyInput: String = "",
    val selectedModel: String = "",
    val ocrLanguage: String = "latin",
    val quizCaptureMode: QuizCaptureMode = QuizCaptureMode.MANUAL,
    val availableModels: List<String> = emptyList(),
    val isLoadingModels: Boolean = false,
    val isServiceRunning: Boolean = false,
    val accessAllowed: Boolean = false,
    val accessPlan: String = "free_trial",
    val credits: Int = 0,
    val isAccessLoading: Boolean = false,
    val pdfName: String? = null,
    val pdfNames: List<String> = emptyList(),
    val pdfPageCount: Int = 0,
    val isPdfProcessing: Boolean = false,
    val pdfStatus: String? = null,
    val pdfAnswer: String? = null,
    val practiceQuiz: String? = null,
    val notes: String = "",
    val quizFormat: QuizFormat = QuizFormat.MIXED,
    val tutorAnswer: String? = null,
    val isTutorWorking: Boolean = false,
    val isPhotoProcessing: Boolean = false,
    val photoStatus: String? = null,
    val photoAnswer: String? = null,
    val errorMessage: String? = null
)
