package com.envisio.astra.research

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.AssistantApplication
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary
import kotlinx.coroutines.launch

class WikipediaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as AssistantApplication).container.wikimediaClient
        setContent { WikipediaScreen(client) { finish() } }
    }
}

@Composable
private fun WikipediaScreen(client: WikimediaClient, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<WikimediaPage>()) }
    var article by remember { mutableStateOf<WikimediaArticle?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    fun search() {
        if (query.isBlank()) return
        loading = true; error = null; article = null
        scope.launch {
            runCatching { client.search(query.trim()) }.onSuccess { results = it }
                .onFailure { error = "Wikipedia is unavailable right now. Check your connection and try again." }
            loading = false
        }
    }
    AstraTheme {
        Scaffold(containerColor = MatteBlack) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }
                    Column(Modifier.weight(1f)) { Text("Wikipedia", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("Explore reference articles inside Astra", color = TextSecondary, fontSize = 12.sp) }
                }
                Spacer(Modifier.height(12.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Reference library", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Search topics, read summaries, and open the full article when you need more detail.", color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                            OutlinedTextField(query, { query = it }, Modifier.weight(1f), label = { Text("Search Wikipedia") }, singleLine = true)
                            IconButton(onClick = ::search, enabled = !loading) { Icon(Icons.Default.Search, "Search", tint = AccentPurple) }
                        }
                        Button(onClick = ::search, enabled = query.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            if (loading) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Search, null, Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text("Search reference articles")
                        }
                    }
                }
                error?.let { Text(it, color = AccentPurple, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)) }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    article?.let { current ->
                        Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(current.title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text("Wikipedia article", color = AccentPurple, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                                Text(current.extract.ifBlank { "No article summary was returned." }, color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                                    OutlinedButton(onClick = { article = null }) { Text("Back to results") }
                                    OutlinedButton(onClick = { uriHandler.openUri(current.link) }) { Icon(Icons.Default.OpenInNew, null, Modifier.size(15.dp)); Spacer(Modifier.width(5.dp)); Text("Open full article") }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    results.forEach { page ->
                        Card(colors = CardDefaults.cardColors(containerColor = MatteSurface), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                Text(page.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(page.description ?: page.excerpt ?: "Wikipedia reference", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                                Button(onClick = { scope.launch { loading = true; runCatching { client.article(page.key) }.onSuccess { article = it }.onFailure { error = "This article could not be loaded." }; loading = false } }, modifier = Modifier.padding(top = 8.dp)) { Text("Read in Astra") }
                            }
                        }
                    }
                    if (!loading && results.isEmpty() && article == null) Text("Search for a topic such as photosynthesis, economics, or world history.", color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 16.dp))
                }
            }
        }
    }
}
