package com.envisio.astra.audiobooks

import android.app.DownloadManager
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

private data class AudioPlayerState(val bookId: String = "", val title: String = "", val sectionTitle: String = "", val trackTitles: List<String> = emptyList(), val trackIndex: Int = 0, val isLoading: Boolean = false, val isPlaying: Boolean = false, val position: Int = 0, val duration: Int = 0, val bufferPercent: Int = 0, val error: String? = null)
private data class AudioQueueItem(val book: LibriVoxBook, val section: LibriVoxSection)
private data class OfflineTrack(val sectionTitle: String, val path: String)
private data class DownloadState(val bookId: String, val progress: Int, val downloaded: Long, val total: Long, val complete: Boolean = false, val extracting: Boolean = false)
private enum class AudioProvider { LIBRIVOX, INTERNET_ARCHIVE }

class AudioBooksActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var playerState by mutableStateOf(AudioPlayerState())
    private var playbackQueue = emptyList<AudioQueueItem>()
    private var queueIndex = 0
    private var downloadState by mutableStateOf<DownloadState?>(null)
    private var offlineTracks by mutableStateOf<Map<String, List<OfflineTrack>>>(emptyMap())
    private val handler = Handler(Looper.getMainLooper())
    private val downloadManager by lazy { getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }
    private val preferences by lazy { getSharedPreferences("astra_audio_books", Context.MODE_PRIVATE) }
    private val ticker = object : Runnable {
        override fun run() {
            val active = player
            if (active != null && playerState.isPlaying) {
                runCatching { playerState = playerState.copy(position = active.currentPosition, duration = active.duration) }
                handler.postDelayed(this, 500)
            }
        }
    }
    private val playbackReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioPlaybackService.ACTION_STATE) return
            val titles = intent.getStringArrayExtra(AudioPlaybackService.EXTRA_TRACK_TITLES)?.toList().orEmpty()
            playerState = playerState.copy(
                bookId = intent.getStringExtra(AudioPlaybackService.EXTRA_BOOK_ID).orEmpty(),
                title = intent.getStringExtra(AudioPlaybackService.EXTRA_TITLE).orEmpty(),
                sectionTitle = intent.getStringExtra(AudioPlaybackService.EXTRA_SECTION).orEmpty(),
                trackTitles = titles,
                trackIndex = intent.getIntExtra(AudioPlaybackService.EXTRA_TRACK_INDEX, 0),
                isLoading = intent.getBooleanExtra(AudioPlaybackService.EXTRA_LOADING, false),
                isPlaying = intent.getBooleanExtra(AudioPlaybackService.EXTRA_PLAYING, false),
                position = intent.getIntExtra(AudioPlaybackService.EXTRA_POSITION, 0),
                duration = intent.getIntExtra(AudioPlaybackService.EXTRA_DURATION, 0),
                error = intent.getStringExtra(AudioPlaybackService.EXTRA_ERROR)
            )
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this, playbackReceiver, IntentFilter(AudioPlaybackService.ACTION_STATE), ContextCompat.RECEIVER_NOT_EXPORTED)
        startService(Intent(this, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_STATE_REQUEST))
    }

    override fun onStop() {
        unregisterReceiver(playbackReceiver)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.audioBooksClient
        val archiveClient = (application as AssistantApplication).container.internetArchiveAudioClient
        val initialFavorites = preferences.getStringSet("favorites", emptySet()).orEmpty()
        offlineTracks = loadOfflineTracks()
        setContent {
            AstraTheme {
                var provider by remember { mutableStateOf(AudioProvider.LIBRIVOX) }
                if (provider == AudioProvider.LIBRIVOX) AudioBooksScreen(client, initialFavorites, playerState, downloadState, offlineTracks, { finish() }, { provider = AudioProvider.INTERNET_ARCHIVE }, { book, section, queue -> stream(book, section, queue) }, { track, book -> playOffline(track, book) }, { togglePlay() }, { seekTo(it) }, { seekBy(-10_000) }, { seekBy(30_000) }, { playCurrentBookTrack(it) }, { stopPlayback() }, { download(it) }, { id, saved ->
                    val updated = preferences.getStringSet("favorites", emptySet()).orEmpty().toMutableSet().apply { if (saved) add(id) else remove(id) }
                    preferences.edit().putStringSet("favorites", updated).apply()
                }) else InternetArchiveScreen(archiveClient, client, playerState, downloadState, { provider = AudioProvider.LIBRIVOX }, { finish() }, { item -> streamArchive(item) }, { item -> downloadArchive(item) }, { togglePlay() }, { seekTo(it) }, { seekBy(-10_000) }, { seekBy(30_000) })
            }
        }
    }

    private fun stream(book: LibriVoxBook, section: LibriVoxSection, queue: List<AudioQueueItem> = listOf(AudioQueueItem(book, section))) {
        playbackQueue = queue.ifEmpty { listOf(AudioQueueItem(book, section)) }
        queueIndex = playbackQueue.indexOfFirst { it.book.id == book.id && it.section.listen_url == section.listen_url }.takeIf { it >= 0 } ?: 0
        startQueueItem()
    }

    private fun streamArchive(item: ArchiveAudioBook) {
        if (item.audioUrl.isBlank()) return
        val book = LibriVoxBook(id = "ia-${item.identifier}", title = item.title, description = item.description, language = item.language, totaltime = item.runtime)
        val section = LibriVoxSection(title = item.audioFileName.ifBlank { "Internet Archive audio" }, listen_url = item.audioUrl)
        stream(book, section)
    }

    private fun startQueueItem() {
        val item = playbackQueue.getOrNull(queueIndex) ?: return
        val book = item.book
        val trackIndex = book.sections.indexOfFirst { it.listen_url == item.section.listen_url }.coerceAtLeast(0)
        playerState = AudioPlayerState(book.id, book.title, sectionLabel(item.section), book.sections.map(::sectionLabel), trackIndex, isLoading = true)
        val requests = playbackQueue.mapNotNull { queued ->
            queued.section.listen_url?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?.let { url ->
                    // LibriVox/Archive occasionally return legacy HTTP links.
                    // Prefer HTTPS so Android does not reject the stream as
                    // cleartext on modern target SDKs.
                    val playableUrl = url.replaceFirst("http://", "https://")
                    AudioTrackRequest(queued.book.id, queued.book.title, sectionLabel(queued.section), playableUrl)
                }
        }
        Log.i("AudioBooksActivity", "starting audio book=${book.id} track=${sectionLabel(item.section)} requests=${requests.size}")
        if (requests.isEmpty()) {
            playerState = playerState.copy(isLoading = false, error = "This audiobook has no playable audio tracks.")
            return
        }
        val selected = requests.indexOfFirst { it.bookId == book.id && it.title == sectionLabel(item.section) }.coerceAtLeast(0)
        val serviceIntent = Intent(this, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_PLAY_QUEUE
            putExtra(AudioPlaybackService.EXTRA_QUEUE, AudioPlaybackService.queueJson(requests))
            putExtra(AudioPlaybackService.EXTRA_INDEX, selected)
        }
        runCatching {
            // Always use the foreground-service entry point. Android/OEM
            // background-start rules can reject startService even from a
            // Compose click, leaving the UI stuck on "loading".
            ContextCompat.startForegroundService(this, serviceIntent)
        }
            .onFailure {
                Log.e("AudioBooksActivity", "Could not start audiobook service", it)
                playerState = playerState.copy(isLoading = false, error = "Astra could not start audio playback.")
            }
    }

    private fun playCurrentBookTrack(index: Int) {
        val book = playbackQueue.getOrNull(queueIndex)?.book ?: return
        val section = book.sections.getOrNull(index) ?: return
        stream(book, section, book.sections.map { AudioQueueItem(book, it) })
    }

    private fun togglePlay() { runCatching { startService(Intent(this, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_TOGGLE)) }.onFailure { playerState = playerState.copy(isLoading = false, error = "Playback is unavailable right now.") } }
    private fun stopPlayback() { startService(Intent(this, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_STOP)); playerState = AudioPlayerState() }
    private fun seekBy(milliseconds: Int) { seekTo(playerState.position + milliseconds) }
    private fun seekTo(milliseconds: Int) { val duration = playerState.duration; if (duration <= 0) return; val position = milliseconds.coerceIn(0, duration); startService(Intent(this, AudioPlaybackService::class.java).setAction(AudioPlaybackService.ACTION_SEEK).putExtra(AudioPlaybackService.EXTRA_POSITION, position)) }

    private fun download(book: LibriVoxBook) {
        val url = book.url_zip_file ?: return
        val request = DownloadManager.Request(Uri.parse(url)).setTitle(book.title).setDescription("Downloading the complete LibriVox audiobook").setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "${book.title.replace(Regex("[^A-Za-z0-9._-]"), "_")}.zip")
        pollDownload(downloadManager.enqueue(request), book)
    }

    private fun downloadArchive(item: ArchiveAudioBook) {
        if (item.audioUrl.isBlank()) return
        val bookId = "ia-${item.identifier}"
        val name = item.audioFileName.ifBlank { "${item.identifier}.mp3" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val request = DownloadManager.Request(Uri.parse(item.audioUrl)).setTitle(item.title).setDescription("Downloading Internet Archive audio").setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        pollFileDownload(downloadManager.enqueue(request), bookId)
    }

    private fun pollFileDownload(downloadId: Long, bookId: String) {
        handler.post(object : Runnable {
            override fun run() {
                downloadManager.query(DownloadManager.Query().setFilterById(downloadId))?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)); val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)); val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)); val complete = status == DownloadManager.STATUS_SUCCESSFUL
                        downloadState = DownloadState(bookId, if (total > 0) ((downloaded * 100) / total).toInt() else 0, downloaded, total, complete)
                        if (!complete && status != DownloadManager.STATUS_FAILED) handler.postDelayed(this, 500)
                    }
                }
            }
        })
    }

    private fun pollDownload(downloadId: Long, book: LibriVoxBook) {
        handler.post(object : Runnable {
            override fun run() {
                downloadManager.query(DownloadManager.Query().setFilterById(downloadId))?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)); val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)); val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)); val complete = status == DownloadManager.STATUS_SUCCESSFUL
                        downloadState = DownloadState(book.id, if (total > 0) ((downloaded * 100) / total).toInt() else 0, downloaded, total, complete)
                        if (complete && offlineTracks[book.id].isNullOrEmpty()) {
                            val localUri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                            downloadState = downloadState?.copy(extracting = true)
                            handler.post { extractDownloadedBook(book, localUri) }
                            return
                        }
                        if (!complete && status != DownloadManager.STATUS_FAILED) handler.postDelayed(this, 500)
                    }
                }
            }
        })
    }

    private fun extractDownloadedBook(book: LibriVoxBook, localUri: String?) {
        Thread {
            val tracks = runCatching {
                val destination = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "audiobooks/${book.id}").apply { mkdirs() }
                val input = localUri?.let { contentResolver.openInputStream(Uri.parse(it)) } ?: error("Downloaded file is unavailable")
                val files = mutableListOf<File>()
                input.use { stream -> ZipInputStream(stream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val cleanName = File(entry.name).name
                        val allowed = cleanName.endsWith(".mp3", true) || cleanName.endsWith(".m4a", true) || cleanName.endsWith(".ogg", true) || cleanName.endsWith(".wav", true)
                        if (!entry.isDirectory && allowed && cleanName.isNotBlank()) {
                            val target = File(destination, cleanName).canonicalFile
                            if (target.path.startsWith(destination.canonicalPath + File.separator)) { target.outputStream().use { out -> zip.copyTo(out) }; files += target }
                        }
                        zip.closeEntry(); entry = zip.nextEntry
                    }
                } }
                files.sortedBy { it.name }.mapIndexed { index, file -> OfflineTrack(book.sections.getOrNull(index)?.let(::sectionLabel) ?: file.name, file.absolutePath) }
            }.getOrElse { emptyList() }
            runOnUiThread {
                if (tracks.isNotEmpty()) {
                    offlineTracks = offlineTracks + (book.id to tracks)
                    saveOfflineTracks(book.id, tracks)
                    downloadState = downloadState?.copy(complete = true, extracting = false)
                } else downloadState = downloadState?.copy(extracting = false)
            }
        }.start()
    }

    private fun playOffline(track: OfflineTrack, book: LibriVoxBook) {
        val localPaths = offlineTracks[book.id].orEmpty().associateBy { it.sectionTitle }
        playbackQueue = book.sections.mapNotNull { section ->
            val source = localPaths[sectionLabel(section)]?.path ?: section.listen_url
            source?.let { AudioQueueItem(book, section.copy(listen_url = it)) }
        }
        queueIndex = playbackQueue.indexOfFirst { sectionLabel(it.section) == track.sectionTitle }.takeIf { it >= 0 } ?: 0
        startQueueItem()
    }

    private fun saveOfflineTracks(bookId: String, tracks: List<OfflineTrack>) {
        val array = JSONArray().apply { tracks.forEach { put(JSONObject().put("title", it.sectionTitle).put("path", it.path)) } }
        preferences.edit().putString("offline_$bookId", array.toString()).apply()
    }

    private fun loadOfflineTracks(): Map<String, List<OfflineTrack>> = preferences.all.keys.filter { it.startsWith("offline_") }.mapNotNull { key ->
        val bookId = key.removePrefix("offline_")
        val value = preferences.getString(key, null) ?: return@mapNotNull null
        val tracks = runCatching { val array = JSONArray(value); (0 until array.length()).map { index -> val item = array.getJSONObject(index); OfflineTrack(item.getString("title"), item.getString("path")) }.filter { File(it.path).exists() } }.getOrDefault(emptyList())
        if (tracks.isEmpty()) null else bookId to tracks
    }.toMap()

    override fun onDestroy() { handler.removeCallbacksAndMessages(null); player?.release(); player = null; super.onDestroy() }
}

