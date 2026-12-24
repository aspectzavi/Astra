package com.envisio.astra.dictionary

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.url
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

@Serializable
data class DictionaryEntry(
    val word: String = "",
    val phonetic: String? = null,
    val phonetics: List<DictionaryPhonetic> = emptyList(),
    val meanings: List<DictionaryMeaning> = emptyList()
)

@Serializable
data class DictionaryPhonetic(val text: String? = null, val audio: String? = null)

@Serializable
data class DictionaryMeaning(
    val partOfSpeech: String = "",
    val definitions: List<DictionaryDefinition> = emptyList()
)

@Serializable
data class DictionaryDefinition(
    val definition: String = "",
    val example: String? = null,
    val synonyms: List<String> = emptyList()
)

@Serializable
data class RelatedWord(val word: String = "", val score: Int = 0, val tags: List<String> = emptyList())

class DictionaryClient(private val httpClient: HttpClient) {
    suspend fun lookup(word: String): DictionaryEntry {
        val result = httpClient.get {
            url("https://api.dictionaryapi.dev/api/v2/entries/en/${android.net.Uri.encode(word.trim())}")
        }.body<List<DictionaryEntry>>()
        return result.firstOrNull() ?: error("No definition found")
    }

    suspend fun synonyms(word: String): List<String> = httpClient.get("https://api.datamuse.com/words") {
        parameter("rel_syn", word.trim())
        parameter("max", 12)
    }.body<List<RelatedWord>>().map { it.word }.filter { it.isNotBlank() }

    suspend fun antonyms(word: String): List<String> = httpClient.get("https://api.datamuse.com/words") {
        parameter("rel_ant", word.trim())
        parameter("max", 12)
    }.body<List<RelatedWord>>().map { it.word }.filter { it.isNotBlank() }

    suspend fun suggestions(prefix: String): List<String> = httpClient.get("https://api.datamuse.com/words") {
        parameter("sp", "${prefix.trim()}*")
        parameter("max", 6)
    }.body<List<RelatedWord>>().map { it.word }.filter { it.isNotBlank() }
}
