package com.envisio.astra.audiobooks

import android.util.LruCache
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.parameter
import io.ktor.http.contentLength
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.util.concurrent.ConcurrentHashMap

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
    val url_rss: String? = null,
    val url_zip_file: String? = null,
    val coverart_thumbnail: String? = null,
    val authors: List<LibriVoxAuthor> = emptyList(),
    val genres: List<LibriVoxGenre> = emptyList(),
    val sections: List<LibriVoxSection> = emptyList()
) {
    val authorLabel: String
        get() = authors.firstOrNull()?.name ?: "Volunteer recording"
}

@Serializable
data class LibriVoxGenre(val name: String? = null)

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
    val id: String? = null,
    val title: String? = null,
    val listen_url: String? = null,
    val section_number: String? = null,
    val playtime: String? = null,
    val language: String? = null,
    val file_name: String? = null
)

class AudioBooksClient(private val httpClient: HttpClient) {
    private data class CachedBooks(val createdAt: Long, val books: List<LibriVoxBook>)
    private val bookCache = ConcurrentHashMap<String, CachedBooks>()
    private val fileSizeCache = ConcurrentHashMap<String, Long?>()
    private val coverCache = object : LruCache<String, ByteArray>(8 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = (value.size / 1024).coerceAtLeast(1)
    }

    suspend fun search(query: String, offset: Int = 0, limit: Int = 20): List<LibriVoxBook> {
        val key = "${query.trim().lowercase()}|${offset.coerceAtLeast(0)}|${limit.coerceIn(1, 500)}"
        val cached = bookCache[key]
        if (cached != null && System.currentTimeMillis() - cached.createdAt < CACHE_TTL_MS) return cached.books
        val books = httpClient.get("https://librivox.org/api/feed/audiobooks") {
        parameter("format", "json")
        parameter("extended", "1")
        parameter("coverart", "1")
        parameter("limit", limit.coerceIn(1, 500))
        parameter("offset", offset.coerceAtLeast(0))
        if (query.isBlank()) parameter("genre", "education") else parameter("title", query.trim())
        }.body<LibriVoxResponse>().books
        bookCache[key] = CachedBooks(System.currentTimeMillis(), books)
        return books
    }

    suspend fun fileSize(url: String): Long? {
        if (fileSizeCache.containsKey(url)) return fileSizeCache[url]
        val size = runCatching { httpClient.head(url).contentLength() }.getOrNull()
        fileSizeCache[url] = size
        return size
    }

    suspend fun coverBytes(url: String): ByteArray {
        synchronized(coverCache) { coverCache.get(url)?.let { return it } }
        val bytes = httpClient.get(url).body<ByteArray>()
        synchronized(coverCache) { coverCache.put(url, bytes) }
        return bytes
    }

    fun clearCache() {
        bookCache.clear()
        fileSizeCache.clear()
        synchronized(coverCache) { coverCache.evictAll() }
    }

    private companion object { const val CACHE_TTL_MS = 30 * 60 * 1000L }
}
