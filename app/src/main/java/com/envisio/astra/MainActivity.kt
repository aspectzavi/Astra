package com.envisio.astra

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.graphics.BitmapFactory
import android.net.Uri
import android.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.envisio.astra.presentation.home.HomeScreen
import com.envisio.astra.presentation.home.HomeViewModel
import com.envisio.astra.auth.AuthRepository
import com.envisio.astra.auth.AuthScreen
import com.envisio.astra.auth.AuthViewModel
import com.envisio.astra.auth.SupabaseClientProvider
import io.github.jan.supabase.auth.handleDeeplinks
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.envisio.astra.core.update.AstraRelease
import com.envisio.astra.core.update.AstraUpdateManifest
import com.envisio.astra.navigation.AstraNavigator
import com.envisio.astra.navigation.AstraRoute

class MainActivity : ComponentActivity() {

    private val updatePrefs by lazy {
        getSharedPreferences("astra_updates", Context.MODE_PRIVATE)
    }

    private lateinit var viewModel: HomeViewModel
    private lateinit var authViewModel: AuthViewModel
    private val navigator by lazy { AstraNavigator(this) }
    private var presenceJob: Job? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissions(this)
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleProjectionResult(result.resultCode, result.data, this)
    }

    private val pdfPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importPdfs(uris) }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            runCatching { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            loadStudyImage(it)
        }
    }

    private var pendingCameraUri: Uri? = null
    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { captured ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (captured && uri != null) loadStudyImage(uri) else viewModel.reportPhotoError("Camera capture was cancelled.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.data != null) {
            SupabaseClientProvider.client.handleDeeplinks(intent)
        }

        checkForUpdates(force = true)
        val container = (application as AssistantApplication).container
        val factory = HomeViewModel.Factory(
            container.appConfig,
            container.mediaProjectionController,
            container.nvidiaAiClient,
            container.pdfDocumentProcessor,
            container.studyImageProcessor,
            container.accessClient,
            container.studyRepository,
            container.eventTracker
        )
        viewModel = ViewModelProvider(this, factory)[HomeViewModel::class.java]
        handleImportedBookIntent(intent)
        authViewModel = ViewModelProvider(
            this,
            AuthViewModel.Factory(AuthRepository())
        )[AuthViewModel::class.java]
        if (intent?.data != null && isRecoveryIntent(intent)) {
            authViewModel.startPasswordUpdate()
        }

        if (intent?.action == ACTION_REQUEST_PROJECTION) {
            launchScreenCaptureRequest()
        }

        setContent {
            val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
            val authState = authViewModel.uiState.collectAsStateWithLifecycle().value

            if (authState.isAuthenticated && authState.isEmailVerified &&
                !authState.isPasswordRecovery && !authState.isPasswordUpdate
            ) {
                navigator.currentEmail = authState.email
                HomeScreen(
                    uiState = uiState,
                    authEmail = authState.email,
                    onSignOut = { authViewModel.signOut() },
                    onStartAssistant = { viewModel.startAssistant(this) },
                    onStopAssistant = { viewModel.stopAssistant(this) },
                    onRequestOverlayPermission = { viewModel.requestOverlayPermission(this) },
                    onRequestNotificationPermission = { requestNotificationPermission() },
                    onSelectOcrLanguage = { language -> viewModel.selectOcrLanguage(language) },
                    onSelectQuizCaptureMode = { mode -> viewModel.selectQuizCaptureMode(mode) },
                    onRequestAccessibilityPermission = { viewModel.requestAccessibilityPermission(this) },
                    onClearError = { viewModel.clearError() },
                    onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    onPickStudyImage = { imagePickerLauncher.launch(arrayOf("image/*")) },
                    onTakeStudyPhoto = { launchCamera() },
                    onAskAboutPhoto = { question -> viewModel.askAboutPhoto(question) },
                    onAskAboutPdf = { question -> viewModel.askAboutPdf(question) },
                    onGeneratePracticeQuiz = { viewModel.generatePracticeQuiz() },
                    onSelectQuizFormat = { format -> viewModel.selectQuizFormat(format) },
                    onAskTutor = { question -> viewModel.askTutor(question) },
                    onUpdateNotes = { notes -> viewModel.updateNotes(notes) },
                    onExportPdf = { exportPdf(viewModel.pdfExportText()) },
                    onResetPassword = { authViewModel.sendPasswordReset(authState.email) }
                    ,onOpenSettings = { navigator.open(AstraRoute.Settings) }
                    ,onOpenPayments = { navigator.open(AstraRoute.Payments(authState.email)) }
                    ,onOpenProfile = { navigator.open(AstraRoute.Profile) }
                    ,onOpenAbout = { navigator.open(AstraRoute.About) }
                    ,onOpenHistory = { navigator.open(AstraRoute.History) }
                    ,onOpenBooks = { navigator.open(AstraRoute.Books) }
                    ,onOpenDictionary = { navigator.open(AstraRoute.Dictionary) }
                    ,onOpenAudioBooks = { navigator.open(AstraRoute.AudioBooks) }
                    ,onOpenResearch = { navigator.open(AstraRoute.Research) }
                )
            } else {
                AuthScreen(
                    state = authState,
                    onSignIn = { email, password -> authViewModel.signIn(email, password) },
                    onSignUp = { email, password, firstName, lastName, phone ->
                        authViewModel.signUp(email, password, firstName, lastName, phone)
                    },
                    onResendVerification = { authViewModel.resendVerification() },
                    onForgotPassword = { email -> authViewModel.sendPasswordReset(email) },
                    onUpdatePassword = { password -> authViewModel.updatePassword(password) },
                    onStartPasswordRecovery = { authViewModel.startPasswordRecovery() },
                    onCancelPasswordRecovery = { authViewModel.cancelPasswordRecovery() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions(this)
        checkForUpdates(force = false)
        startPresenceHeartbeat()
    }

    override fun onPause() {
        presenceJob?.cancel()
        presenceJob = null
        super.onPause()
    }

    private fun startPresenceHeartbeat() {
        presenceJob?.cancel()
        presenceJob = lifecycleScope.launch {
            while (true) {
                if (authViewModel.uiState.value.isAuthenticated && authViewModel.uiState.value.isEmailVerified) {
                    (application as AssistantApplication).container.accessClient.recordPresence()
                }
                delay(PRESENCE_INTERVAL_MS)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.data != null) {
            SupabaseClientProvider.client.handleDeeplinks(intent)
            if (isRecoveryIntent(intent)) {
                authViewModel.startPasswordUpdate()
                authViewModel.clearMessages()
            }
        }
        if (intent.action == ACTION_REQUEST_PROJECTION) {
            launchScreenCaptureRequest()
        }
        handleImportedBookIntent(intent)
    }

    private fun launchScreenCaptureRequest() {
        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun handleImportedBookIntent(incoming: Intent?) {
        if (incoming?.action != ACTION_IMPORT_BOOK_PDF) return
        val uri = incoming.data ?: return
        viewModel.importPdf(uri)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun isRecoveryIntent(intent: android.content.Intent): Boolean {
        val link = intent.data?.toString().orEmpty()
        return link.contains("type=recovery", ignoreCase = true) ||
            link.contains("type%3Drecovery", ignoreCase = true)
    }

    private fun exportPdf(text: String) {
        val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Astra PDF study export")
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        startActivity(android.content.Intent.createChooser(share, "Export PDF study notes"))
    }

    private fun loadStudyImage(uri: android.net.Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bitmap == null) viewModel.reportPhotoError("That image could not be opened.")
            else viewModel.processStudyPhoto(bitmap)
        } catch (_: Exception) {
            viewModel.reportPhotoError("That image could not be opened.")
        }
    }

    private fun launchCamera() {
        val directory = File(cacheDir, "study_photos").apply { mkdirs() }
        val photo = File(directory, "study_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", photo)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    private fun checkForUpdates(force: Boolean) {
        if (isFinishing) return
        val now = System.currentTimeMillis()
        val lastCheck = updatePrefs.getLong(KEY_LAST_CHECK, 0L)
        if (!force && now - lastCheck < UPDATE_CHECK_INTERVAL_MS) return
        updatePrefs.edit().putLong(KEY_LAST_CHECK, now).apply()

        val container = (application as AssistantApplication).container
        lifecycleScope.launch {
            val update = withContext(Dispatchers.IO) { container.updateChecker.check() } ?: return@launch
            if (!container.updateChecker.requiresUpdate(update, BuildConfig.VERSION_CODE) || isFinishing) return@launch

            val release = update.latestRelease()
            val lastPrompted = updatePrefs.getInt(KEY_LAST_PROMPTED_VERSION, 0)
            val mandatory = update.mandatory ||
                (update.minSupportedVersionCode > 0 && BuildConfig.VERSION_CODE < update.minSupportedVersionCode)
            if (mandatory || release.versionCode > lastPrompted) {
                updatePrefs.edit().putInt(KEY_LAST_PROMPTED_VERSION, release.versionCode).apply()
                showUpdateDialog(release, update.releasePageUrl, mandatory)
            }
        }
    }

    private fun showUpdateDialog(release: AstraRelease, releasePageUrl: String, mandatory: Boolean) {
        AlertDialog.Builder(this)
            .setTitle("Astra update available")
            .setMessage("Version ${release.versionName} is ready.\n\n${release.notes}")
            .setCancelable(!mandatory)
            .setPositiveButton("Update") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.apkUrl)))
            }
            .apply {
                if (!mandatory) setNegativeButton("Later", null)
                if (releasePageUrl.isNotBlank()) {
                    setNeutralButton("Release notes") { _, _ ->
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releasePageUrl)))
                    }
                }
            }
            .show()
    }

    companion object {
        const val ACTION_REQUEST_PROJECTION = "com.envisio.astra.action.REQUEST_PROJECTION"
        const val ACTION_IMPORT_BOOK_PDF = "com.envisio.astra.action.IMPORT_BOOK_PDF"
        const val EXTRA_IMPORTED_BOOK_TITLE = "imported_book_title"
        private const val KEY_LAST_CHECK = "last_check_at"
        private const val KEY_LAST_PROMPTED_VERSION = "last_prompted_version"
        private const val UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
        private const val PRESENCE_INTERVAL_MS = 60 * 1000L
    }
}
