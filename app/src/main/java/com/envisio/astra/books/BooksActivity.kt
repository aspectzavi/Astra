package com.envisio.astra.books

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Environment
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URL
import android.graphics.BitmapFactory
import android.widget.Toast

class BooksActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("astra_books", MODE_PRIVATE) }
    private var downloadReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.booksClient
        setContent {
            AstraTheme {
                BooksScreen(
                    onBack = { finish() },
                    searchBooks = { query, provider ->
                        when (provider) {
                            BookProvider.ALL -> client.searchAll(query)
                            BookProvider.OPEN_LIBRARY -> client.search(query)
                            BookProvider.GUTENBERG -> client.searchGutenberg(query)
                            BookProvider.INTERNET_ARCHIVE -> client.searchInternetArchive(query)
                        }
                    },
                    loadNewReleases = { provider -> client.newReleases(provider) },
                    onRead = { book -> openReader(book) },
                    onDetails = { book -> openDetails(book) },
                    onDownload = { book -> downloadBook(book) },
                    savedBooks = loadSavedBooks(),
                    onToggleSaved = { book -> toggleSaved(book) }
                )
            }
        }
    }

    override fun onDestroy() {
        downloadReceiver?.let { runCatching { unregisterReceiver(it) } }
        downloadReceiver = null
        super.onDestroy()
    }

    private fun openReader(book: OpenLibraryBook) {
        startActivity(Intent(this, ReaderActivity::class.java).apply {
            putExtra(ReaderActivity.EXTRA_URL, book.workUrl)
            putExtra(ReaderActivity.EXTRA_TITLE, book.title)
        })
    }

    private fun openDetails(book: OpenLibraryBook) {
        startActivity(Intent(this, BookDetailsActivity::class.java).apply {
            putExtra(BookDetailsActivity.EXTRA_TITLE, book.title)
            putExtra(BookDetailsActivity.EXTRA_AUTHOR, book.authorLabel)
            putExtra(BookDetailsActivity.EXTRA_YEAR, book.firstPublishYear ?: 0)
            putExtra(BookDetailsActivity.EXTRA_URL, book.workUrl)
            putExtra(BookDetailsActivity.EXTRA_DOWNLOAD_URL, book.ebookUrl.firstOrNull().orEmpty())
            putExtra(BookDetailsActivity.EXTRA_PROVIDER, book.provider)
            putExtra(BookDetailsActivity.EXTRA_DESCRIPTION, book.description)
        })
    }

    private fun downloadBook(book: OpenLibraryBook) {
        val url = book.ebookUrl.firstOrNull()
        if (url.isNullOrBlank()) {
            openReader(book)
            return
        }
        val extension = when {
            url.contains(".pdf", ignoreCase = true) -> "pdf"
            url.contains(".txt", ignoreCase = true) -> "txt"
            else -> "epub"
        }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(book.title)
            .setDescription("Downloading from the book provider")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Astra/${safeFileName(book.title)}.$extension")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        try {
            val downloadId = getSystemService(DownloadManager::class.java).enqueue(request)
            Toast.makeText(this, "Download started. Check Downloads/Astra", Toast.LENGTH_SHORT).show()
            if (extension == "pdf") registerPdfCompletion(downloadId, book.title)
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to download this file. Opening the official page.", Toast.LENGTH_SHORT).show()
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(book.workUrl)))
        }
    }

    private fun registerPdfCompletion(downloadId: Long, title: String) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
                val query = DownloadManager.Query().setFilterById(downloadId)
                getSystemService(DownloadManager::class.java).query(query)?.use { cursor ->
                    if (!cursor.moveToFirst()) return
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (status != DownloadManager.STATUS_SUCCESSFUL) return
                    val localUri = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)) ?: return
                    startActivity(Intent(this@BooksActivity, com.envisio.astra.MainActivity::class.java).apply {
                        action = com.envisio.astra.MainActivity.ACTION_IMPORT_BOOK_PDF
                        data = Uri.parse(localUri)
                        putExtra(com.envisio.astra.MainActivity.EXTRA_IMPORTED_BOOK_TITLE, title)
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                }
            }
        }
        downloadReceiver = receiver
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
    }

    private fun loadSavedBooks(): List<OpenLibraryBook> = preferences.getStringSet(KEY_SAVED, emptySet())
        .orEmpty().mapNotNull { runCatching { Json.decodeFromString<OpenLibraryBook>(it) }.getOrNull() }

    private fun toggleSaved(book: OpenLibraryBook) {
        val current = loadSavedBooks().toMutableList()
        val existing = current.indexOfFirst { it.key == book.key && it.title == book.title }
        if (existing >= 0) current.removeAt(existing) else current.add(book)
        preferences.edit().putStringSet(KEY_SAVED, current.map { Json.encodeToString(it) }.toSet()).apply()
    }

    private fun safeFileName(value: String): String = value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)

    companion object { private const val KEY_SAVED = "saved_books" }
}

