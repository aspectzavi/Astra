package com.envisio.astra.referral

import com.envisio.astra.BuildConfig
import com.envisio.astra.auth.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class ReferralResponse(
    val code: String? = null,
    val referrerCredits: Int = 50,
    val welcomeCredits: Int = 25,
    val ok: Boolean = false,
    val error: String? = null,
)

class ReferralClient(private val httpClient: HttpClient) {
    private suspend fun token() = SupabaseClientProvider.client.auth.currentAccessTokenOrNull()
        ?: error("Please sign in again.")

    suspend fun code(): ReferralResponse {
        val bearer = token()
        return httpClient.get("${BuildConfig.SUPABASE_URL}/functions/v1/referrals") {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
        }.body()
    }

    suspend fun redeem(code: String): ReferralResponse {
        val bearer = token()
        return httpClient.post("${BuildConfig.SUPABASE_URL}/functions/v1/referrals") {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            setBody(mapOf("code" to code))
        }.body()
    }
}