@Composable
private fun AudioBooksScreen(client: AudioBooksClient, initialFavorites: Set<String>, playerState: AudioPlayerState, downloadState: DownloadState?, offlineTracks: Map<String, List<OfflineTrack>>, onBack: () -> Unit, onOpenArchive: () -> Unit, onStream: (LibriVoxBook, LibriVoxSection, List<AudioQueueItem>) -> Unit, onPlayOffline: (OfflineTrack, LibriVoxBook) -> Unit, onTogglePlay: () -> Unit, onSeek: (Int) -> Unit, onRewind: () -> Unit, onForward: () -> Unit, onSelectTrack: (Int) -> Unit, onStop: () -> Unit, onDownload: (LibriVoxBook) -> Unit, onToggleFavorite: (String, Boolean) -> Unit) {
    var query by remember { mutableStateOf("") }; var books by remember { mutableStateOf(emptyList<LibriVoxBook>()) }; var loading by remember { mutableStateOf(true) }; var loadingMore by remember { mutableStateOf(false) }; var hasMore by remember { mutableStateOf(true) }; var offset by remember { mutableStateOf(0) }; var message by remember { mutableStateOf("Loading free public-domain audiobooks...") }; var favorites by remember { mutableStateOf(initialFavorites) }; var showFavoritesOnly by remember { mutableStateOf(false) }; var detailsBook by remember { mutableStateOf<LibriVoxBook?>(null) }
    val listState = rememberLazyListState(); val scope = rememberCoroutineScope()
    fun catalogQueue(source: List<LibriVoxBook>): List<AudioQueueItem> = source.flatMap { book -> book.sections.map { section -> AudioQueueItem(book, section) } }
    fun loadFirst() { scope.launch { loading = true; offset = 0; hasMore = true; runCatching { withContext(Dispatchers.IO) { client.search(query.trim(), 0, 20) } }.onSuccess { result -> books = result.shuffled(); offset = result.size; hasMore = result.size >= 20; message = if (result.isEmpty()) "No audiobooks found." else "${result.size} audiobooks loaded — keep scrolling for more" }.onFailure { message = "The LibriVox catalog is unavailable right now." }; loading = false } }
    fun loadMore() { if (loading || loadingMore || !hasMore) return; scope.launch { loadingMore = true; runCatching { withContext(Dispatchers.IO) { client.search(query.trim(), offset, 20) } }.onSuccess { result -> books = books + result.shuffled(); offset += result.size; hasMore = result.size >= 20 }.onFailure { message = "More books could not be loaded. Scroll again to retry." }; loadingMore = false } }
    LaunchedEffect(Unit) { loadFirst() }
    LaunchedEffect(listState, books.size, loading, loadingMore, hasMore) { snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last -> if (last >= books.lastIndex - 4) loadMore() } }
    Scaffold(containerColor = MatteBlack) { padding -> Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }; Column(Modifier.weight(1f)) { Text("Audio library", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("LibriVox recordings — stream, save, or download", color = TextSecondary, fontSize = 12.sp) } }
        Spacer(Modifier.height(10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) { OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, label = { Text("Search LibriVox") }); Button(onClick = { loadFirst() }, enabled = !loading) { Text("Search") } }
        OutlinedButton(onClick = { showFavoritesOnly = !showFavoritesOnly }, modifier = Modifier.padding(top = 6.dp)) { Icon(if (showFavoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text(if (showFavoritesOnly) "Showing saved (${favorites.size})" else "Show saved (${favorites.size})", fontSize = 11.sp) }
        Text(message, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp)); Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 5.dp)) { OutlinedButton(onClick = onOpenArchive) { Text("Internet Archive", fontSize = 11.sp) }; if (books.isNotEmpty()) OutlinedButton(onClick = { val first = books.firstOrNull { it.sections.isNotEmpty() }; first?.sections?.firstOrNull()?.let { onStream(first, it, catalogQueue(books)) } }) { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("Play loaded catalog", fontSize = 11.sp) } }; if (playerState.bookId.isNotBlank()) PlayerCard(playerState, onTogglePlay, onSeek, onRewind, onForward, onSelectTrack, onStop); if (loading && books.isEmpty()) CircularProgressIndicator(color = AccentPurple, modifier = Modifier.padding(top = 14.dp))
        val visibleBooks = if (showFavoritesOnly) books.filter { favorites.contains(it.id) } else books
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) { items(visibleBooks, key = { it.id }) { book -> AudioBookCard(book, favorites.contains(book.id), downloadState?.takeIf { it.bookId == book.id }, offlineTracks[book.id].orEmpty(), client, { section -> onStream(book, section, catalogQueue(books)) }, { track -> onPlayOffline(track, book) }, { detailsBook = book }, { saved -> favorites = if (saved) favorites + book.id else favorites - book.id; onToggleFavorite(book.id, saved) }, onDownload) }; if (loadingMore) item { Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(color = AccentPurple, modifier = Modifier.size(22.dp)) } }; if (!hasMore && books.isNotEmpty()) item { Text("You have reached the end of this LibriVox search.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(18.dp)) } }
    } }
    detailsBook?.let { book -> AudioBookDetailsDialog(book, favorites.contains(book.id), client, playerState, downloadState?.takeIf { it.bookId == book.id }, offlineTracks[book.id].orEmpty(), { track -> onPlayOffline(track, book) }, { selectedBook, section -> detailsBook = null; onStream(selectedBook, section, catalogQueue(books)) }, { detailsBook = null }, { saved -> favorites = if (saved) favorites + book.id else favorites - book.id; onToggleFavorite(book.id, saved) }, onDownload) }
}

