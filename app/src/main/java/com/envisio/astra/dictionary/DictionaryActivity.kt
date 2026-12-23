package com.envisio.astra.dictionary

import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.AssistantApplication
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.MatteSurfaceVariant
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DictionaryActivity : ComponentActivity() {
    private var player: MediaPlayer? = null

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.dictionaryClient
        setContent {
            AstraTheme {
                DictionaryScreen(
                    onBack = { finish() },
                    lookup = { word -> withContext(Dispatchers.IO) { client.lookup(word) } },
                    playAudio = { url -> playPronunciation(url) }
                )
            }
        }
    }

    private fun playPronunciation(url: String) {
        player?.release()
        player = MediaPlayer().apply {
            setDataSource(url)
            setOnPreparedListener { it.start() }
            setOnErrorListener { _, _, _ -> true }
            prepareAsync()
        }
    }
}

@Composable
private fun DictionaryScreen(
    onBack: () -> Unit,
    lookup: suspend (String) -> DictionaryEntry,
    playAudio: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var entry by remember { mutableStateOf<DictionaryEntry?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Look up a word to get definitions, examples, and pronunciation.") }
    val scope = rememberCoroutineScope()

    Scaffold(containerColor = MatteBlack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(18.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }
                Column {
                    Text("Dictionary", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Build your study vocabulary", color = TextSecondary, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Enter a word") })
                Button(enabled = query.isNotBlank() && !loading, onClick = {
                    scope.launch {
                        loading = true
                        runCatching { lookup(query.trim()) }.onSuccess { entry = it; message = "" }.onFailure { entry = null; message = "No definition found. Check the spelling and try again." }
                        loading = false
                    }
                }) { Text("Define") }
            }
            Spacer(Modifier.height(12.dp))
            if (loading) CircularProgressIndicator(color = AccentPurple)
            if (entry == null) Text(message, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
            entry?.let { word ->
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(word.word, color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                        Text(word.phonetic.orEmpty(), color = AccentPurple, fontSize = 14.sp)
                                    }
                                    word.phonetics.firstOrNull { !it.audio.isNullOrBlank() }?.audio?.let { audio ->
                                        IconButton(onClick = { playAudio(audio) }) { Icon(Icons.Default.VolumeUp, "Play pronunciation", tint = AccentPurple) }
                                    }
                                }
                            }
                        }
                    }
                    items(word.meanings) { meaning ->
                        Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(meaning.partOfSpeech.ifBlank { "Meaning" }, color = AccentPurple, fontWeight = FontWeight.Bold)
                                meaning.definitions.take(5).forEachIndexed { index, definition ->
                                    Text("${index + 1}. ${definition.definition}", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                                    definition.example?.let { Text("Example: $it", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
