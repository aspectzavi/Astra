package com.envisio.astra.history

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.envisio.astra.AboutActivity
import com.envisio.astra.AssistantApplication
import com.envisio.astra.ProfileActivity
import com.envisio.astra.SettingsActivity
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.presentation.navigation.AstraDrawerContent
import com.envisio.astra.presentation.theme.*
import kotlinx.coroutines.launch

class HistoryActivity : ComponentActivity() {
    private val sessions = mutableStateListOf<StudySessionSummary>()
    private var selected by mutableStateOf<StudySessionSummary?>(null)
    private val messages = mutableStateListOf<ConversationMessage>()
    private val pages = mutableStateListOf<ScanPage>()
    private var status by mutableStateOf("")
    private var searchQuery by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.studyHistoryClient
        loadSessions(client)
        enableEdgeToEdge()
        setContent {
            AstraTheme {
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                ModalNavigationDrawer(
                    drawerState = drawer,
                    drawerContent = { AstraDrawerContent({ scope.launch { drawer.close() } }, { finish() },
                        { startActivity(Intent(this, SettingsActivity::class.java)) }, { },
                        { startActivity(Intent(this, ProfileActivity::class.java)) },
                        { startActivity(Intent(this, AboutActivity::class.java)) }, { finish() },
                        { }) }
                ) {
                    Surface(Modifier.fillMaxSize(), color = MatteBlack) {
                        Column(Modifier.fillMaxSize().padding(20.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Open menu", tint = TextPrimary) }
                                IconButton(onClick = { loadSessions(client) }) { Icon(Icons.Default.Refresh, "Refresh history", tint = TextPrimary) }
                            }
                            Text("Study history", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Review scans and save only the explanations you want Astra to remember.", color = TextSecondary)
                            Spacer(Modifier.height(16.dp))
                            if (selected == null) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text("Search history") },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedBorderColor = AccentPurple,
                                        unfocusedBorderColor = TextSecondary,
                                        focusedLabelColor = AccentPurple,
                                        unfocusedLabelColor = TextSecondary,
                                        cursorColor = AccentPurple,
                                        focusedLeadingIconColor = AccentPurple,
                                        unfocusedLeadingIconColor = TextSecondary,
                                    ),
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                            if (status.isNotBlank()) Text(status, color = TextSecondary)
                            if (selected == null) {
                                val visibleSessions = sessions.filter { session ->
                                    val query = searchQuery.trim()
                                    query.isBlank() || session.title.contains(query, true) || session.source.contains(query, true)
                                }
                                if (visibleSessions.isEmpty() && status.isBlank()) Text(
                                    if (sessions.isEmpty()) "No saved study sessions yet." else "No sessions match your search.",
                                    color = TextSecondary,
                                )
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(visibleSessions, key = { it.id }) { session ->
                                        SessionCard(session, { openSession(client, session) }, { deleteSession(client, session) })
                                    }
                                }
                            } else {
                                TextButton(onClick = { selected = null; messages.clear() }) { Text("← All sessions", color = AccentPurple) }
                                Text(selected?.title ?: "Study session", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
                                SessionStats(messages, pages)
                                Spacer(Modifier.height(8.dp))
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                    if (pages.isNotEmpty()) {
                                        Text("Captured pages", color = AccentPurple, fontWeight = FontWeight.Bold)
                                        pages.forEach { page ->
                                            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(10.dp)) {
                                                Column(Modifier.padding(12.dp)) {
                                                    Text("Page ${page.pageNumber}", color = TextPrimary, fontWeight = FontWeight.Bold)
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(page.ocrText, color = TextSecondary)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    Text("Conversation", color = AccentPurple, fontWeight = FontWeight.Bold)
                                    messages.forEach { message ->
                                        Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(12.dp)) {
                                            Column(Modifier.padding(14.dp)) {
                                                Text(if (message.role == "user") "You" else "Astra", color = AccentPurple, fontWeight = FontWeight.Bold)
                                                Spacer(Modifier.height(4.dp))
                                                Text(message.content, color = TextPrimary)
                                                if (message.role == "assistant") TextButton(onClick = { rememberMessage(client, message) }) { Text("Remember this", color = AccentPurple) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun loadSessions(client: StudyHistoryClient) = lifecycleScope.launch {
        status = "Loading history…"
        when (val result = client.sessions()) {
            is AppResult.Success -> { sessions.clear(); sessions.addAll(result.data); status = "" }
            is AppResult.Error -> status = result.message
        }
    }

    private fun openSession(client: StudyHistoryClient, session: StudySessionSummary) = lifecycleScope.launch {
        status = "Loading session…"
        val messageResult = client.messages(session.id)
        val pageResult = client.pages(session.id)
        if (messageResult is AppResult.Success) {
            messages.clear()
            messages.addAll(messageResult.data)
            pages.clear()
            if (pageResult is AppResult.Success) pages.addAll(pageResult.data)
            selected = session
            status = if (pageResult is AppResult.Error) "Conversation loaded; captured pages unavailable." else ""
        } else if (messageResult is AppResult.Error) {
            status = messageResult.message
        }
    }

    private fun rememberMessage(client: StudyHistoryClient, message: ConversationMessage) = lifecycleScope.launch {
        val sessionId = selected?.id ?: return@launch
        status = when (client.remember(sessionId, message.content)) {
            is AppResult.Success -> "Saved to Astra memory."
            is AppResult.Error -> "Could not save memory."
        }
    }

    private fun deleteSession(client: StudyHistoryClient, session: StudySessionSummary) = lifecycleScope.launch {
        when (client.deleteSession(session.id)) {
            is AppResult.Success -> { sessions.remove(session); status = "Session deleted." }
            is AppResult.Error -> status = "Could not delete session."
        }
    }

    @Composable
    private fun SessionCard(session: StudySessionSummary, onOpen: () -> Unit, onDelete: () -> Unit) {
        Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface), shape = RoundedCornerShape(14.dp)) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(session.title, color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text(session.source.replace('_', ' '), color = TextSecondary)
                    Text(session.updatedAt.replace('T', ' ').take(16), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete session", tint = TextSecondary) }
            }
        }
    }

    @Composable
    private fun SessionStats(messages: List<ConversationMessage>, pages: List<ScanPage>) {
        val questions = messages.count { it.role.equals("user", true) }
        val answers = messages.count { it.role.equals("assistant", true) }
        val scannedCharacters = pages.sumOf { it.ocrText.length }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            StatChip("Pages", pages.size.toString())
            StatChip("Questions", questions.toString())
            StatChip("Answers", answers.toString())
            StatChip("OCR", if (scannedCharacters > 999) "${scannedCharacters / 1000}k" else scannedCharacters.toString())
        }
    }

    @Composable
    private fun StatChip(label: String, value: String) {
        Card(Modifier.width(78.dp), colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), shape = RoundedCornerShape(10.dp)) {
            Column(Modifier.padding(vertical = 8.dp, horizontal = 5.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                Text(value, color = AccentPurple, fontWeight = FontWeight.Bold)
                Text(label, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
