package com.envisio.astra.billing

import com.envisio.astra.BuildConfig
import com.envisio.astra.auth.SupabaseClientProvider
import com.envisio.astra.core.util.AppResult
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class AccessSnapshot(
    val allowed: Boolean = false,
    val verified: Boolean = false,
    val status: String = "missing",
    val plan: String = "free_trial",
    val credits: Int = 0,
    @SerialName("current_period_end") val currentPeriodEnd: String? = null
)

class AccessClient(private val httpClient: HttpClient) {
    suspend fun recordPresence() {
        if (!SupabaseClientProvider.isConfigured) return
        val token = SupabaseClientProvider.client.auth.currentAccessTokenOrNull() ?: return
        runCatching {
            httpClient.post("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/record_user_presence") {
                contentType(ContentType.Application.Json)
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody<JsonObject>(buildJsonObject {
                    put("p_app_version", BuildConfig.VERSION_NAME)
                    put("p_platform", "android")
                })
            }
        }
    }

    suspend fun snapshot(): AppResult<AccessSnapshot> {
        if (!SupabaseClientProvider.isConfigured) return AppResult.Error("Astra access is not configured.")
        val token = SupabaseClientProvider.client.auth.currentAccessTokenOrNull()
            ?: return AppResult.Error("Please sign in again.", isRetryable = false)
        return runCatching {
            val response = httpClient.post("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/get_access_snapshot") {
                contentType(ContentType.Application.Json)
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody<JsonObject>(buildJsonObject {})
            }
            if (response.status.value !in 200..299) throw IllegalStateException("Access check failed")
            AppResult.Success(response.body<AccessSnapshot>())
        }.getOrElse { AppResult.Error("Could not refresh Astra access.", it, true) }
    }
}
