package com.envisio.astra.audiobooks

import android.net.Uri
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
private data class ArchiveSearchResponse(val response: ArchiveSearchBody = ArchiveSearchBody())

@Serializable
private data class ArchiveSearchBody(val docs: List<ArchiveSearchDoc> = emptyList(), val numFound: Int = 0)

@Serializable
private data class ArchiveSearchDoc(
    val identifier: String = "",
    val title: String = "Untitled recording",
    val description: JsonElement? = null,
    val creator: JsonElement? = null,
    val year: JsonElement? = null,
    val downloads: Int? = null
) {
    fun toAudioBook(): ArchiveAudioBook = ArchiveAudioBook(
        identifier = identifier,
        title = title,
        description = description.textValue(),
        creator = creator.textValue(),
        year = year.textValue(),
        downloads = downloads ?: 0
    )
}

@Serializable
private data class ArchiveMetadataResponse(
    val metadata: ArchiveMetadataFields = ArchiveMetadataFields(),
    val files: List<ArchiveFile> = emptyList()
)

@Serializable
private data class ArchiveMetadataFields(
    val title: String? = null,
    val description: JsonElement? = null,
    val creator: JsonElement? = null,
    val year: JsonElement? = null,
    val runtime: JsonElement? = null,
    val language: String? = null,
    val licenseurl: String? = null
)

@Serializable
private data class ArchiveFile(
    val name: String = "",
    val format: String? = null,
    val size: JsonElement? = null,
    val length: JsonElement? = null
)

data class ArchiveAudioBook(
    val identifier: String,
    val title: String,
    val description: String,
    val creator: String,
    val year: String,
    val downloads: Int,
    val language: String = "",
    val runtime: String = "",
    val licenseUrl: String = "",
    val imageUrl: String = "https://archive.org/services/img/$identifier",
    val audioUrl: String = "",
    val audioFileName: String = "",
    val audioSize: Long? = null,
    val zipUrl: String? = null
)

class InternetArchiveAudioClient(private val httpClient: HttpClient) {
    suspend fun search(query: String, page: Int = 1, rows: Int = 20): List<ArchiveAudioBook> {
        val searchTerm = query.trim().ifBlank { "" }
        val searchQuery = if (searchTerm.isBlank()) {
            "mediatype:audio AND (collection:librivoxaudio OR format:(MP3))"
        } else {
            "mediatype:audio AND (collection:librivoxaudio OR title:(${searchTerm.replace(Regex("[()]"), " ")}))"
        }
        val response = httpClient.get("https://archive.org/advancedsearch.php") {
            parameter("q", searchQuery)
            parameter("fl[]", listOf("identifier", "title", "description", "creator", "year", "downloads"))
            parameter("rows", rows.coerceIn(1, 50))
            parameter("page", page.coerceAtLeast(1))
            parameter("output", "json")
        }.body<ArchiveSearchResponse>()
        return response.response.docs.map { it.toAudioBook() }.filter { it.identifier.isNotBlank() }
    }

    suspend fun details(item: ArchiveAudioBook): ArchiveAudioBook {
        val response = httpClient.get("https://archive.org/metadata/${Uri.encode(item.identifier)}").body<ArchiveMetadataResponse>()
        val candidate = response.files
            .filter { it.name.isAudioFile() && !it.name.contains("_text", true) }
            .sortedWith(compareBy({ it.name.contains("64kb", true).not() }, { it.name }))
            .firstOrNull()
        val zip = response.files.firstOrNull { it.name.endsWith(".zip", true) && it.name.contains("audio", true) }
        return item.copy(
            description = response.metadata.description.textValue().ifBlank { item.description },
            creator = response.metadata.creator.textValue().ifBlank { item.creator },
            year = response.metadata.year.textValue().ifBlank { item.year },
            language = response.metadata.language.orEmpty(),
            runtime = response.metadata.runtime.textValue(),
            licenseUrl = response.metadata.licenseurl.orEmpty(),
            audioFileName = candidate?.name.orEmpty(),
            audioUrl = candidate?.downloadUrl(item.identifier).orEmpty(),
            audioSize = candidate?.size?.longValue(),
            zipUrl = zip?.downloadUrl(item.identifier)
        )
    }
}

private fun String.isAudioFile(): Boolean = endsWith(".mp3", true) || endsWith(".ogg", true) || endsWith(".m4a", true) || endsWith(".wav", true)
private fun ArchiveFile.downloadUrl(identifier: String): String = "https://archive.org/download/${Uri.encode(identifier)}/${Uri.encode(name, "/")}" 
private fun JsonElement?.textValue(): String = this?.let { element -> runCatching { element.jsonPrimitive.contentOrNull.orEmpty() }.getOrElse { element.toString().trim('[', ']', '"').replace("\"", "") } }.orEmpty()
private fun JsonElement?.longValue(): Long? = textValue().toLongOrNull()