@Composable
private fun AudioBookCard(book: LibriVoxBook, favorite: Boolean, download: DownloadState?, offlineTracks: List<OfflineTrack>, client: AudioBooksClient, onStream: (LibriVoxSection) -> Unit, onPlayOffline: (OfflineTrack) -> Unit, onDetails: () -> Unit, onFavorite: (Boolean) -> Unit, onDownload: (LibriVoxBook) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { CoverImage(book.coverart_thumbnail, client, Modifier.size(72.dp)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(book.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(book.authorLabel, color = TextSecondary, fontSize = 12.sp); Text(listOfNotNull(book.language, book.totaltime, "${book.sections.size} track${if (book.sections.size == 1) "" else "s"}").joinToString(" • "), color = AccentPurple, fontSize = 11.sp) }; IconButton(onClick = { onFavorite(!favorite) }) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Save for later", tint = if (favorite) AccentPurple else TextSecondary) } }; book.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = TextSecondary, fontSize = 12.sp, maxLines = 3, modifier = Modifier.padding(top = 8.dp)) }; download?.let { DownloadProgress(it) }; if (offlineTracks.isNotEmpty()) OutlinedButton(onClick = { onPlayOffline(offlineTracks.first()) }, modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Play downloaded audio", fontSize = 11.sp) }; Spacer(Modifier.height(7.dp)); Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) { OutlinedButton(onClick = onDetails, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Info, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Details", fontSize = 11.sp) }; Button(onClick = { book.sections.firstOrNull()?.let(onStream) }, enabled = book.sections.firstOrNull()?.listen_url != null, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Stream", fontSize = 11.sp) }; OutlinedButton(onClick = { onDownload(book) }, enabled = !book.url_zip_file.isNullOrBlank(), modifier = Modifier.weight(1f)) { Icon(Icons.Default.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("ZIP", fontSize = 11.sp) } } } }
}

