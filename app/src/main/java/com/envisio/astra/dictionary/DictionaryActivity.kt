package com.envisio.astra.dictionary

import android.content.Context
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

class DictionaryActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var audioLoading by mutableStateOf(false)
    private val preferences by lazy { getSharedPreferences("astra_dictionary", Context.MODE_PRIVATE) }
    private val json = Json { ignoreUnknownKeys = true }

    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.dictionaryClient
        setContent {
            AstraTheme {
                DictionaryScreen(
                    initialHistory = readHistory(),
                    initialFavorites = preferences.getStringSet("favorites", emptySet()).orEmpty(),
                    lookup = { word -> withContext(Dispatchers.IO) { cached(word) ?: client.lookup(word).also { saveCache(word, it) } } },
                    loadRelations = { word -> withContext(Dispatchers.IO) { client.synonyms(word) to client.antonyms(word) } },
                    suggest = { prefix -> withContext(Dispatchers.IO) { client.suggestions(prefix) } },
                    audioLoading = audioLoading,
                    onBack = { finish() },
                    playAudio = { playPronunciation(it) },
                    onFavoriteChanged = { word, saved ->
                        val values = preferences.getStringSet("favorites", emptySet()).orEmpty().toMutableSet().apply { if (saved) add(word) else remove(word) }
                        preferences.edit().putStringSet("favorites", values).apply()
                    },
                    onHistoryChanged = { values -> preferences.edit().putString("history", values.joinToString("\n")).apply() }
                )
            }
        }
    }

    private fun cacheKey(word: String) = "cache_${word.trim().lowercase().replace(Regex("[^a-z0-9]"), "_")}"
    private fun cached(word: String): DictionaryEntry? {
        val key = cacheKey(word); val at = preferences.getLong("${key}_at", 0L)
        if (System.currentTimeMillis() - at > CACHE_TTL_MS) return null
        return preferences.getString(key, null)?.let { runCatching { json.decodeFromString<DictionaryEntry>(it) }.getOrNull() }
    }
    private fun saveCache(word: String, entry: DictionaryEntry) { val key = cacheKey(word); preferences.edit().putString(key, json.encodeToString(entry)).putLong("${key}_at", System.currentTimeMillis()).apply() }
    private fun readHistory(): List<String> = preferences.getString("history", "").orEmpty().split("\n").filter { it.isNotBlank() }

    private fun playPronunciation(url: String) {
        player?.release(); audioLoading = true
        player = MediaPlayer().apply {
            setDataSource(url)
            setOnPreparedListener { it.start(); audioLoading = false }
            setOnCompletionListener { audioLoading = false }
            setOnErrorListener { _, _, _ -> audioLoading = false; true }
            prepareAsync()
        }
    }

    companion object { private const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L }
}

