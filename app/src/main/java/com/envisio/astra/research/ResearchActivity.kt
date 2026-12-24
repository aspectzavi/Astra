package com.envisio.astra.research

import android.os.Bundle
import android.text.Html
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.asImageBitmap
import com.envisio.astra.AssistantApplication
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ResearchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as AssistantApplication).container
        setContent { ResearchScreen(container.openAlexClient, container.crossrefClient, container.wikimediaClient, container.triviaClient) { finish() } }
    }
}

private enum class ResearchTab(val label: String) { RESEARCH("Academic research"), PRACTICE("Practice quiz") }

@Composable
private fun ResearchScreen(openAlex: OpenAlexClient, crossref: CrossrefClient, wikimedia: WikimediaClient, trivia: TriviaClient, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(ResearchTab.RESEARCH) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var works by remember { mutableStateOf(emptyList<OpenAlexWork>()) }
    var publications by remember { mutableStateOf(emptyList<CrossrefWork>()) }
    var questions by remember { mutableStateOf(emptyList<TriviaQuestion>()) }
    var questionIndex by remember { mutableStateOf(0) }
    var selectedAnswer by remember { mutableStateOf<String?>(null) }
    var score by remember { mutableStateOf(0) }
    var quizCount by remember { mutableStateOf(10) }
    var quizDifficulty by remember { mutableStateOf("Any") }
    var completedScore by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val answerSets = remember(questions) { questions.map { question -> question.answers.map(::decodeHtml) } }

    fun load() {
        loading = true; error = null
        scope.launch {
            runCatching {
                when (tab) {
                    ResearchTab.RESEARCH -> {
                        val (a, c) = coroutineScope {
                            val alex = async { openAlex.search(query) }
                            val cross = async { crossref.search(query) }
                            alex.await() to cross.await()
                        }
                        works = a; publications = c
                    }
                    ResearchTab.PRACTICE -> {
                        questions = trivia.questions(quizCount, quizDifficulty.takeUnless { it == "Any" })
                        questionIndex = 0; selectedAnswer = null; score = 0; completedScore = null
                    }
                }
            }.onFailure { error = it.message ?: "Unable to load this resource right now." }
            loading = false
        }
    }

    AstraTheme {
        Scaffold(containerColor = MatteBlack) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = TextPrimary) }
                    Column(Modifier.weight(1f)) { Text("Research & quizzes", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text("Free study resources for your next lesson", color = TextSecondary, fontSize = 12.sp) }
                }
                TabRow(selectedTabIndex = tab.ordinal, containerColor = MatteBlack, contentColor = AccentPurple) { ResearchTab.values().forEach { item -> Tab(tab == item, { tab = item }, text = { Text(item.label, fontSize = 12.sp) }) } }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    if (tab != ResearchTab.PRACTICE) {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Find papers and publications") }, singleLine = true)
                    } else {
                        Text("Build a quick general-knowledge quiz and practise one question at a time.", color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("Number of questions", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                            listOf(5, 10, 15, 20, 30).forEach { count ->
                                FilterChip(selected = quizCount == count, onClick = { quizCount = count }, label = { Text(count.toString()) })
                            }
                        }
                        Text("Difficulty", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                            listOf("Any", "Easy", "Medium", "Hard").forEach { difficulty ->
                                FilterChip(selected = quizDifficulty == difficulty, onClick = { quizDifficulty = difficulty }, label = { Text(difficulty) })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = ::load, enabled = !loading, modifier = Modifier.fillMaxWidth()) { if (loading) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp) else Icon(if (tab == ResearchTab.PRACTICE) Icons.Default.Refresh else Icons.Default.OpenInNew, null, Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text(if (tab == ResearchTab.PRACTICE) "Start new quiz" else "Search") }
                    error?.let { Text(it, color = AccentPurple, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)) }
                    Spacer(Modifier.height(12.dp))
                    when (tab) {
                        ResearchTab.RESEARCH -> {
                            Text("Research results", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            if (works.isNotEmpty() || publications.isNotEmpty()) Text("${works.size + publications.size} results from two scholarly indexes", color = TextSecondary, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            Text("OpenAlex", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            works.forEach { work -> ResourceCard(work.title, listOfNotNull(work.publicationYear?.toString(), if (work.openAccess?.isOpenAccess == true) "Open access" else null).joinToString(" • "), work.link, uriHandler) }
                            Spacer(Modifier.height(8.dp)); Text("Crossref publications", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            publications.forEach { item -> ResourceCard(item.displayTitle, listOfNotNull(item.authorLabel.takeIf { it.isNotBlank() }, item.year?.toString(), item.publisher).joinToString(" • "), item.link, uriHandler) }
                            if (works.isEmpty() && publications.isEmpty()) EmptyHint("Search for biology, mathematics, climate science, or another subject.")
                        }
                        ResearchTab.PRACTICE -> {
                            if (questions.isEmpty() && completedScore != null) {
                                QuizSummary(completedScore ?: 0, quizCount, ::load)
                            } else {
                                QuizContent(questions, answerSets, questionIndex, selectedAnswer, score, { answer ->
                                    if (selectedAnswer == null) {
                                        selectedAnswer = answer
                                        if (answer == decodeHtml(questions[questionIndex].correct_answer)) score++
                                    }
                                }, {
                                    if (questionIndex < questions.lastIndex) {
                                        questionIndex++; selectedAnswer = null
                                    } else {
                                        completedScore = score; questions = emptyList(); questionIndex = 0; selectedAnswer = null
                                    }
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResourceCard(title: String, subtitle: String, link: String, uriHandler: androidx.compose.ui.platform.UriHandler, imageUrl: String? = null, wikimedia: WikimediaClient? = null, onRead: (() -> Unit)? = null) {
    Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), colors = CardDefaults.cardColors(containerColor = MatteSurface)) {
        var image by remember(imageUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(imageUrl) {
            if (!imageUrl.isNullOrBlank() && wikimedia != null) image = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = wikimedia.thumbnailBytes(imageUrl)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }.getOrNull()
        }
        Column(Modifier.padding(14.dp)) { if (image != null) Image(image!!.asImageBitmap(), "Reference image", Modifier.fillMaxWidth().height(150.dp), contentScale = ContentScale.Crop); Text(decodeHtml(title), color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); if (subtitle.isNotBlank()) Text(decodeHtml(subtitle), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)); if (!imageUrl.isNullOrBlank() && image == null) Text("Illustrated reference available", color = AccentPurple, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)); Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 7.dp)) { if (onRead != null) OutlinedButton(onClick = onRead) { Text("Read in Astra", fontSize = 11.sp) }; if (link.isNotBlank()) OutlinedButton({ uriHandler.openUri(link) }) { Icon(Icons.Default.OpenInNew, null, Modifier.size(15.dp)); Spacer(Modifier.width(5.dp)); Text("Open source", fontSize = 11.sp) } } }
    }
}

@Composable
private fun ArticleCard(article: WikimediaArticle, uriHandler: androidx.compose.ui.platform.UriHandler, onClose: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(article.title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("×", color = AccentPurple, fontSize = 22.sp, modifier = Modifier.padding(start = 8.dp)) }
            Text("Wikipedia article", color = AccentPurple, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            Text(article.extract.ifBlank { "No article text was returned." }, color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 10.dp)) { OutlinedButton(onClick = onClose) { Text("Close") }; OutlinedButton(onClick = { uriHandler.openUri(article.link) }) { Icon(Icons.Default.OpenInNew, null, Modifier.size(15.dp)); Spacer(Modifier.width(5.dp)); Text("Open on Wikipedia") } }
        }
    }
}

@Composable
private fun QuizContent(questions: List<TriviaQuestion>, answerSets: List<List<String>>, index: Int, selected: String?, score: Int, onAnswer: (String) -> Unit, onNext: () -> Unit) {
    if (questions.isEmpty()) { EmptyHint("Choose the question count and tap Start new quiz."); return }
    val question = questions[index]; val correct = decodeHtml(question.correct_answer)
    val answers = answerSets.getOrNull(index).orEmpty()
    Text("Question ${index + 1} of ${questions.size} • Score $score", color = TextSecondary, fontSize = 12.sp); Spacer(Modifier.height(10.dp))
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface)) { Column(Modifier.padding(16.dp)) {
        Text(decodeHtml(question.question), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp); Spacer(Modifier.height(12.dp))
        answers.forEach { raw -> val answer = decodeHtml(raw); OutlinedButton({ onAnswer(answer) }, enabled = selected == null, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(if (selected == answer) "✓ $answer" else answer, fontSize = 13.sp) } }
        selected?.let { Text(if (it == correct) "Correct — well done." else "Correct answer: $correct", color = AccentPurple, fontSize = 13.sp, modifier = Modifier.padding(top = 9.dp)) }
        if (selected != null) Button(onClick = onNext, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (index == questions.lastIndex) "Finish quiz" else "Next question") }
    } }
}

@Composable
private fun QuizSummary(score: Int, total: Int, onRestart: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MatteSurface)) {
        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Quiz complete", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("You scored $score out of $total", color = AccentPurple, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text("Review the topics you missed, then try another set with a different difficulty.", color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
            Button(onClick = onRestart, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Start another quiz") }
        }
    }
}

@Composable private fun EmptyHint(text: String) { Text(text, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 14.dp)) }
private fun decodeHtml(value: String): String = Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