@Composable
private fun AudioBookDetailsDialog(book: LibriVoxBook, favorite: Boolean, client: AudioBooksClient, playerState: AudioPlayerState, download: DownloadState?, offlineTracks: List<OfflineTrack>, onPlayOffline: (OfflineTrack) -> Unit, onStream: (LibriVoxBook, LibriVoxSection) -> Unit, onClose: () -> Unit, onFavorite: (Boolean) -> Unit, onDownload: (LibriVoxBook) -> Unit) {
    var fileSize by remember { mutableStateOf<Long?>(null) }; var fileSizeLoading by remember { mutableStateOf(true) }
    LaunchedEffect(book.id) { fileSize = book.url_zip_file?.let { runCatching { withContext(Dispatchers.IO) { client.fileSize(it) } }.getOrNull() }; fileSizeLoading = false }
    AlertDialog(onDismissRequest = onClose, confirmButton = {}, title = { Row(verticalAlignment = Alignment.CenterVertically) { Text(book.title, color = TextPrimary, modifier = Modifier.weight(1f)); IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = TextPrimary) } } }, text = { Column(Modifier.fillMaxWidth().height(500.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { CoverImage(book.coverart_thumbnail, client, Modifier.size(92.dp)); Spacer(Modifier.width(10.dp)); Column { Text(book.authorLabel, color = TextSecondary, fontSize = 12.sp); Text(if (book.sections.size > 1) "Complete project • ${book.sections.size} tracks" else "Complete recording", color = AccentPurple, fontSize = 12.sp); Text(book.totaltime ?: "Duration unavailable", color = TextSecondary, fontSize = 12.sp) } }; Spacer(Modifier.height(8.dp)); Text(book.description.orEmpty(), color = TextSecondary, fontSize = 12.sp, maxLines = 6); Spacer(Modifier.height(7.dp)); Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { OutlinedButton({ onFavorite(!favorite) }) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(if (favorite) "Saved" else "Save") }; Button({ onDownload(book) }, enabled = book.url_zip_file != null) { Icon(Icons.Default.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Download ZIP") } }; Text(if (fileSizeLoading) "Checking file size..." else "ZIP size: ${formatBytes(fileSize)}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)); download?.let { if (it.extracting) Text("Extracting audio for offline playback...", color = AccentPurple, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) else DownloadProgress(it) }; if (offlineTracks.isNotEmpty()) OutlinedButton({ onPlayOffline(offlineTracks.first()) }, modifier = Modifier.fillMaxWidth().padding(top = 5.dp)) { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Play downloaded audio") }; Spacer(Modifier.height(9.dp)); Text("Tracks / sections", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold); LazyColumn { items(book.sections, key = { it.id ?: it.section_number.orEmpty() + it.title.orEmpty() }) { section -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Column(Modifier.weight(1f)) { Text(sectionLabel(section), color = TextPrimary, fontSize = 12.sp); Text(listOfNotNull(section.playtime, section.language).joinToString(" • "), color = TextSecondary, fontSize = 10.sp) }; val offline = offlineTracks.firstOrNull { it.sectionTitle == sectionLabel(section) }; IconButton(onClick = { if (offline != null) onPlayOffline(offline) else onStream(book, section) }) { Icon(if (playerState.bookId == book.id && playerState.sectionTitle == sectionLabel(section) && playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play section", tint = AccentPurple) } } } } } })
}