@Composable
private fun DictionaryScreen(
    initialHistory: List<String>,
    initialFavorites: Set<String>,
    lookup: suspend (String) -> DictionaryEntry,
    loadRelations: suspend (String) -> Pair<List<String>, List<String>>,
    suggest: suspend (String) -> List<String>,
    audioLoading: Boolean,
    onBack: () -> Unit,
    playAudio: (String) -> Unit,
    onFavoriteChanged: (String, Boolean) -> Unit,
    onHistoryChanged: (List<String>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var entry by remember { mutableStateOf<DictionaryEntry?>(null) }
    var history by remember { mutableStateOf(initialHistory) }
    var favorites by remember { mutableStateOf(initialFavorites) }
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    var synonyms by remember { mutableStateOf(emptyList<String>()) }
    var antonyms by remember { mutableStateOf(emptyList<String>()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Look up a word to build your vocabulary.") }
    var tab by remember { mutableStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(query) {
        if (query.trim().length < 2) { suggestions = emptyList(); return@LaunchedEffect }
        delay(250)
        suggestions = runCatching { suggest(query.trim()) }.getOrDefault(emptyList())
    }

    fun define(raw: String) {
        val word = raw.trim(); if (word.isBlank()) return
        query = word; loading = true; message = ""
        scope.launch {
            runCatching { lookup(word) }.onSuccess { result ->
                entry = result; tab = 0; revealed = false; history = (listOf(result.word.lowercase()) + history.filterNot { it.equals(result.word, true) }).take(12); onHistoryChanged(history)
                runCatching { loadRelations(result.word) }.onSuccess { (synonymsResult, antonymsResult) -> synonyms = synonymsResult; antonyms = antonymsResult }
            }.onFailure { entry = null; message = "No definition found. Check the spelling and try again." }
            loading = false
        }
    }

    Scaffold(containerColor = MatteBlack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }
                Column(Modifier.weight(1f)) { Text("Dictionary", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("Build your study vocabulary", color = TextSecondary, fontSize = 12.sp) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, label = { Text("Enter a word") })
                Button(enabled = query.isNotBlank() && !loading, onClick = { define(query) }) { Text("Define") }
            }
            if (suggestions.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) { suggestions.take(4).forEach { suggestion -> FilterChip(selected = false, onClick = { define(suggestion) }, label = { Text(suggestion, fontSize = 11.sp) }) } }
            Spacer(Modifier.height(10.dp))
            if (loading) CircularProgressIndicator(color = AccentPurple, modifier = Modifier.size(24.dp))
            if (entry == null) {
                Text(message, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
                if (history.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 18.dp)) { Icon(Icons.Default.History, null, tint = AccentPurple, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Recent words", color = TextPrimary, fontWeight = FontWeight.Bold) }
                    history.forEach { word -> OutlinedButton(onClick = { define(word) }, modifier = Modifier.padding(top = 5.dp)) { Text(word) } }
                }
            }
            entry?.let { word ->
                val isFavorite = favorites.contains(word.word.lowercase())
                Card(colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) { Column(Modifier.weight(1f)) { Text(word.word, color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold); Text(word.phonetic.orEmpty(), color = AccentPurple, fontSize = 14.sp) }; word.phonetics.firstOrNull { !it.audio.isNullOrBlank() }?.audio?.let { audio -> IconButton(onClick = { playAudio(audio) }) { if (audioLoading) CircularProgressIndicator(Modifier.size(19.dp), color = AccentPurple, strokeWidth = 2.dp) else Icon(Icons.Default.VolumeUp, "Play pronunciation", tint = AccentPurple) } }; IconButton(onClick = { val saved = !isFavorite; favorites = if (saved) favorites + word.word.lowercase() else favorites - word.word.lowercase(); onFavoriteChanged(word.word.lowercase(), saved) }) { Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Save word", tint = if (isFavorite) AccentPurple else TextSecondary) } } }
                Spacer(Modifier.height(8.dp))
                TabRow(selectedTabIndex = tab, containerColor = MatteBlack, contentColor = AccentPurple) { listOf("Definition", "Examples", "Related", "Practice").forEachIndexed { index, label -> Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label, fontSize = 12.sp) }) } }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize().padding(top = 9.dp)) {
                    when (tab) {
                        0 -> items(word.meanings) { meaning -> MeaningCard(meaning) }
                        1 -> item { ExamplesContent(word) }
                        2 -> item { RelatedContent(synonyms, antonyms) }
                        3 -> item { PracticeContent(word, revealed, { revealed = true }, { revealed = false }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MeaningCard(meaning: DictionaryMeaning) { Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) { Text(meaning.partOfSpeech.ifBlank { "Meaning" }, color = AccentPurple, fontWeight = FontWeight.Bold); meaning.definitions.take(8).forEachIndexed { index, definition -> Text("${index + 1}. ${definition.definition}", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)); definition.example?.let { Text("Example: $it", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp)) } } } } }

@Composable
private fun ExamplesContent(entry: DictionaryEntry) { val examples = entry.meanings.flatMap { meaning -> meaning.definitions.mapNotNull { it.example } }; if (examples.isEmpty()) Text("No example sentences are available for this word.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) else examples.forEachIndexed { index, example -> Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) { Text("${index + 1}. $example", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(14.dp)) } } }

@Composable
private fun RelatedContent(synonyms: List<String>, antonyms: List<String>) { Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) { Text("Synonyms", color = AccentPurple, fontWeight = FontWeight.Bold); Text(if (synonyms.isEmpty()) "No synonyms found." else synonyms.joinToString(" • "), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(top = 7.dp)); Spacer(Modifier.height(14.dp)); Text("Antonyms", color = AccentPurple, fontWeight = FontWeight.Bold); Text(if (antonyms.isEmpty()) "No antonyms found." else antonyms.joinToString(" • "), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(top = 7.dp)) } } }

@Composable
private fun PracticeContent(entry: DictionaryEntry, revealed: Boolean, onReveal: () -> Unit, onReset: () -> Unit) { Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text("Vocabulary flashcard", color = AccentPurple, fontWeight = FontWeight.Bold); Text("Can you explain this word before revealing the answer?", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)); Spacer(Modifier.height(18.dp)); Text(entry.word, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold); if (revealed) { Text(entry.meanings.firstOrNull()?.definitions?.firstOrNull()?.definition ?: "No definition available.", color = TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp)); OutlinedButton(onClick = onReset, modifier = Modifier.padding(top = 12.dp)) { Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Review again") } } else Button(onClick = onReveal, modifier = Modifier.padding(top = 14.dp)) { Text("Reveal definition") } } } }
