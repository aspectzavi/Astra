package com.envisio.astra.analytics

import com.envisio.astra.BuildConfig
import com.envisio.astra.auth.SupabaseClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Best-effort product analytics. Tracking must never block study features. */
class AppEventTracker(private val httpClient: HttpClient) {
    suspend fun track(
        eventName: String,
        category: String = "product",
        status: String = "success",
        sessionId: String? = null,
        durationMs: Long? = null,
        errorCode: String? = null,
        metadata: Map<String, String> = emptyMap()
    ) {
        if (!SupabaseClientProvider.isConfigured) return
        val token = SupabaseClientProvider.accessTokenOrNull() ?: return
        runCatching {
            httpClient.post("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/record_app_event") {
                contentType(ContentType.Application.Json)
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $token")
                header("x-astra-app-version", BuildConfig.VERSION_NAME)
                header("x-astra-platform", "android")
                setBody<JsonObject>(buildJsonObject {
                    put("p_event_name", eventName)
                    put("p_category", category)
                    put("p_status", status)
                    put("p_source", "android")
                    sessionId?.let { put("p_session_id", it) }
                    durationMs?.let { put("p_duration_ms", it) }
                    errorCode?.let { put("p_error_code", it) }
                    put("p_metadata", buildJsonObject { metadata.forEach { (key, value) -> put(key, value.take(300)) } })
                })
            }
        }
    }
}