private enum class BooksTab { CATALOG, NEW_RELEASES, FAVORITES }

@Composable
private fun BooksScreen(
    onBack: () -> Unit,
    searchBooks: suspend (String, BookProvider) -> List<OpenLibraryBook>,
    loadNewReleases: suspend (BookProvider) -> List<OpenLibraryBook>,
    onRead: (OpenLibraryBook) -> Unit,
    onDetails: (OpenLibraryBook) -> Unit,
    onDownload: (OpenLibraryBook) -> Unit,
    savedBooks: List<OpenLibraryBook>,
    onToggleSaved: (OpenLibraryBook) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var catalogBooks by remember { mutableStateOf(emptyList<OpenLibraryBook>()) }
    var newBooks by remember { mutableStateOf(emptyList<OpenLibraryBook>()) }
    var savedLibrary by remember { mutableStateOf(savedBooks) }
    var selectedTab by remember { mutableStateOf(BooksTab.NEW_RELEASES) }
    var selectedProvider by remember { mutableStateOf(BookProvider.ALL) }
    var isLoading by remember { mutableStateOf(true) }
    var readableOnly by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Loading new releases…") }
    val scope = rememberCoroutineScope()

    fun loadReleases(provider: BookProvider = selectedProvider) {
        scope.launch {
            isLoading = true
            message = "Loading ${provider.label}…"
            runCatching { loadNewReleases(provider) }.onSuccess {
                newBooks = it
                if (catalogBooks.isEmpty()) catalogBooks = it
                message = if (it.isEmpty()) "No new releases found." else "${it.size} new study books"
            }.onFailure { message = "The book catalog is unavailable right now." }
            isLoading = false
        }
    }

    fun search(provider: BookProvider = selectedProvider) {
        if (query.isBlank()) {
            selectedTab = BooksTab.NEW_RELEASES
            loadReleases()
            return
        }
        scope.launch {
            isLoading = true
            selectedTab = BooksTab.CATALOG
            message = "Searching the remote catalog…"
            runCatching { searchBooks(query, provider) }.onSuccess {
                catalogBooks = it
                message = if (it.isEmpty()) "No books found. Try another search." else "${it.size} books found"
            }.onFailure { message = "The book catalog is unavailable right now. Try again later." }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadReleases() }

    val allBooks = when (selectedTab) {
        BooksTab.CATALOG -> catalogBooks
        BooksTab.NEW_RELEASES -> newBooks
        BooksTab.FAVORITES -> savedLibrary
    }
    val visibleBooks = allBooks.filter { !readableOnly || it.ebookUrl.isNotEmpty() || it.ebookAccess == "public" }

    Scaffold(containerColor = MatteBlack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack) { Icon(Icons.Default.Book, "Back to Astra", tint = AccentPurple) }
                Column(Modifier.weight(1f)) {
                    Text("Astra Books", color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("Discover, read, and study", color = TextSecondary, fontSize = 13.sp)
                }
                Icon(Icons.Default.MenuBook, null, tint = AccentPurple)
            }
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Your study library", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Browse remote catalogs without increasing Astra’s APK size.", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Search title, author, subject") })
                        IconButton(onClick = { search() }) { Icon(Icons.Default.Search, "Search", tint = AccentPurple) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                TabButton("Catalog", selectedTab == BooksTab.CATALOG, Modifier.weight(1f)) { selectedTab = BooksTab.CATALOG; if (catalogBooks.isEmpty()) search() }
                TabButton("New releases", selectedTab == BooksTab.NEW_RELEASES, Modifier.weight(1f)) { selectedTab = BooksTab.NEW_RELEASES; if (newBooks.isEmpty()) loadReleases() }
                TabButton("Favorites ${savedLibrary.size}", selectedTab == BooksTab.FAVORITES, Modifier.weight(1f)) { selectedTab = BooksTab.FAVORITES }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                items(BookProvider.values().toList()) { provider ->
                    Button(
                        onClick = {
                            selectedProvider = provider
                            if (selectedTab == BooksTab.NEW_RELEASES) loadReleases(provider)
                            if (selectedTab == BooksTab.CATALOG) search(provider)
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (selectedProvider == provider) AccentPurple else MatteSurface)
                    ) { Text(provider.label, fontSize = 10.sp, maxLines = 1) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(message, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { readableOnly = !readableOnly }) { Text(if (readableOnly) "All books" else "Readable", fontSize = 11.sp) }
            }
            Spacer(Modifier.height(6.dp))
            if (isLoading) {
                CircularProgressIndicator(Modifier.size(28.dp), color = AccentPurple)
            } else if (visibleBooks.isEmpty()) {
                Text(if (selectedTab == BooksTab.FAVORITES) "Save books to build your library." else "No books match this view.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize()) {
                    items(visibleBooks, key = { it.key + it.title }) { book ->
                        val isSaved = savedLibrary.any { it.key == book.key && it.title == book.title }
                        BookCard(book, isSaved, onRead, onDetails, onDownload) { selected ->
                            onToggleSaved(selected)
                            savedLibrary = savedLibrary.toMutableList().also { current ->
                                val index = current.indexOfFirst { it.key == selected.key && it.title == selected.title }
                                if (index >= 0) current.removeAt(index) else current.add(selected)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp), colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (selected) AccentPurple else MatteSurface)) {
        Text(label, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun BookCard(
    book: OpenLibraryBook,
    isSaved: Boolean,
    onRead: (OpenLibraryBook) -> Unit,
    onDetails: (OpenLibraryBook) -> Unit,
    onDownload: (OpenLibraryBook) -> Unit,
    onToggleSaved: (OpenLibraryBook) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RemoteBookCover(book.coverUrl)
                Spacer(Modifier.size(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(book.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    Text(book.authorLabel, color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                    Text(book.provider, color = AccentPurple, fontSize = 10.sp, maxLines = 1)
                    book.firstPublishYear?.let { Text("First published $it", color = TextSecondary, fontSize = 11.sp) }
                }
                IconButton(onClick = { onToggleSaved(book) }) { Icon(if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Favorite", tint = AccentPurple) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onDetails(book) }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("Details", fontSize = 10.sp) }
                OutlinedButton(onClick = { onRead(book) }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("Read here", fontSize = 10.sp) }
                Button(onClick = { onDownload(book) }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                    Icon(if (book.ebookUrl.isEmpty()) Icons.Default.OpenInNew else Icons.Default.Download, null, modifier = Modifier.size(14.dp)); Spacer(Modifier.size(3.dp)); Text(if (book.ebookUrl.isEmpty()) "Open" else "Get", fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun RemoteBookCover(url: String?) {
    val image = produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, key1 = url) {
        value = if (url.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }.value
    if (image == null) {
        Icon(Icons.Default.MenuBook, null, tint = AccentPurple, modifier = Modifier.size(48.dp))
    } else {
        androidx.compose.foundation.Image(image, contentDescription = "Book cover", modifier = Modifier.size(width = 48.dp, height = 64.dp), contentScale = ContentScale.Crop)
    }
}
