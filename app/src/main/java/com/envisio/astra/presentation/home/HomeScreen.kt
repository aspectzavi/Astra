package com.envisio.astra.presentation.home

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.BorderGray
import com.envisio.astra.presentation.theme.ErrorRed
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.MatteSurfaceVariant
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary
import com.envisio.astra.core.config.AppConfig
import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.domain.model.QuizFormat
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    authEmail: String,
    onSignOut: () -> Unit,
    onStartAssistant: () -> Unit,
    onStopAssistant: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectOcrLanguage: (String) -> Unit,
    onSelectQuizCaptureMode: (QuizCaptureMode) -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onClearError: () -> Unit,
    onImportPdf: () -> Unit,
    onPickStudyImage: () -> Unit,
    onTakeStudyPhoto: () -> Unit,
    onAskAboutPhoto: (String) -> Unit,
    onAskAboutPdf: (String) -> Unit,
    onGeneratePracticeQuiz: () -> Unit,
    onSelectQuizFormat: (QuizFormat) -> Unit,
    onAskTutor: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onExportPdf: () -> Unit,
    onResetPassword: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBooks: () -> Unit,
    onOpenDictionary: () -> Unit,
    onOpenAudioBooks: () -> Unit,
    onOpenResearch: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var isLanguageMenuExpanded by remember { mutableStateOf(false) }
    var isQuizModeMenuExpanded by remember { mutableStateOf(false) }
    val drawerState = androidx.compose.material3.rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            onClearError()
        }
    }

    AstraTheme {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                com.envisio.astra.presentation.navigation.AstraDrawerContent(
                    onClose = { drawerScope.launch { drawerState.close() } },
                    onOpenStudy = { drawerScope.launch { drawerState.close() } },
                    onOpenSettings = onOpenSettings,
                    onOpenPayments = onOpenPayments,
                    onOpenProfile = onOpenProfile,
                    onOpenAbout = onOpenAbout,
                    onSignOut = onSignOut,
                    onOpenHistory = onOpenHistory,
                    onOpenBooks = onOpenBooks,
                    onOpenDictionary = onOpenDictionary,
                    onOpenAudioBooks = onOpenAudioBooks,
                    onOpenResearch = onOpenResearch
                )
            }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                containerColor = MatteBlack
            ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                ProfessionalHomeContent(
                    uiState = uiState,
                    authEmail = authEmail,
                    onOpenMenu = { drawerScope.launch { drawerState.open() } },
                    onSignOut = onSignOut,
                    onStartAssistant = onStartAssistant,
                    onStopAssistant = onStopAssistant,
                    onOpenPayments = onOpenPayments,
                    onOpenProfile = onOpenProfile,
                    onOpenHistory = onOpenHistory,
                    onImportPdf = onImportPdf,
                    onTakeStudyPhoto = onTakeStudyPhoto,
                    onAskAboutPhoto = onAskAboutPhoto,
                    onAskAboutPdf = onAskAboutPdf,
                    onGeneratePracticeQuiz = onGeneratePracticeQuiz,
                    onSelectQuizFormat = onSelectQuizFormat,
                    onAskTutor = onAskTutor,
                    onUpdateNotes = onUpdateNotes,
                    onPickStudyImage = onPickStudyImage,
                    onExportPdf = onExportPdf,
                    onSelectQuizCaptureMode = onSelectQuizCaptureMode,
                    onRequestAccessibilityPermission = onRequestAccessibilityPermission
                )

                // Retained below for the existing Settings-related composables;
                // the professional dashboard above is the only visible home layout.
                if (false) {
                // Top navigation and primary assistant action
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Box {
                        IconButton(onClick = { drawerScope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Open menu", tint = TextPrimary)
                        }
                    }
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        color = AccentPurple
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("✨", fontSize = 24.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Astra AI",
                            color = TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Floating Screen Assistant",
                            color = TextSecondary,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = if (uiState.isServiceRunning) onStopAssistant else onStartAssistant,
                        enabled = true,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isServiceRunning) ErrorRed else AccentPurple
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            if (uiState.isServiceRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (uiState.isServiceRunning) "Stop" else "Start", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Signed-in account
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Account", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(authEmail, color = TextSecondary, fontSize = 12.sp)
                            Text("Email verified", color = AccentPurple, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onSignOut) {
                            Text("Sign out", fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                AccessSummaryCard(
                    credits = uiState.credits,
                    plan = uiState.accessPlan,
                    loading = uiState.isAccessLoading,
                    onOpenPayments = onOpenPayments
                )

                Spacer(modifier = Modifier.height(24.dp))

                PdfToolsCard(uiState, onImportPdf, onPickStudyImage, onTakeStudyPhoto, onAskAboutPdf, onAskAboutPhoto, onGeneratePracticeQuiz, onSelectQuizFormat, onAskTutor, onUpdateNotes, onExportPdf)

                Spacer(modifier = Modifier.height(24.dp))

                StudyBehaviorCard(
                    state = uiState,
                    onSelectMode = onSelectQuizCaptureMode,
                    onRequestAccessibility = onRequestAccessibilityPermission
                )

                Spacer(modifier = Modifier.height(24.dp))

                if (false) {

                // Service Main Action Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderGray, RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = MatteSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (uiState.isServiceRunning) "Assistant Active" else "Assistant Inactive",
                            color = if (uiState.isServiceRunning) AccentPurple else TextSecondary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (uiState.isServiceRunning)
                                "Floating action button is active over other apps. Tap it anytime to analyze screen."
                            else
                                "Grant permissions below and tap 'Start Assistant' to enable the floating action button.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        if (!uiState.isServiceRunning) {
                            Button(
                                onClick = onStartAssistant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                                enabled = uiState.isOverlayPermissionGranted
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Start Assistant", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = onStopAssistant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Stop Assistant", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Permission & Status Checklist
                Text(
                    text = "Permission & Configuration Status",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                StatusItemCard(
                    title = "Overlay Permission",
                    description = "Required to display floating action button and answer card above other apps.",
                    isGranted = uiState.isOverlayPermissionGranted,
                    icon = Icons.Default.Security,
                    onRequestPermission = onRequestOverlayPermission
                )

                Spacer(modifier = Modifier.height(10.dp))

                StatusItemCard(
                    title = "Notification Permission",
                    description = "Required for foreground service ongoing status notification.",
                    isGranted = uiState.isNotificationPermissionGranted,
                    icon = Icons.Default.Notifications,
                    onRequestPermission = onRequestNotificationPermission
                )

                Spacer(modifier = Modifier.height(20.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderGray, RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = MatteSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = AccentPurple)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Astra AI service",
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Astra securely manages the AI service for your account. Your provider key is never stored on this device.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )

                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MatteSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Quiz capture mode", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Manual lets you move between pages yourself. Automatic uses accessibility controls to collect pages.",
                            color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Box {
                            OutlinedButton(onClick = { isQuizModeMenuExpanded = true }) {
                                Text(
                                    if (uiState.quizCaptureMode == QuizCaptureMode.MANUAL) "Manual" else "Automatic",
                                    color = TextPrimary, fontSize = 12.sp
                                )
                            }
                            DropdownMenu(
                                expanded = isQuizModeMenuExpanded,
                                onDismissRequest = { isQuizModeMenuExpanded = false }
                            ) {
                                QuizCaptureMode.values().forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(if (mode == QuizCaptureMode.MANUAL) "Manual" else "Automatic") },
                                        onClick = {
                                            onSelectQuizCaptureMode(mode)
                                            isQuizModeMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        if (uiState.quizCaptureMode == QuizCaptureMode.AUTOMATIC) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onRequestAccessibilityPermission) {
                                Text("Enable accessibility", fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to study tools")
                }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MatteSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("OCR language", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Choose the script used by the screen you want Astra to read. Latin supports English and Swahili.",
                            color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Box {
                            OutlinedButton(onClick = { isLanguageMenuExpanded = true }) {
                                Text(ocrLanguageLabel(uiState.ocrLanguage), color = TextPrimary, fontSize = 12.sp)
                            }
                            DropdownMenu(
                                expanded = isLanguageMenuExpanded,
                                onDismissRequest = { isLanguageMenuExpanded = false }
                            ) {
                                listOf(
                                    AppConfig.OCR_LATIN,
                                    AppConfig.OCR_CHINESE,
                                    AppConfig.OCR_DEVANAGARI,
                                    AppConfig.OCR_JAPANESE,
                                    AppConfig.OCR_KOREAN
                                ).forEach { language ->
                                    DropdownMenuItem(
                                        text = { Text(ocrLanguageLabel(language), fontSize = 12.sp) },
                                        onClick = {
                                            onSelectOcrLanguage(language)
                                            isLanguageMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MatteSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("How to use Astra", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "1. Grant Overlay and notification permissions.\n" +
                                    "2. Confirm your Astra access and choose a study tool.\n" +
                                    "3. Tap Start Assistant. The floating button appears over other apps.\n" +
                                    "4. Tap the button to approve screen capture the first time, then scan any screen.\n" +
                                    "5. Drag or resize the answer panel. Use Capture Screen to scan again, Retry after an error, or Use app to interact with the app underneath.",
                            color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Privacy Notice
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.5.dp, BorderGray, RoundedCornerShape(14.dp)),
                    colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Privacy Notice",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Screen captures occur on-demand only when you tap the floating widget. " +
                                        "Bitmaps are processed in device RAM by ML Kit and immediately destroyed. " +
                                        "Extracted text is sent through Astra's protected study service for answer generation.",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
}

}

@Composable
private fun ProfessionalHomeContent(
    uiState: HomeUiState,
    authEmail: String,
    onOpenMenu: () -> Unit,
    onSignOut: () -> Unit,
    onStartAssistant: () -> Unit,
    onStopAssistant: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenHistory: () -> Unit,
    onImportPdf: () -> Unit,
    onTakeStudyPhoto: () -> Unit,
    onAskAboutPhoto: (String) -> Unit,
    onAskAboutPdf: (String) -> Unit,
    onGeneratePracticeQuiz: () -> Unit,
    onSelectQuizFormat: (QuizFormat) -> Unit,
    onAskTutor: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onPickStudyImage: () -> Unit,
    onExportPdf: () -> Unit,
    onSelectQuizCaptureMode: (QuizCaptureMode) -> Unit,
    onRequestAccessibilityPermission: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onOpenMenu) {
            Icon(Icons.Default.Menu, contentDescription = "Open menu", tint = TextPrimary)
        }
        Surface(Modifier.size(42.dp), CircleShape, color = AccentPurple) {
            Box(contentAlignment = Alignment.Center) {
                Text("A", color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Astra", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Student study workspace", color = TextSecondary, fontSize = 12.sp)
        }
        IconButton(onClick = onOpenProfile) {
            Icon(Icons.Default.AccountCircle, contentDescription = "Open profile", tint = AccentPurple)
        }
    }

    Spacer(Modifier.height(16.dp))

    Card(
        Modifier.fillMaxWidth().border(1.dp, AccentPurple, RoundedCornerShape(20.dp)),
        colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Learn with clarity", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(
                "Scan questions, study PDFs, practise quizzes, and get step-by-step tutoring in one place.",
                color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(10.dp), CircleShape, color = if (uiState.isServiceRunning) AccentPurple else TextSecondary) {}
                Spacer(Modifier.width(8.dp))
                Text(
                    if (uiState.isServiceRunning) "Assistant is active over other apps" else "Assistant is ready to start",
                    color = if (uiState.isServiceRunning) AccentPurple else TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = if (uiState.isServiceRunning) onStopAssistant else onStartAssistant,
                Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (uiState.isServiceRunning) ErrorRed else AccentPurple),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(if (uiState.isServiceRunning) Icons.Default.Stop else Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(if (uiState.isServiceRunning) "Stop screen assistant" else "Start screen assistant", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DashboardMetric("Credits", if (uiState.isAccessLoading) "…" else uiState.credits.toString(), Modifier.weight(1f))
        DashboardMetric("Plan", uiState.accessPlan.replace('_', ' '), Modifier.weight(1f))
        DashboardMetric("Mode", if (uiState.quizCaptureMode == QuizCaptureMode.AUTOMATIC) "Auto" else "Manual", Modifier.weight(1f))
    }

    Spacer(Modifier.height(18.dp))
    Text("Quick actions", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DashboardAction(Icons.Default.Description, "PDF study", "Import and ask", onImportPdf, Modifier.weight(1f))
        DashboardAction(Icons.Default.QuestionAnswer, "Photo notes", "Scan a page", onTakeStudyPhoto, Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DashboardAction(Icons.Default.School, "Practice", "Generate a quiz", onGeneratePracticeQuiz, Modifier.weight(1f))
        DashboardAction(Icons.Default.History, "History", "Review sessions", onOpenHistory, Modifier.weight(1f))
    }

    Spacer(Modifier.height(18.dp))
    AccessSummaryCard(uiState.credits, uiState.accessPlan, uiState.isAccessLoading, onOpenPayments)

    Spacer(Modifier.height(18.dp))
    Text("Study workspace", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    PdfToolsCard(uiState, onImportPdf, onPickStudyImage, onTakeStudyPhoto, onAskAboutPdf, onAskAboutPhoto, onGeneratePracticeQuiz, onSelectQuizFormat, onAskTutor, onUpdateNotes, onExportPdf)

    Spacer(Modifier.height(18.dp))
    StudyBehaviorCard(uiState, onSelectQuizCaptureMode, onRequestAccessibilityPermission)

    Spacer(Modifier.height(14.dp))
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AccountCircle, null, tint = AccentPurple, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Signed in", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(authEmail, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
            }
            TextButton(onClick = onSignOut) { Text("Sign out", color = TextSecondary, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun DashboardMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, color = MatteSurface, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, color = TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(3.dp))
            Text(value.replaceFirstChar { it.uppercase() }, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun DashboardAction(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier.clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AccentPurple, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(9.dp))
            Column {
                Text(title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = TextSecondary, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun AccessSummaryCard(
    credits: Int,
    plan: String,
    loading: Boolean,
    onOpenPayments: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.School, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Study access", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(if (loading) "Refreshing access…" else "$credits credits • ${plan.replace('_', ' ')}", color = TextSecondary, fontSize = 12.sp)
            }
            OutlinedButton(onClick = onOpenPayments) { Text("Packages", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun StudyBehaviorCard(
    state: HomeUiState,
    onSelectMode: (QuizCaptureMode) -> Unit,
    onRequestAccessibility: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MatteSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Study behavior", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text("Choose how Astra collects quiz questions across screens and pages.", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuizCaptureMode.values().forEach { mode ->
                    Button(
                        onClick = { onSelectMode(mode) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.quizCaptureMode == mode) AccentPurple else MatteSurfaceVariant
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (mode == QuizCaptureMode.MANUAL) "Manual" else "Automatic", fontSize = 12.sp)
                    }
                }
            }
            if (state.quizCaptureMode == QuizCaptureMode.AUTOMATIC) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRequestAccessibility, modifier = Modifier.fillMaxWidth()) {
                    Text("Check accessibility permission")
                }
            }
        }
    }
}

@Composable
private fun PdfToolsCard(
    state: HomeUiState,
    onImport: () -> Unit,
    onPickStudyImage: () -> Unit,
    onTakeStudyPhoto: () -> Unit,
    onAsk: (String) -> Unit,
    onAskAboutPhoto: (String) -> Unit,
    onQuiz: () -> Unit,
    onSelectQuizFormat: (QuizFormat) -> Unit,
    onAskTutor: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onExport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, BorderGray, RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = MatteSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            var question by remember { mutableStateOf("") }
            val hasStudyMaterial = state.pdfName != null || state.notes.isNotBlank() ||
                state.photoStatus?.contains("ready", ignoreCase = true) == true
            Text("Study tools", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(5.dp))
            Text("Import a PDF, ask Astra about it, create practice questions, and export your notes.", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth(), enabled = !state.isPdfProcessing) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.pdfName == null) "Import one or more PDFs" else "Add more PDFs")
            }
            if (state.pdfNames.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(state.pdfNames.joinToString(" • "), color = TextSecondary, fontSize = 11.sp, maxLines = 2)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("Notes workspace", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Write or paste notes. Astra can use them for tutoring and quizzes.", color = TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(7.dp))
            OutlinedTextField(value = state.notes, onValueChange = onUpdateNotes, modifier = Modifier.fillMaxWidth(), label = { Text("Your study notes") }, placeholder = { Text("Add definitions, reminders, or a lesson summary…") }, minLines = 4, maxLines = 8)
            state.pdfName?.let {
                Spacer(modifier = Modifier.height(7.dp))
                Text("$it • ${state.pdfPageCount} pages • ${state.pdfStatus ?: "Ready"}", color = AccentPurple, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ask Astra about this PDF") },
                    placeholder = { Text("What are the main points?") },
                    minLines = 2,
                    maxLines = 4
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { onAsk(question) }, enabled = !state.isPdfProcessing, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.QuestionAnswer, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp)); Text("Ask Astra", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onQuiz, enabled = !state.isPdfProcessing, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp)); Text("Practice quiz", fontSize = 11.sp)
                    }
                }
                Spacer(modifier = Modifier.height(7.dp))
                var quizMenuExpanded by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { quizMenuExpanded = true }, enabled = !state.isPdfProcessing) { Text("Quiz format: ${state.quizFormat.label}", fontSize = 11.sp) }
                    DropdownMenu(expanded = quizMenuExpanded, onDismissRequest = { quizMenuExpanded = false }) {
                        QuizFormat.values().forEach { format ->
                            DropdownMenuItem(text = { Text(format.label) }, onClick = { onSelectQuizFormat(format); quizMenuExpanded = false })
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onExport, enabled = !state.isPdfProcessing, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp)); Text("Export / share study notes", fontSize = 12.sp)
                }
            }
            if (state.pdfName == null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Practice from your notes or photo", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (hasStudyMaterial) "Choose a format and generate a quiz from the material above."
                    else "Add notes or a study photo first to unlock quizzes and exports.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(7.dp))
                var quizMenuExpanded by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { quizMenuExpanded = true },
                            enabled = !state.isPdfProcessing,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(state.quizFormat.label, fontSize = 11.sp) }
                        DropdownMenu(expanded = quizMenuExpanded, onDismissRequest = { quizMenuExpanded = false }) {
                            QuizFormat.values().forEach { format ->
                                DropdownMenuItem(
                                    text = { Text(format.label) },
                                    onClick = { onSelectQuizFormat(format); quizMenuExpanded = false }
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onQuiz,
                        enabled = !state.isPdfProcessing && hasStudyMaterial,
                        modifier = Modifier.weight(1f)
                    ) { Text("Generate quiz", fontSize = 11.sp) }
                }
                if (hasStudyMaterial) {
                    Spacer(modifier = Modifier.height(7.dp))
                    OutlinedButton(onClick = onExport, enabled = !state.isPdfProcessing, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp)); Text("Export study workspace", fontSize = 12.sp)
                    }
                }
            }
            if (state.isPdfProcessing) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(state.pdfStatus ?: "Working…", color = TextSecondary, fontSize = 12.sp)
                }
            }
            state.pdfAnswer?.let { result ->
                Spacer(modifier = Modifier.height(12.dp))
                Text("Astra's answer", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(result, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            state.practiceQuiz?.let { result ->
                Spacer(modifier = Modifier.height(12.dp))
                Text("Practice quiz", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(result, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("Photo study notes", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Take a photo of notes or a question, then ask Astra to explain it.", color = TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onTakeStudyPhoto, enabled = !state.isPhotoProcessing, modifier = Modifier.weight(1f)) { Text("Take photo", fontSize = 11.sp) }
                OutlinedButton(onClick = onPickStudyImage, enabled = !state.isPhotoProcessing, modifier = Modifier.weight(1f)) { Text("Choose image", fontSize = 11.sp) }
            }
            state.photoStatus?.let { Text(it, color = AccentPurple, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp)) }
            if (state.photoStatus?.contains("ready", ignoreCase = true) == true) {
                Spacer(modifier = Modifier.height(7.dp))
                var photoQuestion by remember { mutableStateOf("") }
                OutlinedTextField(value = photoQuestion, onValueChange = { photoQuestion = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Ask about the photo") }, placeholder = { Text("Explain this question") }, maxLines = 3)
                Spacer(modifier = Modifier.height(7.dp))
                OutlinedButton(onClick = { onAskAboutPhoto(photoQuestion) }, enabled = !state.isPhotoProcessing, modifier = Modifier.fillMaxWidth()) { Text("Ask Astra about photo") }
            }
            state.photoAnswer?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("AI tutoring mode", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Astra gives hints and teaches step by step before revealing the answer.", color = TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(7.dp))
            var tutorQuestion by remember { mutableStateOf("") }
            OutlinedTextField(value = tutorQuestion, onValueChange = { tutorQuestion = it }, modifier = Modifier.fillMaxWidth(), label = { Text("What are you stuck on?") }, placeholder = { Text("Help me understand…") }, maxLines = 4)
            Spacer(modifier = Modifier.height(7.dp))
            OutlinedButton(onClick = { onAskTutor(tutorQuestion) }, enabled = !state.isTutorWorking, modifier = Modifier.fillMaxWidth()) { Text("Start tutoring") }
            state.tutorAnswer?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun AccountSettingsCard(email: String, onResetPassword: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, BorderGray, RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(30.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("Profile & account", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Verified account", color = AccentPurple, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(email, color = TextSecondary, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onResetPassword, modifier = Modifier.fillMaxWidth()) {
                Text("Send password reset email", fontSize = 12.sp)
            }
        }
    }
}

private fun ocrLanguageLabel(language: String): String = when (language) {
    AppConfig.OCR_CHINESE -> "Chinese"
    AppConfig.OCR_DEVANAGARI -> "Devanagari (Hindi)"
    AppConfig.OCR_JAPANESE -> "Japanese"
    AppConfig.OCR_KOREAN -> "Korean"
    else -> "Latin (English / Swahili)"
}

@Composable
fun SettingsScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onStartAssistant: () -> Unit,
    onStopAssistant: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectOcrLanguage: (String) -> Unit,
    onSelectQuizCaptureMode: (QuizCaptureMode) -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onClearError: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    var languageMenu by remember { mutableStateOf(false) }
    var quizMenu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { snackbar.showSnackbar(it); onClearError() }
    }
    AstraTheme {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MatteBlack) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Settings", color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onOpenDrawer) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                }
                Text("Permissions, OCR, and AI configuration", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                Text("Permissions", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                StatusItemCard("Overlay permission", "Allows the floating Astra capsule to appear over other apps.", state.isOverlayPermissionGranted, Icons.Default.Security, onRequestOverlayPermission)
                Spacer(Modifier.height(8.dp))
                StatusItemCard("Notification permission", "Keeps the assistant service status visible.", state.isNotificationPermissionGranted, Icons.Default.Notifications, onRequestNotificationPermission)
                Spacer(Modifier.height(8.dp))
                    StatusItemCard("Accessibility for automatic quizzes", "Lets Astra detect quiz scrolling and collect linked pages.", state.isAccessibilityEnabled, Icons.Default.Security, onRequestAccessibilityPermission)
                Spacer(Modifier.height(14.dp))
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Key, null, tint = AccentPurple); Spacer(Modifier.width(8.dp)); Text("Astra AI service", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.height(8.dp))
                        Text("AI access, provider credentials, and usage limits are managed securely by Astra. Credits are checked before each study request.", color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("OCR language", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Choose the script Astra should use when reading study material.", color = TextSecondary, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Box { OutlinedButton({ languageMenu = true }) { Text(ocrLanguageLabel(state.ocrLanguage)) }; DropdownMenu(languageMenu, { languageMenu = false }) { listOf(AppConfig.OCR_LATIN, AppConfig.OCR_CHINESE, AppConfig.OCR_DEVANAGARI, AppConfig.OCR_JAPANESE, AppConfig.OCR_KOREAN).forEach { language -> DropdownMenuItem({ Text(ocrLanguageLabel(language)) }, { onSelectOcrLanguage(language); languageMenu = false }) } } }
                    }
                }
                Spacer(Modifier.height(20.dp)); Text("Changes are saved automatically.", color = TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StatusItemCard(
    title: String,
    description: String,
    isGranted: Boolean,
    icon: ImageVector,
    onRequestPermission: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, BorderGray, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = MatteSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Error,
                    contentDescription = null,
                    tint = if (isGranted) AccentPurple else ErrorRed,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = description,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            if (!isGranted) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Grant", fontSize = 12.sp, color = TextPrimary)
                }
            }
        }
    }
}
