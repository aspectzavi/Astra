package com.envisio.astra.books

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.MatteSurfaceVariant
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary

class BookDetailsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val author = intent.getStringExtra(EXTRA_AUTHOR).orEmpty()
        val year = intent.getIntExtra(EXTRA_YEAR, 0).takeIf { it > 0 }
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val downloadUrl = intent.getStringExtra(EXTRA_DOWNLOAD_URL).orEmpty()
        val provider = intent.getStringExtra(EXTRA_PROVIDER).orEmpty()
        val description = intent.getStringExtra(EXTRA_DESCRIPTION).orEmpty()
        setContent {
            AstraTheme {
                BookDetailsScreen(
                    title = title,
                    author = author,
                    year = year,
                    provider = provider,
                    description = description,
                    readable = downloadUrl.isNotBlank(),
                    onBack = { finish() },
                    onRead = { startActivity(Intent(this, ReaderActivity::class.java).putExtra(ReaderActivity.EXTRA_URL, url).putExtra(ReaderActivity.EXTRA_TITLE, title)) },
                    onProvider = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                )
            }
        }
    }

    companion object {
        const val EXTRA_TITLE = "book_title"
        const val EXTRA_AUTHOR = "book_author"
        const val EXTRA_YEAR = "book_year"
        const val EXTRA_URL = "book_url"
        const val EXTRA_DOWNLOAD_URL = "book_download_url"
        const val EXTRA_PROVIDER = "book_provider"
        const val EXTRA_DESCRIPTION = "book_description"
    }
}

@Composable
private fun BookDetailsScreen(
    title: String,
    author: String,
    year: Int?,
    provider: String,
    description: String,
    readable: Boolean,
    onBack: () -> Unit,
    onRead: () -> Unit,
    onProvider: () -> Unit
) {
    Scaffold(containerColor = MatteBlack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack) { Icon(Icons.Default.Book, "Back", tint = AccentPurple) }
                Text("Book details", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(18.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MatteSurfaceVariant), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Icon(Icons.Default.MenuBook, null, tint = AccentPurple, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(12.dp))
                    Text(title, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(author, color = TextSecondary, fontSize = 14.sp)
                    Text(provider, color = AccentPurple, fontSize = 12.sp)
                    year?.let { Text("First published $it", color = TextSecondary, fontSize = 12.sp) }
                    if (description.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(description, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 6)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (readable) "This book has an online reading or downloadable option from its provider."
                        else "This book may be borrow-only or preview-only. Astra will take you to the official provider page.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(onClick = onRead, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.MenuBook, null); Spacer(Modifier.height(1.dp)); Text("Read inside Astra")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onProvider, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.OpenInNew, null); Spacer(Modifier.height(1.dp)); Text("Open official page")
            }
        }
    }
}
