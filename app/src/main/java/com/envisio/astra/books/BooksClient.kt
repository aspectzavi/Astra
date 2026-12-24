package com.envisio.astra.books

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class BookProvider(val label: String) {
    ALL("All providers"),
    OPEN_LIBRARY("Open Library"),
    GUTENBERG("Project Gutenberg"),
    INTERNET_ARCHIVE("Internet Archive")
}

@Serializable
data class OpenLibrarySearchResponse(
    val docs: List<OpenLibraryBook> = emptyList()
)

@Serializable
data class OpenLibraryBook(
    val key: String = "",
    val title: String = "Untitled book",
    @SerialName("author_name") val authors: List<String> = emptyList(),
    @SerialName("first_publish_year") val firstPublishYear: Int? = null,
    @SerialName("cover_i") val coverId: Long? = null,
    @SerialName("ebook_access") val ebookAccess: String? = null,
    @SerialName("ebook_url") val ebookUrl: List<String> = emptyList(),
    val ia: List<String> = emptyList(),
    val provider: String = "Open Library",
    val readUrl: String = "",
    val description: String = "",
    val coverUrlOverride: String = ""
) {
    val authorLabel: String
        get() = authors.firstOrNull() ?: "Author unavailable"

    val workUrl: String
        get() = readUrl.ifBlank { if (key.startsWith("/")) "https://openlibrary.org$key" else "https://openlibrary.org/works/$key" }

    val coverUrl: String?
        get() = coverUrlOverride.ifBlank { coverId?.let { "https://covers.openlibrary.org/b/id/${it}-M.jpg" } }
}

class BooksClient(private val httpClient: HttpClient) {
    suspend fun search(query: String, page: Int = 1, sort: String? = null): List<OpenLibraryBook> {
        return httpClient.get("https://openlibrary.org/search.json") {
            parameter("q", query.trim().ifBlank { "education" })
            parameter("page", page)
            parameter("limit", 50)
            sort?.let { parameter("sort", it) }
            parameter("fields", "key,title,author_name,first_publish_year,cover_i,ebook_access,ebook_url,ia")
        }.body<OpenLibrarySearchResponse>().docs
    }

    suspend fun searchGutenberg(query: String): List<OpenLibraryBook> {
        val response = httpClient.get("https://gutendex.com/books/") {
            parameter("search", query.trim().ifBlank { "education" })
            parameter("page", 1)
        }.body<GutendexResponse>()
        return response.results.map { book ->
            val html = book.formats["text/html; charset=utf-8"] ?: book.formats["text/html"]
            val download = book.formats["application/pdf"] ?: book.formats["application/epub+zip"] ?: book.formats["text/plain"]
            OpenLibraryBook(
                key = "gutendex-${book.id}", title = book.title,
                authors = book.authors.map { it.name },
                coverId = null, ebookAccess = "public",
                ebookUrl = listOfNotNull(download), provider = "Project Gutenberg",
                readUrl = html ?: "https://www.gutenberg.org/ebooks/${book.id}",
                description = book.summaries.firstOrNull().orEmpty(),
                coverUrlOverride = book.formats["image/jpeg"].orEmpty()
            )
        }
    }

    suspend fun searchInternetArchive(query: String): List<OpenLibraryBook> {
        val response = httpClient.get("https://archive.org/advancedsearch.php") {
            parameter("q", "title:($query) AND mediatype:texts")
            parameter("fl[]", listOf("identifier", "title", "creator", "year"))
            parameter("rows", 50)
            parameter("page", 1)
            parameter("output", "json")
        }.body<InternetArchiveResponse>()
        return response.response.docs.map { item ->
            val identifier = item.identifier.orEmpty()
            OpenLibraryBook(
                key = "archive-$identifier", title = item.title ?: "Untitled archive book",
                authors = listOfNotNull(item.creator.jsonText()), firstPublishYear = item.year.jsonText().toIntOrNull(),
                ebookAccess = "archive", provider = "Internet Archive",
                readUrl = "https://archive.org/details/$identifier",
                coverUrlOverride = "https://archive.org/services/img/$identifier"
            )
        }
    }

    suspend fun searchAll(query: String): List<OpenLibraryBook> = coroutineScope {
        listOf(
            async { runCatching { search(query) }.getOrDefault(emptyList()) },
            async { runCatching { searchGutenberg(query) }.getOrDefault(emptyList()) },
            async { runCatching { searchInternetArchive(query) }.getOrDefault(emptyList()) }
        ).awaitAll().flatten()
    }

    suspend fun newReleases(provider: BookProvider): List<OpenLibraryBook> = when (provider) {
        BookProvider.ALL -> coroutineScope {
            listOf(
                async { runCatching { search("education", sort = "new") }.getOrDefault(emptyList()) },
                async { runCatching { searchGutenberg("education") }.getOrDefault(emptyList()) },
                async { runCatching { searchInternetArchive("education") }.getOrDefault(emptyList()) }
            ).awaitAll().flatten()
        }
        BookProvider.OPEN_LIBRARY -> search("education", sort = "new")
        BookProvider.GUTENBERG -> searchGutenberg("education")
        BookProvider.INTERNET_ARCHIVE -> searchInternetArchive("education")
    }
}

@Serializable
private data class GutendexResponse(val results: List<GutendexBook> = emptyList())

@Serializable
private data class GutendexBook(
    val id: Int = 0,
    val title: String = "Untitled book",
    val authors: List<GutendexPerson> = emptyList(),
    val summaries: List<String> = emptyList(),
    val formats: Map<String, String> = emptyMap()
)

@Serializable
private data class GutendexPerson(val name: String = "Unknown author")

@Serializable
private data class InternetArchiveResponse(val response: InternetArchiveDocs = InternetArchiveDocs())

@Serializable
private data class InternetArchiveDocs(val docs: List<InternetArchiveBook> = emptyList())

@Serializable
private data class InternetArchiveBook(
    val identifier: String? = null,
    val title: String? = null,
    val creator: JsonElement? = null,
    val year: JsonElement? = null
)

private fun JsonElement?.jsonText(): String = this?.let { element ->
    runCatching { element.jsonPrimitive.contentOrNull.orEmpty() }
        .getOrElse { element.toString().trim('[', ']', '"').replace("\"", "") }
}.orEmpty()
