package com.envisio.astra.dictionary

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.url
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

class DictionaryClient(private val httpClient: HttpClient) {
    suspend fun lookup(word: String): DictionaryEntry {
        val result = httpClient.get {
            url("https://api.dictionaryapi.dev/api/v2/entries/en/${word.trim()}")
        }.body<List<DictionaryEntry>>()
        return result.firstOrNull() ?: error("No definition found")
    }
}
