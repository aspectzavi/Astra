package com.envisio.astra.history

import com.envisio.astra.BuildConfig
import com.envisio.astra.auth.SupabaseClientProvider
import com.envisio.astra.core.util.AppResult
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudySessionSummary(
    val id: String,
    val title: String = "Study session",
    val source: String = "screen_scan",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ConversationMessage(
    val id: String,
    val role: String,
    val content: String,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ScanPage(
    val id: String,
    @SerialName("page_number") val pageNumber: Int,
    @SerialName("ocr_text") val ocrText: String,
    @SerialName("content_hash") val contentHash: String = "",
)

class StudyHistoryClient(private val httpClient: HttpClient) {
    private suspend fun token(): String = SupabaseClientProvider.client.auth.currentAccessTokenOrNull()
        ?: error("Please sign in again.")

    private fun base(path: String) = "${BuildConfig.SUPABASE_URL}/rest/v1/$path"

    suspend fun sessions(): AppResult<List<StudySessionSummary>> = runCatching {
        val bearer = token()
        val response = httpClient.get(base("study_sessions?select=id,title,source,created_at,updated_at&order=updated_at.desc&limit=50")) {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
        }
        if (response.status.value !in 200..299) error("Could not load study history.")
        AppResult.Success(response.body<List<StudySessionSummary>>())
    }.getOrElse { AppResult.Error("Could not load study history.", it, true) }

    suspend fun messages(sessionId: String): AppResult<List<ConversationMessage>> = runCatching {
        val bearer = token()
        val response = httpClient.get(base("conversation_messages?select=id,role,content,created_at&session_id=eq.$sessionId&order=created_at.asc")) {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
        }
        if (response.status.value !in 200..299) error("Could not load this session.")
        AppResult.Success(response.body<List<ConversationMessage>>())
    }.getOrElse { AppResult.Error("Could not load this session.", it, true) }

    suspend fun pages(sessionId: String): AppResult<List<ScanPage>> = runCatching {
        val bearer = token()
        val response = httpClient.get(base("scan_pages?select=id,page_number,ocr_text,content_hash&session_id=eq.$sessionId&order=page_number.asc")) {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
        }
        if (response.status.value !in 200..299) error("Could not load captured pages.")
        AppResult.Success(response.body<List<ScanPage>>())
    }.getOrElse { AppResult.Error("Could not load captured pages.", it, true) }

    suspend fun remember(sessionId: String, content: String): AppResult<Unit> = runCatching {
        val bearer = token()
        val userId = SupabaseClientProvider.client.auth.currentUserOrNull()?.id ?: error("Please sign in again.")
        val response = httpClient.post(base("study_memory")) {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            setBody(mapOf("user_id" to userId, "memory_type" to "saved_note", "content" to content, "source_session_id" to sessionId))
        }
        if (response.status.value !in 200..299) error("Could not save memory.")
        AppResult.Success(Unit)
    }.getOrElse { AppResult.Error("Could not save this memory.", it, true) }

    suspend fun saveScanPage(
        sessionId: String,
        pageNumber: Int,
        text: String,
        contentHash: String,
    ): AppResult<Unit> = runCatching {
        val bearer = token()
        val userId = SupabaseClientProvider.client.auth.currentUserOrNull()?.id
            ?: error("Please sign in again.")
        val sessionResponse = httpClient.post(base("study_sessions?on_conflict=id")) {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            setBody(mapOf(
                "id" to sessionId,
                "user_id" to userId,
                "title" to "Screen study session",
                "source" to "screen_scan",
            ))
        }
        if (sessionResponse.status.value !in 200..299) error("Could not save study session.")

        val pageResponse = httpClient.post(base("scan_pages?on_conflict=session_id,page_number")) {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            setBody(mapOf(
                "session_id" to sessionId,
                "page_number" to pageNumber,
                "ocr_text" to text,
                "content_hash" to contentHash,
            ))
        }
        if (pageResponse.status.value !in 200..299) error("Could not save captured page.")
        AppResult.Success(Unit)
    }.getOrElse { AppResult.Error("Could not save captured page.", it, true) }

    suspend fun deleteSession(sessionId: String): AppResult<Unit> = runCatching {
        val bearer = token()
        val response = httpClient.delete(base("study_sessions?id=eq.$sessionId")) {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
        }
        if (response.status.value !in 200..299) error("Could not delete this session.")
        AppResult.Success(Unit)
    }.getOrElse { AppResult.Error("Could not delete this session.", it, true) }
}