@Composable
private fun InternetArchiveScreen(archiveClient: InternetArchiveAudioClient, coverClient: AudioBooksClient, playerState: AudioPlayerState, downloadState: DownloadState?, onOpenLibriVox: () -> Unit, onBack: () -> Unit, onStream: (ArchiveAudioBook) -> Unit, onDownload: (ArchiveAudioBook) -> Unit, onTogglePlay: () -> Unit, onSeek: (Int) -> Unit, onRewind: () -> Unit, onForward: () -> Unit) {
    var query by remember { mutableStateOf("") }; var items by remember { mutableStateOf(emptyList<ArchiveAudioBook>()) }; var page by remember { mutableStateOf(1) }; var loading by remember { mutableStateOf(true) }; var loadingMore by remember { mutableStateOf(false) }; var hasMore by remember { mutableStateOf(true) }; var message by remember { mutableStateOf("Loading Internet Archive recordings...") }; var selected by remember { mutableStateOf<ArchiveAudioBook?>(null) }; var detailsLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    fun search(firstPage: Boolean) { scope.launch { if (firstPage) { loading = true; page = 1 } else loadingMore = true; val targetPage = if (firstPage) 1 else page + 1; runCatching { withContext(Dispatchers.IO) { archiveClient.search(query, targetPage, 20) } }.onSuccess { result -> items = if (firstPage) result else items + result; page = targetPage; hasMore = result.size >= 20; message = if (result.isEmpty() && firstPage) "No Internet Archive audio found." else "${if (firstPage) result.size else items.size} recordings available" }.onFailure { message = "Internet Archive is unavailable right now." }; loading = false; loadingMore = false } }
    fun open(item: ArchiveAudioBook, action: (ArchiveAudioBook) -> Unit) { scope.launch { detailsLoading = true; runCatching { withContext(Dispatchers.IO) { archiveClient.details(item) } }.onSuccess { detail -> selected = detail; action(detail) }.onFailure { message = "Audio details could not be loaded." }; detailsLoading = false } }
    LaunchedEffect(Unit) { search(true) }
    LaunchedEffect(listState, items.size, loading, loadingMore, hasMore) { snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last -> if (last >= items.lastIndex - 4 && hasMore && !loading && !loadingMore) search(false) } }
    Scaffold(containerColor = MatteBlack) { padding -> Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }; Column(Modifier.weight(1f)) { Text("Internet Archive", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("Open audio recordings and public collections", color = TextSecondary, fontSize = 12.sp) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 5.dp)) { OutlinedButton(onClick = onOpenLibriVox) { Text("LibriVox", fontSize = 11.sp) }; OutlinedButton(onClick = { search(true) }, enabled = !loading) { Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Refresh", fontSize = 11.sp) } }
        Spacer(Modifier.height(7.dp)); Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) { OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, label = { Text("Search archive audio") }); Button(onClick = { search(true) }, enabled = !loading) { Text("Search") } }
        Text(message, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp)); if (detailsLoading) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) { CircularProgressIndicator(Modifier.size(16.dp), color = AccentPurple, strokeWidth = 2.dp); Spacer(Modifier.width(6.dp)); Text("Resolving audio files...", color = TextSecondary, fontSize = 11.sp) }; if (playerState.bookId.isNotBlank()) PlayerCard(playerState, onTogglePlay, onSeek, onRewind, onForward); if (loading && items.isEmpty()) CircularProgressIndicator(color = AccentPurple, modifier = Modifier.padding(top = 14.dp))
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) { items(items, key = { it.identifier }) { item -> ArchiveAudioCard(item, downloadState?.takeIf { it.bookId == "ia-${item.identifier}" }, coverClient, { open(item) { selected = null; onStream(it) } }, { open(item) { selected = null; onDownload(it) } }) }; if (loadingMore) item { Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(color = AccentPurple, modifier = Modifier.size(22.dp)) } } }
    } }
    selected?.let { item -> ArchiveAudioDetailsDialog(item, coverClient, downloadState?.takeIf { it.bookId == "ia-${item.identifier}" }, { onStream(item) }, { onDownload(item) }, { selected = null }) }
}

