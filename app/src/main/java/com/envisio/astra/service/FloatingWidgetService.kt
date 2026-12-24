package com.envisio.astra.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.envisio.astra.AssistantApplication
import com.envisio.astra.MainActivity
import com.envisio.astra.ProjectionPermissionActivity
import com.envisio.astra.capture.MediaProjectionController
import com.envisio.astra.capture.ScreenCaptureProcessor
import com.envisio.astra.core.logging.AppLogger
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.usecase.AnswerScreenTextUseCase
import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.domain.usecase.QuizSessionManager
import com.envisio.astra.ocr.TextRecognitionProcessor
import com.envisio.astra.presentation.state.OverlayState
import com.envisio.astra.study.StudyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class FloatingWidgetService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private lateinit var projectionController: MediaProjectionController
    private lateinit var captureProcessor: ScreenCaptureProcessor
    private lateinit var ocrProcessor: TextRecognitionProcessor
    private lateinit var answerScreenTextUseCase: AnswerScreenTextUseCase
    private lateinit var studyHistoryClient: com.envisio.astra.history.StudyHistoryClient
    private lateinit var studyRepository: StudyRepository
    private lateinit var overlayController: FloatingOverlayController
    private lateinit var quizSessionManager: QuizSessionManager

    private var activeProcessingJob: Job? = null
    private var lastExtractedText: String? = null
    private var lastAiAnswer: String? = null

    override fun onCreate() {
        super.onCreate()
        AppLogger.i(TAG, "FloatingWidgetService onCreate()")

        val container = (applicationContext as AssistantApplication).container
        projectionController = container.mediaProjectionController
        captureProcessor = container.screenCaptureProcessor
        ocrProcessor = container.ocrProcessor
        answerScreenTextUseCase = container.answerScreenTextUseCase
        studyHistoryClient = container.studyHistoryClient
        studyRepository = container.studyRepository
        quizSessionManager = QuizSessionManager(container.appConfig.quizCaptureMode)

        overlayController = FloatingOverlayController(
            context = this,
            onFabClick = {
                if (!overlayController.restoreTouchIfPassThrough()) {
                    val mode = quizSessionManager.session.mode
                    triggerScreenAnalysis(
                        appendToSession = mode == QuizCaptureMode.AUTOMATIC &&
                            quizSessionManager.session.pages.isNotEmpty(),
                        answerImmediately = mode == QuizCaptureMode.MANUAL
                    )
                }
            },
            onRetryClick = { retryAnalysis() },
            onAddPage = { captureAdditionalPage() },
            onAnswerQuiz = { answerCollectedQuiz() },
            onSwitchQuizMode = { switchQuizMode() },
            onFollowUp = { question -> answerFollowUp(question) }
        )
        overlayController.updateCaptureStatus(
            container.appConfig.quizCaptureMode,
            quizSessionManager.session.pages.size
        )

        projectionController.setOnProjectionStoppedListener {
            AppLogger.w(TAG, "MediaProjection stopped. Updating UI state.")
            captureProcessor.releaseSession()
            overlayController.updateState(
                OverlayState.Error("Screen capture permission was revoked.", isRetryable = false)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        AppLogger.i(TAG, "FloatingWidgetService onStartCommand with action: $action")

        when (action) {
            ACTION_START -> {
                intent?.let { extractProjectionData(it) }
                startForegroundWithNotification()
                overlayController.showFloatingWidget()
                if (intent?.getBooleanExtra(EXTRA_CAPTURE_AFTER_START, false) == true) {
                    val mode = quizSessionManager.session.mode
                    triggerScreenAnalysis(
                        appendToSession = mode == QuizCaptureMode.AUTOMATIC &&
                            quizSessionManager.session.pages.isNotEmpty(),
                        answerImmediately = mode == QuizCaptureMode.MANUAL
                    )
                }
            }

            ACTION_PERMISSION_DENIED -> {
                startForegroundWithNotification()
                overlayController.showResultPanel(
                    OverlayState.Error(
                        "Screen capture permission is required to analyze another app.",
                        isRetryable = false
                    )
                )
            }

            ACTION_UPDATE_PROJECTION -> {
                intent?.let { extractProjectionData(it) }
            }

            ACTION_CAPTURE -> {
                val mode = quizSessionManager.session.mode
                triggerScreenAnalysis(
                    appendToSession = mode == QuizCaptureMode.AUTOMATIC &&
                        quizSessionManager.session.pages.isNotEmpty(),
                    answerImmediately = mode == QuizCaptureMode.MANUAL
                )
            }

            ACTION_AUTO_VIEW_CHANGED -> {
                if ((application as AssistantApplication).container.appConfig.quizCaptureMode == QuizCaptureMode.AUTOMATIC) {
                    triggerScreenAnalysis(appendToSession = true, answerImmediately = false)
                }
            }

            ACTION_STOP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun extractProjectionData(intent: Intent) {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != 0 && data != null) {
            projectionController.setProjectionData(resultCode, data)
            AppLogger.i(TAG, "MediaProjection authorization updated.")
        }
    }

    private fun startForegroundWithNotification() {
        val notification = NotificationController.buildForegroundNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val foregroundType = if (projectionController.hasValidAuthorization()) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            startForeground(
                NotificationController.NOTIFICATION_ID,
                notification,
                foregroundType
            )
        } else {
            startForeground(NotificationController.NOTIFICATION_ID, notification)
        }
    }

    private fun requestScreenCapturePermission() {
        val intent = Intent(this, ProjectionPermissionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        }
        startActivity(intent)
    }

    private fun triggerScreenAnalysis(
        appendToSession: Boolean = false,
        answerImmediately: Boolean = true
    ) {
        if (activeProcessingJob?.isActive == true) {
            AppLogger.w(TAG, "Analysis request ignored: previous analysis job is still running.")
            return
        }

        if (!projectionController.hasValidAuthorization()) {
            // Show the scan panel immediately. The transparent permission
            // activity will return here and continue the scan automatically.
            overlayController.beginCapture()
            requestScreenCapturePermission()
            return
        }

        // Do not capture the previous answer panel as part of the next screen.
        // This is especially important when the user scrolls another app and
        // taps Capture Screen from the existing result panel.
        overlayController.hideResultPanel()
        if (!appendToSession) {
            quizSessionManager = QuizSessionManager((application as AssistantApplication).container.appConfig.quizCaptureMode)
            lastExtractedText = null
            lastAiAnswer = null
            overlayController.updateCaptureStatus(quizSessionManager.session.mode, 0)
            overlayController.resetState()
        }

        activeProcessingJob = serviceScope.launch {
            try {
                // Allow the result panel to disappear and the newly opened or
                // scrolled app to finish drawing before taking the frame.
                // A short settling delay prevents the overlay from being
                // captured without adding a noticeable wait before OCR.
                delay(120L)
                AppLogger.i(TAG, "Starting screen capture and analysis flow...")
                val bitmap = captureProcessor.captureCurrentScreen()

                if (bitmap == null) {
                    overlayController.showResultPanel(
                        OverlayState.Error("Failed to capture screen frame.", isRetryable = true)
                    )
                    return@launch
                }

                // The screen is now safely captured, so showing the processing
                // panel cannot contaminate the screenshot being analyzed.
                overlayController.beginCapture()

                val ocrResult = try {
                    ocrProcessor.processImage(bitmap)
                } finally {
                    bitmap.recycle()
                }

                if (ocrResult.isEmpty) {
                    overlayController.failed("No readable text found on screen.", retryable = true)
                    return@launch
                }

                val added = quizSessionManager.addPage(ocrResult.fullText)
                lastExtractedText = quizSessionManager.session.combinedText
                overlayController.updateCaptureStatus(
                    quizSessionManager.session.mode,
                    quizSessionManager.session.pages.size
                )

                if (added) {
                    val page = quizSessionManager.session.pages.last()
                    serviceScope.launch(Dispatchers.IO) {
                        studyHistoryClient.saveScanPage(
                            sessionId = quizSessionManager.session.id,
                            pageNumber = page.number,
                            text = page.text,
                            contentHash = page.contentHash,
                        )
                        studyRepository.saveDocument(
                            kind = StudyRepository.KIND_SCREEN_SCAN,
                            name = "Screen scan page ${page.number}",
                            content = page.text
                        )
                    }
                }

                if (!answerImmediately) {
                    if (!added) {
                        overlayController.collectionFinished(quizSessionManager.session.pages.size)
                        return@launch
                    }
                        overlayController.pageCollected(quizSessionManager.session.pages.size)
                        overlayController.updateState(
                            OverlayState.Success(
                                answer = if (quizSessionManager.session.pages.size >= MAX_AUTOMATIC_PAGES) {
                                "Automatic collection reached the limit. Collected ${quizSessionManager.session.pages.size} pages. Tap Send to ask Astra using all collected pages."
                            } else {
                                "Page ${quizSessionManager.session.pages.size} added. Continue collecting pages or tap Send when finished."
                            },
                            pageCount = quizSessionManager.session.pages.size
                        )
                    )
                    if (quizSessionManager.session.mode == QuizCaptureMode.AUTOMATIC &&
                        quizSessionManager.session.pages.size < MAX_AUTOMATIC_PAGES
                    ) {
                        serviceScope.launch {
                            delay(700L)
                            if (!QuizAccessibilityService.requestScroll()) {
                                val count = quizSessionManager.session.pages.size
                                if (count > 0) {
                                    overlayController.collectionFinished(count)
                                } else {
                                    overlayController.updateState(
                                        OverlayState.Error(
                                            "Automatic collection needs accessibility permission and a scrollable page.",
                                            isRetryable = false,
                                            pageCount = 0
                                        )
                                    )
                                }
                            }
                        }
                    }
                    return@launch
                }

                overlayController.beginAnswer(quizSessionManager.session.pages.size)
                val result = if (quizSessionManager.session.pages.size > 1) {
                    answerScreenTextUseCase.answerQuiz(quizSessionManager.session.pages, quizSessionManager.session.id)
                } else {
                    answerScreenTextUseCase(ocrResult.fullText, quizSessionManager.session.id)
                }
                when (result) {
                    is AppResult.Success -> {
                        lastAiAnswer = result.data.answer
                        studyRepository.saveConversationMessage(
                            quizSessionManager.session.id,
                            "screen_scan",
                            "assistant",
                            result.data.answer
                        )
                        val directScan = answerImmediately &&
                            quizSessionManager.session.mode == QuizCaptureMode.MANUAL
                        overlayController.answerReady(
                            answer = result.data.answer,
                            explanation = result.data.explanation,
                            modelUsed = result.data.modelUsed,
                            pageCount = quizSessionManager.session.pages.size
                        )
                        if (directScan) {
                            // A direct Manual scan is already answered. Keep its
                            // follow-up context, but remove it from the Send queue.
                            quizSessionManager.clear()
                            overlayController.updateCaptureStatus(QuizCaptureMode.MANUAL, 0)
                        }
                    }

                    is AppResult.Error -> {
                        overlayController.failed(result.message, result.isRetryable, quizSessionManager.session.pages.size)
                    }
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Error during screen analysis flow", e)
                overlayController.failed("An unexpected error occurred: ${e.localizedMessage}", retryable = true, pageCount = quizSessionManager.session.pages.size)
            }
        }
    }

    private fun retryAnalysis() {
        val text = lastExtractedText
        if (!text.isNullOrBlank()) {
            overlayController.beginAnswer(quizSessionManager.session.pages.size)
            activeProcessingJob = serviceScope.launch {
                try {
                    val result = answerScreenTextUseCase(text, quizSessionManager.session.id)
                    when (result) {
                        is AppResult.Success -> {
                            lastAiAnswer = result.data.answer
                            overlayController.answerReady(result.data.answer, result.data.explanation, result.data.modelUsed, quizSessionManager.session.pages.size.coerceAtLeast(1))
                        }

                        is AppResult.Error -> {
                            overlayController.failed(result.message, result.isRetryable, quizSessionManager.session.pages.size)
                        }
                    }
                } catch (e: Exception) {
                    AppLogger.e(TAG, "Error during retry analysis flow", e)
                    overlayController.failed(e.localizedMessage ?: "An unexpected error occurred.", retryable = true, pageCount = quizSessionManager.session.pages.size)
                }
            }
        } else {
            triggerScreenAnalysis()
        }
    }

    private fun captureAdditionalPage() {
        if ((application as AssistantApplication).container.appConfig.quizCaptureMode == QuizCaptureMode.AUTOMATIC) {
            if (!QuizAccessibilityService.requestScroll()) {
                val count = quizSessionManager.session.pages.size
                overlayController.updateState(
                    if (count > 0) {
                        OverlayState.Success(
                            "Automatic collection finished. Collected $count page${if (count == 1) "" else "s"}. Tap Send to ask Astra using all collected pages.",
                            pageCount = count
                        )
                    } else {
                        OverlayState.Error(
                            "Automatic mode needs accessibility permission and a scrollable quiz page.",
                            isRetryable = false,
                            pageCount = 0
                        )
                    }
                )
            }
        } else {
            triggerScreenAnalysis(appendToSession = true, answerImmediately = false)
        }
    }

    private fun answerCollectedQuiz() {
        if (quizSessionManager.session.pages.isEmpty()) {
            overlayController.updateState(
                OverlayState.Error(
                    "Capture at least one screen before sending it to Astra.",
                    isRetryable = false,
                    pageCount = 0
                )
            )
            return
        }
        val collectedCount = quizSessionManager.session.pages.size
        overlayController.beginAnswer(collectedCount)
        activeProcessingJob = serviceScope.launch {
            try {
                val result = withTimeout(AI_REQUEST_TIMEOUT_MS) {
                    answerScreenTextUseCase.answerQuiz(
                        quizSessionManager.session.pages,
                        quizSessionManager.session.id
                    )
                }
                when (result) {
                    is AppResult.Success -> {
                        lastAiAnswer = result.data.answer
                        overlayController.answerReady(
                            result.data.answer,
                            result.data.explanation,
                            result.data.modelUsed,
                            collectedCount
                        )
                        // Sending completes this collection. The next Scan starts
                        // a new session and cannot reuse these pages.
                        quizSessionManager.clear()
                        overlayController.updateCaptureStatus(quizSessionManager.session.mode, 0)
                    }
                    is AppResult.Error -> overlayController.failed(result.message, result.isRetryable, collectedCount)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Error answering collected quiz", e)
                overlayController.failed(
                    "Astra could not finish this study answer. Please try again.",
                    retryable = true,
                    pageCount = collectedCount
                )
            }
        }
    }

    private fun answerFollowUp(question: String) {
        if (activeProcessingJob?.isActive == true) return
        overlayController.beginAnswer(quizSessionManager.session.pages.size)
        val context = buildString {
            append(lastExtractedText.orEmpty().ifBlank { "No scan has been captured yet." })
            lastAiAnswer?.takeIf { it.isNotBlank() }?.let {
                append("\n\nLatest Astra answer:\n")
                append(it)
            }
        }
        activeProcessingJob = serviceScope.launch {
            try {
                val result = withTimeout(AI_REQUEST_TIMEOUT_MS) {
                    answerScreenTextUseCase.answerFollowUp(
                        question,
                        context,
                        quizSessionManager.session.id
                    )
                }
                when (result) {
                    is AppResult.Success -> {
                        lastAiAnswer = result.data.answer
                        overlayController.answerReady(
                            result.data.answer,
                            result.data.explanation,
                            result.data.modelUsed,
                            quizSessionManager.session.pages.size.coerceAtLeast(1)
                        )
                    }
                    is AppResult.Error -> overlayController.failed(result.message, result.isRetryable, quizSessionManager.session.pages.size)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Error answering floating assistant follow-up", e)
                overlayController.failed(
                    "Astra could not finish the follow-up. Please try again.",
                    retryable = true,
                    pageCount = quizSessionManager.session.pages.size
                )
            }
        }
    }

    private fun switchQuizMode() {
        val config = (application as AssistantApplication).container.appConfig
        config.quizCaptureMode = if (config.quizCaptureMode == QuizCaptureMode.AUTOMATIC) {
            QuizCaptureMode.MANUAL
        } else {
            QuizCaptureMode.AUTOMATIC
        }
        quizSessionManager.switchMode(config.quizCaptureMode)
        overlayController.updateCaptureStatus(
            config.quizCaptureMode,
            quizSessionManager.session.pages.size
        )
        overlayController.updateState(
            OverlayState.Success(
                answer = if (config.quizCaptureMode == QuizCaptureMode.AUTOMATIC) {
                    "Automatic mode enabled. Capture pages, then tap Send pages to Astra."
                } else {
                    "Manual mode enabled. Capture each page yourself, then tap Send pages to Astra."
                },
                pageCount = quizSessionManager.session.pages.size
            )
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        AppLogger.i(TAG, "FloatingWidgetService onDestroy()")
        serviceScope.cancel()
        overlayController.removeAllOverlays()
        captureProcessor.releaseSession()
        projectionController.stopProjection()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "FloatingWidgetService"

        const val ACTION_START = "com.envisio.astra.action.START"
        const val ACTION_STOP = "com.envisio.astra.action.STOP"
        const val ACTION_CAPTURE = "com.envisio.astra.action.CAPTURE"
        const val ACTION_AUTO_VIEW_CHANGED = "com.envisio.astra.action.AUTO_VIEW_CHANGED"
        const val ACTION_UPDATE_PROJECTION = "com.envisio.astra.action.UPDATE_PROJECTION"
        const val ACTION_PERMISSION_DENIED = "com.envisio.astra.action.PERMISSION_DENIED"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_CAPTURE_AFTER_START = "extra_capture_after_start"
        private const val MAX_AUTOMATIC_PAGES = 20
        private const val AI_REQUEST_TIMEOUT_MS = 120_000L

        fun startService(
            context: Context,
            resultCode: Int? = null,
            resultData: Intent? = null,
            captureAfterStart: Boolean = false
        ) {
            val intent = Intent(context, FloatingWidgetService::class.java).apply {
                action = ACTION_START
                if (resultCode != null && resultData != null) {
                    putExtra(EXTRA_RESULT_CODE, resultCode)
                    putExtra(EXTRA_RESULT_DATA, resultData)
                }
                putExtra(EXTRA_CAPTURE_AFTER_START, captureAfterStart)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun showPermissionDenied(context: Context) {
            val intent = Intent(context, FloatingWidgetService::class.java).apply {
                action = ACTION_PERMISSION_DENIED
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, FloatingWidgetService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
