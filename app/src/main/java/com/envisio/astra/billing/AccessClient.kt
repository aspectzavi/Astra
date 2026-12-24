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
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean
import java.util.UUID
import com.envisio.astra.AssistantApplication
import com.envisio.astra.analytics.AppEventTracker

@Serializable
data class AccessSnapshot(
    val allowed: Boolean = false,
    val verified: Boolean = false,
    val status: String = "missing",
    val plan: String = "free_trial",
    val credits: Int = 0,
    @SerialName("current_period_end") val currentPeriodEnd: String? = null
)

class AccessClient(private val httpClient: HttpClient, private val eventTracker: AppEventTracker? = null) {
    suspend fun recordPresence() {
        if (!SupabaseClientProvider.isConfigured) return
        val token = SupabaseClientProvider.accessTokenOrNull() ?: return
        runCatching {
            val sessionKey = AssistantApplication.instance.getSharedPreferences("astra_support_session", 0)
                .let { prefs -> prefs.getString("session_key", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("session_key", it).apply() } }
            val sessionResponse = httpClient.post("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/record_user_session") {
                contentType(ContentType.Application.Json)
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody<JsonObject>(buildJsonObject {
                    put("p_session_key", sessionKey)
                    put("p_app_version", BuildConfig.VERSION_NAME)
                    put("p_platform", "android")
                })
            }
            if (sessionResponse.body<JsonObject>()["revoked"]?.jsonPrimitive?.boolean == true) {
                SupabaseClientProvider.client.auth.signOut()
                return@runCatching
            }
            httpClient.post("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/record_user_presence") {
                contentType(ContentType.Application.Json)
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody<JsonObject>(buildJsonObject {
                    put("p_app_version", BuildConfig.VERSION_NAME)
                    put("p_platform", "android")
                })
            }
            eventTracker?.track("app_session_seen", "lifecycle", metadata = mapOf("app_version" to BuildConfig.VERSION_NAME, "platform" to "android"))
        }
    }

    suspend fun snapshot(): AppResult<AccessSnapshot> {
        if (!SupabaseClientProvider.isConfigured) return AppResult.Error("Astra access is not configured.")
        val token = SupabaseClientProvider.accessTokenOrNull()
            ?: return AppResult.Error("Please sign in again.", isRetryable = false)
        return runCatching {
            val response = httpClient.post("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/get_access_snapshot") {
                contentType(ContentType.Application.Json)
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody<JsonObject>(buildJsonObject {})
            }
            if (response.status.value !in 200..299) throw IllegalStateException("Access check failed")
            AppResult.Success(response.body<AccessSnapshot>().also(::cache))
        }.getOrElse { cached()?.let { AppResult.Success(it) } ?: AppResult.Error("Could not refresh Astra access.", it, true) }
    }

    private fun cache(snapshot: AccessSnapshot) {
        AssistantApplication.instance.getSharedPreferences("astra_access_cache", 0).edit()
            .putBoolean("allowed", snapshot.allowed)
            .putBoolean("verified", snapshot.verified)
            .putString("status", snapshot.status)
            .putString("plan", snapshot.plan)
            .putInt("credits", snapshot.credits)
            .putString("period_end", snapshot.currentPeriodEnd)
            .apply()
    }

    private fun cached(): AccessSnapshot? {
        val prefs = AssistantApplication.instance.getSharedPreferences("astra_access_cache", 0)
        if (!prefs.contains("plan")) return null
        return AccessSnapshot(
            allowed = prefs.getBoolean("allowed", false),
            verified = prefs.getBoolean("verified", false),
            status = prefs.getString("status", "offline") ?: "offline",
            plan = prefs.getString("plan", "free_trial") ?: "free_trial",
            credits = prefs.getInt("credits", 0),
            currentPeriodEnd = prefs.getString("period_end", null)
        )
    }
}