@Composable
private fun ArchiveAudioCard(item: ArchiveAudioBook, download: DownloadState?, coverClient: AudioBooksClient, onStream: () -> Unit, onDownload: () -> Unit) { Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { CoverImage(item.imageUrl, coverClient, Modifier.size(72.dp)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(item.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(item.creator.ifBlank { "Internet Archive contributor" }, color = TextSecondary, fontSize = 12.sp); Text(listOfNotNull(item.year.takeIf { it.isNotBlank() }, item.downloads.takeIf { it > 0 }?.let { "$it downloads" }).joinToString(" • "), color = AccentPurple, fontSize = 11.sp) } }; item.description.takeIf { it.isNotBlank() }?.let { Text(it, color = TextSecondary, fontSize = 12.sp, maxLines = 3, modifier = Modifier.padding(top = 7.dp)) }; download?.let { DownloadProgress(it) }; Spacer(Modifier.height(7.dp)); Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) { OutlinedButton(onClick = onStream, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Stream", fontSize = 11.sp) }; Button(onClick = onDownload, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Download", fontSize = 11.sp) } } } } }

@Composable
private fun ArchiveAudioDetailsDialog(item: ArchiveAudioBook, coverClient: AudioBooksClient, download: DownloadState?, onStream: () -> Unit, onDownload: () -> Unit, onClose: () -> Unit) { AlertDialog(onDismissRequest = onClose, confirmButton = {}, title = { Row(verticalAlignment = Alignment.CenterVertically) { Text(item.title, color = TextPrimary, modifier = Modifier.weight(1f)); IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = TextPrimary) } } }, text = { Column(Modifier.fillMaxWidth()) { Row(verticalAlignment = Alignment.CenterVertically) { CoverImage(item.imageUrl, coverClient, Modifier.size(92.dp)); Spacer(Modifier.width(10.dp)); Column { Text(item.creator.ifBlank { "Contributor unavailable" }, color = TextSecondary, fontSize = 12.sp); Text(item.year.ifBlank { "Year unavailable" }, color = AccentPurple, fontSize = 12.sp); Text(if (item.audioSize != null) formatBytes(item.audioSize) else "Size unavailable", color = TextSecondary, fontSize = 12.sp) } }; Spacer(Modifier.height(8.dp)); Text(item.description.ifBlank { "No description supplied by Internet Archive." }, color = TextSecondary, fontSize = 12.sp, maxLines = 7); Spacer(Modifier.height(7.dp)); Text(if (item.audioFileName.isBlank()) "No playable audio file was found." else item.audioFileName, color = TextSecondary, fontSize = 11.sp); download?.let { DownloadProgress(it) }; Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) { Button(onClick = onStream, enabled = item.audioUrl.isNotBlank()) { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Stream") }; OutlinedButton(onClick = onDownload, enabled = item.audioUrl.isNotBlank()) { Icon(Icons.Default.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Download") } }; item.licenseUrl.takeIf { it.isNotBlank() }?.let { Text("License: $it", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp)) } } }) }

