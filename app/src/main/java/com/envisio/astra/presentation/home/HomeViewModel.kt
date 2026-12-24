package com.envisio.astra.presentation.home

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.envisio.astra.capture.MediaProjectionController
import com.envisio.astra.ai.NvidiaAiClient
import com.envisio.astra.core.config.AppConfig
import com.envisio.astra.service.FloatingWidgetService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.domain.model.QuizFormat
import com.envisio.astra.pdf.PdfDocumentProcessor
import com.envisio.astra.pdf.StudyImageProcessor
import com.envisio.astra.billing.AccessClient
import com.envisio.astra.study.StudyRepository
import com.envisio.astra.analytics.AppEventTracker

class HomeViewModel(
    private val appConfig: AppConfig,
    private val projectionController: MediaProjectionController,
    private val nvidiaAiClient: NvidiaAiClient,
    private val pdfProcessor: PdfDocumentProcessor,
    private val imageProcessor: StudyImageProcessor,
    private val accessClient: AccessClient,
    private val studyRepository: StudyRepository,
    private val eventTracker: AppEventTracker? = null
) : ViewModel() {

    private var pdfText: String = ""
    private var photoText: String = ""

    private val _uiState = MutableStateFlow(HomeUiState(notes = appConfig.studyNotes))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val workspace = studyRepository.loadWorkspace()
            pdfText = workspace.pdfs.joinToString("\n\n") { it.content }
            photoText = workspace.latestPhoto?.content.orEmpty()
            _uiState.update {
                it.copy(
                    notes = workspace.notes,
                    pdfName = workspace.pdfs.firstOrNull()?.name,
                    pdfNames = workspace.pdfs.map { document -> document.name },
                    pdfPageCount = workspace.pdfs.sumOf { document -> document.pageCount },
                    pdfStatus = if (workspace.pdfs.isEmpty()) null else "${workspace.pdfs.size} PDF(s) ready",
                    photoStatus = if (photoText.isBlank()) null else "Study photo ready"
                )
            }
        }
    }

    fun refreshPermissions(context: Context) {
        val overlayGranted = Settings.canDrawOverlays(context)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val screenCaptureAuth = projectionController.hasValidAuthorization()
        val accessibilityEnabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.contains(context.packageName, ignoreCase = true) == true
        val isServiceActive = isServiceRunning(context, FloatingWidgetService::class.java)

        _uiState.update {
            it.copy(
                isOverlayPermissionGranted = overlayGranted,
                isNotificationPermissionGranted = notifGranted,
                isAccessibilityEnabled = accessibilityEnabled,
                isScreenCaptureAuthorized = screenCaptureAuth,
                ocrLanguage = appConfig.ocrLanguage,
                quizCaptureMode = appConfig.quizCaptureMode,
                isServiceRunning = isServiceActive
            )
        }
        refreshAccess()
    }

    fun refreshAccess() {
        viewModelScope.launch {
            _uiState.update { it.copy(isAccessLoading = true) }
            when (val result = accessClient.snapshot()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        accessAllowed = result.data.allowed,
                        accessPlan = result.data.plan,
                        credits = result.data.credits,
                        isAccessLoading = false
                    )
                }
                is AppResult.Error -> _uiState.update { it.copy(isAccessLoading = false) }
            }
        }
    }

    fun selectOcrLanguage(language: String) {
        appConfig.ocrLanguage = language
        _uiState.update { it.copy(ocrLanguage = language) }
    }

    fun selectQuizCaptureMode(mode: QuizCaptureMode) {
        appConfig.quizCaptureMode = mode
        _uiState.update { it.copy(quizCaptureMode = mode) }
    }

    fun requestAccessibilityPermission(context: Context) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun handleProjectionResult(resultCode: Int, data: Intent?, context: Context) {
        if (resultCode == android.app.Activity.RESULT_OK && data != null) {
            projectionController.setProjectionData(resultCode, data)
            FloatingWidgetService.startService(context, resultCode, data)
            refreshPermissions(context)
        } else {
            _uiState.update {
                it.copy(errorMessage = "Screen capture authorization was denied or cancelled.")
            }
        }
    }

    fun startAssistant(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            _uiState.update {
                it.copy(errorMessage = "Allow Astra to display over other apps, then tap Start again.")
            }
            requestOverlayPermission(context)
            return
        }

        // Start the persistent overlay immediately. Screen-capture consent is
        // requested later, only when the floating button is first tapped.
        FloatingWidgetService.startService(context)
        viewModelScope.launch { eventTracker?.track("assistant_started", "study") }
        _uiState.update { it.copy(isServiceRunning = true, errorMessage = null) }
        reconcileServiceState(context)
    }

    fun requestOverlayPermission(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun stopAssistant(context: Context) {
        FloatingWidgetService.stopService(context)
        context.stopService(Intent(context, FloatingWidgetService::class.java))
        projectionController.clearAuthorizationData()
        viewModelScope.launch { eventTracker?.track("assistant_stopped", "study") }
        _uiState.update { it.copy(isServiceRunning = false, isScreenCaptureAuthorized = false) }
        reconcileServiceState(context)
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun isServiceRunning(context: Context, serviceClass: Class<*>): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        for (service in manager.getRunningServices(Int.MAX_VALUE)) {
            if (serviceClass.name == service.service.className) {
                return true
            }
        }
        return false
    }

    fun importPdfs(uris: List<Uri>) {
        val startedAt = System.currentTimeMillis()
        viewModelScope.launch {
            _uiState.update { it.copy(isPdfProcessing = true, pdfStatus = "Reading ${uris.size} PDF(s)…", errorMessage = null) }
            try {
                val documents = uris.map { pdfProcessor.extract(it) }
                pdfText = (pdfText + "\n\n" + documents.joinToString("\n\n") { it.text }).trim()
                documents.forEach { document ->
                    studyRepository.saveDocument(
                        kind = StudyRepository.KIND_PDF,
                        name = document.name,
                        content = document.text,
                        pageCount = document.pageCount
                    )
                }
                val names = _uiState.value.pdfNames + documents.map { it.name }
                _uiState.update {
                    it.copy(
                        isPdfProcessing = false,
                        pdfName = names.firstOrNull(),
                        pdfNames = names,
                        pdfPageCount = it.pdfPageCount + documents.sumOf { document -> document.pageCount },
                        pdfStatus = if (pdfText.isBlank()) "No readable text found." else "${names.size} PDF(s) ready",
                        pdfAnswer = null,
                        practiceQuiz = null
                    )
                }
                eventTracker?.track("pdf_import", "study", "success", durationMs = System.currentTimeMillis() - startedAt, metadata = mapOf("document_count" to documents.size.toString(), "page_count" to documents.sumOf { it.pageCount }.toString()))
            } catch (e: Exception) {
                eventTracker?.track("pdf_import", "study", "failed", durationMs = System.currentTimeMillis() - startedAt, errorCode = "processing_error")
                _uiState.update { it.copy(isPdfProcessing = false, pdfStatus = null, errorMessage = "Could not read this PDF. Please try another file.") }
            }
        }
    }

    fun importPdf(uri: Uri) = importPdfs(listOf(uri))

    fun processStudyPhoto(bitmap: Bitmap) {
        val startedAt = System.currentTimeMillis()
        viewModelScope.launch {
            _uiState.update { it.copy(isPhotoProcessing = true, photoStatus = "Reading study photo…", errorMessage = null) }
            try {
                photoText = imageProcessor.extract(bitmap)
                studyRepository.saveDocument(
                    kind = StudyRepository.KIND_PHOTO,
                    name = "Study photo ${System.currentTimeMillis()}",
                    content = photoText
                )
                _uiState.update { it.copy(isPhotoProcessing = false, photoStatus = if (photoText.isBlank()) "No readable text found." else "Study photo ready") }
                eventTracker?.track("photo_ocr", "study", if (photoText.isBlank()) "failed" else "success", durationMs = System.currentTimeMillis() - startedAt)
            } catch (_: Exception) {
                eventTracker?.track("photo_ocr", "study", "failed", durationMs = System.currentTimeMillis() - startedAt, errorCode = "processing_error")
                _uiState.update { it.copy(isPhotoProcessing = false, errorMessage = "Could not read the study photo.") }
            } finally { bitmap.recycle() }
        }
    }

    fun reportPhotoError(message: String) {
        _uiState.update { it.copy(isPhotoProcessing = false, photoStatus = null, errorMessage = message) }
    }

    fun askAboutPhoto(question: String) {
        if (photoText.isBlank()) { _uiState.update { it.copy(errorMessage = "Take or choose a study photo first.") }; return }
        viewModelScope.launch {
            _uiState.update { it.copy(isPhotoProcessing = true, photoStatus = "Astra is analyzing the photo…") }
            when (val result = nvidiaAiClient.generateAnswer("Answer this question about the photographed study notes: ${question.ifBlank { "Explain the key points." }}\n\nNotes:\n$photoText")) {
                is AppResult.Success -> {
                    studyRepository.saveConversationMessage("photo-${System.currentTimeMillis()}", "photo", "assistant", result.data.answer)
                    _uiState.update { it.copy(isPhotoProcessing = false, photoStatus = "Study photo ready", photoAnswer = result.data.answer) }
                }
                is AppResult.Error -> _uiState.update { it.copy(isPhotoProcessing = false, errorMessage = "Astra could not process the study photo right now.") }
            }
        }
    }

    fun askAboutPdf(question: String) = runPdfPrompt("Answer this question about the study PDF: ${question.ifBlank { "Summarize the key ideas." }}. Be clear and cite relevant page numbers when possible.") { answer ->
        _uiState.update { it.copy(pdfAnswer = answer) }
    }

    fun updateNotes(notes: String) {
        appConfig.studyNotes = notes
        viewModelScope.launch { studyRepository.saveNotes(notes) }
        _uiState.update { it.copy(notes = notes) }
    }

    fun selectQuizFormat(format: QuizFormat) = _uiState.update { it.copy(quizFormat = format) }

    fun generatePracticeQuiz() = runStudyPrompt("Create 8 ${_uiState.value.quizFormat.instruction} from the study material. Include answers and brief explanations. Label every item clearly.") { quiz ->
        viewModelScope.launch {
            studyRepository.saveQuiz("quiz-${System.currentTimeMillis()}", "Practice quiz", _uiState.value.quizFormat.name, quiz)
        }
        _uiState.update { it.copy(practiceQuiz = quiz) }
    }

    fun askTutor(question: String) {
        if (question.isBlank()) { _uiState.update { it.copy(errorMessage = "Ask Astra a study question first.") }; return }
        runStudyPrompt("You are Astra's patient tutor. Teach the student step by step. Do not reveal the final answer immediately; begin with a hint, explain the concept, then ask a short check-for-understanding question. Student question: $question") { answer ->
            _uiState.update { it.copy(tutorAnswer = answer) }
        }
    }

    private fun runPdfPrompt(instruction: String, onSuccess: (String) -> Unit) {
        if (pdfText.isBlank()) { _uiState.update { it.copy(errorMessage = "Import a PDF first.") }; return }
        viewModelScope.launch {
            _uiState.update { it.copy(isPdfProcessing = true, pdfStatus = "Astra is working…") }
            when (val result = nvidiaAiClient.generateAnswer("$instruction\n\nPDF text:\n$pdfText")) {
                is AppResult.Success -> {
                    val sessionId = "pdf-${System.currentTimeMillis()}"
                    studyRepository.saveConversationMessage(sessionId, "pdf", "user", instruction)
                    studyRepository.saveConversationMessage(sessionId, "pdf", "assistant", result.data.answer)
                    onSuccess(result.data.answer)
                    _uiState.update { it.copy(isPdfProcessing = false, pdfStatus = "PDF ready") }
                }
                is AppResult.Error -> _uiState.update { it.copy(isPdfProcessing = false, errorMessage = "Astra could not process the PDF right now.") }
            }
        }
    }

    private fun runStudyPrompt(instruction: String, onSuccess: (String) -> Unit) {
        val source = listOf(pdfText, photoText, _uiState.value.notes).filter { it.isNotBlank() }.joinToString("\n\n")
        if (source.isBlank()) { _uiState.update { it.copy(errorMessage = "Import study material or write notes first.") }; return }
        viewModelScope.launch {
            _uiState.update { it.copy(isPdfProcessing = true, pdfStatus = "Astra is tutoring…", isTutorWorking = true) }
            when (val result = nvidiaAiClient.generateAnswer("$instruction\n\nStudy material:\n$source")) {
                is AppResult.Success -> {
                    val sessionId = "study-${System.currentTimeMillis()}"
                    studyRepository.saveConversationMessage(sessionId, "study", "user", instruction)
                    studyRepository.saveConversationMessage(sessionId, "study", "assistant", result.data.answer)
                    onSuccess(result.data.answer)
                    _uiState.update { it.copy(isPdfProcessing = false, isTutorWorking = false, pdfStatus = "Study material ready") }
                }
                is AppResult.Error -> _uiState.update { it.copy(isPdfProcessing = false, isTutorWorking = false, errorMessage = "Astra could not process the study material right now.") }
            }
        }
    }

    fun pdfExportText(): String = buildString {
        append("Astra PDF study export\n\n")
        append("${_uiState.value.pdfName ?: "PDF"} (${_uiState.value.pdfPageCount} pages)\n\n")
        if (_uiState.value.pdfNames.size > 1) append("Documents:\n${_uiState.value.pdfNames.joinToString("\n")}\n\n")
        append(pdfText)
        if (_uiState.value.notes.isNotBlank()) append("\n\nNOTES\n${_uiState.value.notes}")
        _uiState.value.pdfAnswer?.let { append("\n\nASK ASTRA\n$it") }
        _uiState.value.practiceQuiz?.let { append("\n\nPRACTICE QUIZ\n$it") }
        _uiState.value.photoAnswer?.let { append("\n\nSTUDY PHOTO ANSWER\n$it") }
    }

    private fun reconcileServiceState(context: Context) {
        viewModelScope.launch {
            delay(350L)
            refreshPermissions(context)
        }
    }

    class Factory(
        private val appConfig: AppConfig,
        private val projectionController: MediaProjectionController,
        private val nvidiaAiClient: NvidiaAiClient,
        private val pdfProcessor: PdfDocumentProcessor,
        private val imageProcessor: StudyImageProcessor,
        private val accessClient: AccessClient,
        private val studyRepository: StudyRepository,
        private val eventTracker: AppEventTracker? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(appConfig, projectionController, nvidiaAiClient, pdfProcessor, imageProcessor, accessClient, studyRepository, eventTracker) as T
        }
    }
}
