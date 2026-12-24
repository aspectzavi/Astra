package com.envisio.astra.research

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenAlexResponse(val results: List<OpenAlexWork> = emptyList())

@Serializable
data class OpenAlexWork(
    val id: String = "",
    val title: String = "Untitled work",
    @SerialName("publication_year") val publicationYear: Int? = null,
    val doi: String? = null,
    @SerialName("primary_location") val primaryLocation: OpenAlexLocation? = null,
    @SerialName("open_access") val openAccess: OpenAlexAccess? = null
) {
    val link: String
        get() = primaryLocation?.landingPageUrl?.takeIf { it.isNotBlank() }
            ?: primaryLocation?.pdfUrl?.takeIf { it.isNotBlank() }
            ?: doi?.let { if (it.startsWith("http")) it else "https://doi.org/$it" }
            ?: id
}

@Serializable
data class OpenAlexLocation(
    @SerialName("landing_page_url") val landingPageUrl: String? = null,
    @SerialName("pdf_url") val pdfUrl: String? = null
)

@Serializable
data class OpenAlexAccess(@SerialName("is_oa") val isOpenAccess: Boolean = false)

class OpenAlexClient(private val httpClient: HttpClient) {
    suspend fun search(query: String): List<OpenAlexWork> = httpClient.get("https://api.openalex.org/works") {
        parameter("search", query.trim().ifBlank { "education" })
        parameter("per-page", 20)
        parameter("sort", "relevance_score:desc")
    }.body<OpenAlexResponse>().results
}

@Serializable
data class CrossrefResponse(val message: CrossrefMessage = CrossrefMessage())

@Serializable
data class CrossrefMessage(val items: List<CrossrefWork> = emptyList())

@Serializable
data class CrossrefWork(
    val title: List<String> = emptyList(),
    @SerialName("DOI") val doi: String? = null,
    val URL: String? = null,
    val publisher: String? = null,
    val author: List<CrossrefAuthor> = emptyList(),
    val published: CrossrefDate? = null
) {
    val displayTitle: String get() = title.firstOrNull().orEmpty().ifBlank { "Untitled publication" }
    val authorLabel: String get() = author.firstOrNull()?.let { listOfNotNull(it.given, it.family).joinToString(" ") }.orEmpty()
    val year: Int? get() = published?.dateParts?.firstOrNull()?.firstOrNull()
    val link: String get() = URL ?: doi?.let { "https://doi.org/$it" }.orEmpty()
}

@Serializable
data class CrossrefAuthor(val given: String? = null, val family: String? = null)

@Serializable
data class CrossrefDate(@SerialName("date-parts") val dateParts: List<List<Int>> = emptyList())

class CrossrefClient(private val httpClient: HttpClient) {
    suspend fun search(query: String): List<CrossrefWork> = httpClient.get("https://api.crossref.org/works") {
        parameter("query.bibliographic", query.trim().ifBlank { "education" })
        parameter("rows", 20)
        parameter("select", "title,DOI,URL,publisher,author,published")
    }.body<CrossrefResponse>().message.items
}

@Serializable
data class WikimediaSearchResponse(val pages: List<WikimediaPage> = emptyList())

@Serializable
data class WikimediaPage(
    val id: Int = 0,
    val key: String = "",
    val title: String = "",
    val description: String? = null,
    val excerpt: String? = null,
    val thumbnail: WikimediaThumbnail? = null
) {
    val link: String get() = "https://en.wikipedia.org/wiki/${key.replace(" ", "_")}"
}

@Serializable
data class WikimediaThumbnail(val url: String = "", val width: Int = 0, val height: Int = 0)

@Serializable
data class WikipediaArticleResponse(val query: WikipediaQuery = WikipediaQuery())

@Serializable
data class WikipediaQuery(val pages: Map<String, WikipediaArticlePage> = emptyMap())

@Serializable
data class WikipediaArticlePage(
    val title: String = "",
    val extract: String = "",
    @SerialName("fullurl") val fullUrl: String? = null,
)

data class WikimediaArticle(val title: String, val extract: String, val link: String)

class WikimediaClient(private val httpClient: HttpClient) {
    suspend fun search(query: String): List<WikimediaPage> = httpClient.get("https://en.wikipedia.org/w/rest.php/v1/search/page") {
        parameter("q", query.trim().ifBlank { "education" })
        parameter("limit", 20)
    }.body<WikimediaSearchResponse>().pages

    suspend fun thumbnailBytes(url: String): ByteArray = httpClient.get(url).body()

    /** Loads article text remotely; no encyclopedia content is bundled in the APK. */
    suspend fun article(key: String): WikimediaArticle {
        val response = httpClient.get("https://en.wikipedia.org/w/api.php") {
            parameter("action", "query")
            parameter("prop", "extracts|info")
            parameter("explaintext", "1")
            parameter("exsectionformat", "plain")
            parameter("inprop", "url")
            parameter("redirects", "1")
            parameter("format", "json")
            parameter("titles", key)
        }.body<WikipediaArticleResponse>()
        val page = response.query.pages.values.firstOrNull { it.extract.isNotBlank() } ?: error("Wikipedia article not found.")
        return WikimediaArticle(page.title, page.extract, page.fullUrl ?: "https://en.wikipedia.org/wiki/${page.title.replace(" ", "_")}")
    }
}

@Serializable
data class TriviaResponse(val response_code: Int = -1, val results: List<TriviaQuestion> = emptyList())

@Serializable
data class TriviaQuestion(
    val category: String = "",
    val type: String = "multiple",
    val difficulty: String = "medium",
    val question: String = "",
    val correct_answer: String = "",
    val incorrect_answers: List<String> = emptyList()
) {
    val answers: List<String> get() = (incorrect_answers + correct_answer).shuffled()
}

class TriviaClient(private val httpClient: HttpClient) {
    suspend fun questions(amount: Int = 10, difficulty: String? = null): List<TriviaQuestion> = httpClient.get("https://opentdb.com/api.php") {
        parameter("amount", amount.coerceIn(1, 50))
        parameter("type", "multiple")
        difficulty?.let { parameter("difficulty", it) }
    }.body<TriviaResponse>().let { response ->
        if (response.response_code != 0) error("Trivia service returned no questions")
        response.results
    }
}
