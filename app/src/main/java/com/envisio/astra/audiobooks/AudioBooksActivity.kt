package com.envisio.astra.audiobooks

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AudioBooksActivity : ComponentActivity() {
    private var player: android.media.MediaPlayer? = null

    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.audioBooksClient
        setContent {
            AstraTheme {
                AudioBooksScreen(
                    onBack = { finish() },
                    search = { query -> withContext(Dispatchers.IO) { client.search(query) } },
                    play = { url -> stream(url) },
                    download = { book -> download(book) }
                )
            }
        }
    }

    private fun stream(url: String) {
        player?.release()
        player = android.media.MediaPlayer().apply {
            setDataSource(url)
            setOnPreparedListener { it.start() }
            setOnErrorListener { _, _, _ -> true }
            prepareAsync()
        }
    }

    private fun download(book: LibriVoxBook) {
        val url = book.url_zip_file ?: return
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(book.title)
            .setDescription("Downloading audiobook from LibriVox")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "${book.title.replace(Regex("[^A-Za-z0-9._-]"), "_")}.zip")
        (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }
}

@Composable
private fun AudioBooksScreen(
    onBack: () -> Unit,
    search: suspend (String) -> List<LibriVoxBook>,
    play: (String) -> Unit,
    download: (LibriVoxBook) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var books by remember { mutableStateOf(emptyList<LibriVoxBook>()) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("Loading free public-domain audiobooks...") }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        scope.launch {
            loading = true
            runCatching { search(query.trim()) }.onSuccess { books = it; message = if (it.isEmpty()) "No audiobooks found." else "${it.size} audiobooks found" }.onFailure { message = "The audiobook catalog is unavailable right now." }
            loading = false
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { runSearch() }
    Scaffold(containerColor = MatteBlack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }
                Column {
                    Text("Audio library", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Stream or download free LibriVox recordings", color = TextSecondary, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Search audiobooks") })
                Button(onClick = { runSearch() }, enabled = !loading) { Text("Search") }
            }
            Spacer(Modifier.height(10.dp))
            Text(message, color = TextSecondary, fontSize = 12.sp)
            if (loading) CircularProgressIndicator(color = AccentPurple, modifier = Modifier.padding(top = 14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(books, key = { it.id }) { book ->
                    Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MenuBook, null, tint = AccentPurple)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(book.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(book.authorLabel, color = TextSecondary, fontSize = 12.sp)
                                    Text(listOfNotNull(book.language, book.totaltime).joinToString(" • "), color = AccentPurple, fontSize = 11.sp)
                                }
                            }
                            book.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = TextSecondary, fontSize = 12.sp, maxLines = 3, modifier = Modifier.padding(top = 8.dp)) }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                                val track = book.sections.firstOrNull()?.listen_url
                                Button(onClick = { track?.let(play) }, enabled = !track.isNullOrBlank(), modifier = Modifier.weight(1f)) { Icon(Icons.Default.PlayArrow, null); Text("Stream") }
                                Button(onClick = { download(book) }, enabled = !book.url_zip_file.isNullOrBlank(), modifier = Modifier.weight(1f)) { Icon(Icons.Default.Download, null); Text("Download") }
                            }
                        }
                    }
                }
            }
        }
    }
}
