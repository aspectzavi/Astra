package com.envisio.astra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import kotlinx.coroutines.launch
import android.content.Intent
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.presentation.home.HomeViewModel
import com.envisio.astra.presentation.home.SettingsScreen

class SettingsActivity : ComponentActivity() {
    private lateinit var viewModel: HomeViewModel

    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) viewModel.refreshPermissions(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AssistantApplication).container
        viewModel = ViewModelProvider(this, HomeViewModel.Factory(
            container.appConfig,
            container.mediaProjectionController,
            container.nvidiaAiClient,
            container.pdfDocumentProcessor,
            container.studyImageProcessor,
            container.accessClient
        ))[HomeViewModel::class.java]
        setContent {
            val state = viewModel.uiState.collectAsStateWithLifecycle().value
            val drawer = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            ModalNavigationDrawer(
                drawerState = drawer,
                drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() }, { }, { startActivity(Intent(this, com.envisio.astra.payments.PaymentActivity::class.java)) }, { startActivity(Intent(this, ProfileActivity::class.java)) }, { startActivity(Intent(this, AboutActivity::class.java)) }, { finish() }, { startActivity(Intent(this, com.envisio.astra.history.HistoryActivity::class.java)) }) }
            ) {
              SettingsScreen(
                state = state,
                onBack = { finish() },
                onStartAssistant = { viewModel.startAssistant(this) },
                onStopAssistant = { viewModel.stopAssistant(this) },
                onRequestOverlayPermission = { viewModel.requestOverlayPermission(this) },
                onRequestNotificationPermission = { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 200) },
                onUpdateApiKey = viewModel::updateApiKey,
                onLoadModels = viewModel::loadModels,
                onSelectModel = viewModel::selectModel,
                onSelectOcrLanguage = viewModel::selectOcrLanguage,
                onSelectQuizCaptureMode = viewModel::selectQuizCaptureMode,
                onRequestAccessibilityPermission = { viewModel.requestAccessibilityPermission(this) },
                onClearError = viewModel::clearError,
                onOpenDrawer = { scope.launch { drawer.open() } }
              )
            }
        }
    }
}
