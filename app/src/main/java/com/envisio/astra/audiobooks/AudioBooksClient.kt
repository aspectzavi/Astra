package com.envisio.astra.audiobooks

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class LibriVoxResponse(val books: List<LibriVoxBook> = emptyList())

@Serializable
data class LibriVoxBook(
    val id: String = "",
    val title: String = "Untitled audiobook",
    val description: String? = null,
    val language: String? = null,
    val totaltime: String? = null,
    val url_librivox: String? = null,
    val url_zip_file: String? = null,
    val coverart_thumbnail: String? = null,
    val authors: List<LibriVoxAuthor> = emptyList(),
    val sections: List<LibriVoxSection> = emptyList()
) {
    val authorLabel: String
        get() = authors.firstOrNull()?.name ?: "Volunteer recording"
}

@Serializable
data class LibriVoxAuthor(
    val first_name: String? = null,
    val last_name: String? = null
) {
    val name: String
        get() = listOfNotNull(first_name, last_name).joinToString(" ").ifBlank { "Unknown author" }
}

@Serializable
data class LibriVoxSection(
    val title: String? = null,
    val listen_url: String? = null,
    val section_number: String? = null
)

class AudioBooksClient(private val httpClient: HttpClient) {
    suspend fun search(query: String): List<LibriVoxBook> = httpClient.get("https://librivox.org/api/feed/audiobooks") {
        parameter("format", "json")
        parameter("extended", "1")
        parameter("coverart", "1")
        parameter("limit", 50)
        if (query.isBlank()) parameter("genre", "education") else parameter("title", query.trim())
    }.body<LibriVoxResponse>().books
}