@Composable
private fun PlayerCard(state: AudioPlayerState, onTogglePlay: () -> Unit, onSeek: (Int) -> Unit, onRewind: () -> Unit, onForward: () -> Unit, onSelectTrack: (Int) -> Unit = {}, onStop: () -> Unit = {}) {
    var tracksExpanded by remember(state.bookId) { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), modifier = Modifier.fillMaxWidth().padding(top = 9.dp)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) { Text("Now playing", color = AccentPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold); Text(state.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(state.sectionTitle, color = TextSecondary, fontSize = 11.sp, maxLines = 1) }
                IconButton(onClick = onTogglePlay) { Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Pause or play", tint = AccentPurple) }
                IconButton(onClick = onStop) { Icon(Icons.Default.Close, "Stop playback", tint = TextPrimary) }
                if (state.trackTitles.size > 1) IconButton(onClick = { tracksExpanded = !tracksExpanded }) { Icon(if (tracksExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (tracksExpanded) "Collapse tracks" else "Show tracks", tint = TextPrimary) }
            }
            if (tracksExpanded && state.trackTitles.size > 1) {
                Text("Tracks in this audiobook • ${state.trackIndex + 1}/${state.trackTitles.size}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                state.trackTitles.take(12).forEachIndexed { index, title -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onSelectTrack(index) }.padding(vertical = 4.dp)) { Text(if (index == state.trackIndex) "▶" else "${index + 1}.", color = AccentPurple, fontSize = 11.sp, modifier = Modifier.width(27.dp)); Text(title, color = if (index == state.trackIndex) AccentPurple else TextSecondary, fontSize = 11.sp, fontWeight = if (index == state.trackIndex) FontWeight.Bold else FontWeight.Normal) }
                }
                if (state.trackTitles.size > 12) Text("Showing the first 12 tracks. Playback continues automatically.", color = TextSecondary, fontSize = 10.sp)
            }
            if (state.isLoading) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) { CircularProgressIndicator(Modifier.size(17.dp), color = AccentPurple, strokeWidth = 2.dp); Spacer(Modifier.width(7.dp)); Text("Loading audio...", color = TextSecondary, fontSize = 12.sp) }
            else { Slider(value = state.position.toFloat(), onValueChange = { onSeek(it.toInt()) }, valueRange = 0f..state.duration.coerceAtLeast(1).toFloat(), modifier = Modifier.fillMaxWidth()); Text("Buffered ${state.bufferPercent}%", color = TextSecondary, fontSize = 10.sp); Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) { Text(formatTime(state.position), color = TextSecondary, fontSize = 10.sp); Spacer(Modifier.weight(1f)); IconButton(onClick = onRewind) { Icon(Icons.Default.Replay10, "Rewind 10 seconds", tint = TextPrimary) }; IconButton(onClick = onTogglePlay) { Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Pause or play", tint = AccentPurple) }; IconButton(onClick = onForward) { Icon(Icons.Default.Forward30, "Forward 30 seconds", tint = TextPrimary) }; Spacer(Modifier.weight(1f)); Text("-${formatTime((state.duration - state.position).coerceAtLeast(0))}", color = TextSecondary, fontSize = 10.sp) } }
            state.error?.let { Text(it, color = AccentPurple, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun DownloadProgress(state: DownloadState) { Column(Modifier.fillMaxWidth().padding(top = 7.dp)) { Text(if (state.extracting) "Download complete • preparing offline playback..." else if (state.complete) "Download complete • ${formatBytes(state.total)}" else "Downloading ${state.progress}% • ${formatBytes(state.downloaded)} / ${formatBytes(state.total)}", color = AccentPurple, fontSize = 11.sp); if (!state.complete) LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 3.dp), color = AccentPurple) } }

@Composable
private fun CoverImage(url: String?, client: AudioBooksClient, modifier: Modifier) { var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }; LaunchedEffect(url) { if (!url.isNullOrBlank()) bitmap = runCatching { withContext(Dispatchers.IO) { val bytes = client.coverBytes(url); BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } }.getOrNull() }; if (bitmap != null) Image(bitmap!!.asImageBitmap(), "Audiobook cover", modifier, contentScale = ContentScale.Crop) else Card(modifier, shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant)) { Icon(Icons.Default.MenuBook, null, tint = AccentPurple, modifier = Modifier.padding(20.dp)) } }

private fun sectionLabel(section: LibriVoxSection): String { val title = section.title?.takeIf { it.isNotBlank() }; val number = section.section_number?.takeIf { it.isNotBlank() }?.let { if (title?.contains("prologue", ignoreCase = true) == true) "Prologue" else "Track $it" }; return listOfNotNull(number, title).joinToString(" — ").ifBlank { "Audio section" } }
private fun formatTime(milliseconds: Int): String { val seconds = (milliseconds / 1000).coerceAtLeast(0); return "%d:%02d".format(seconds / 60, seconds % 60) }
private fun formatBytes(bytes: Long?): String { if (bytes == null || bytes <= 0) return "size unavailable"; val units = arrayOf("B", "KB", "MB", "GB"); var value = bytes.toDouble(); var index = 0; while (value >= 1024 && index < units.lastIndex) { value /= 1024; index++ }; return "%.1f %s".format(value, units[index]) }
