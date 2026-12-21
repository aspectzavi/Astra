package com.envisio.astra.payments

import com.envisio.astra.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import com.envisio.astra.auth.SupabaseClientProvider
import io.github.jan.supabase.auth.auth

@Serializable
data class PaymentRequest(
    val email: String,
    val phone: String,
    val amountKes: Double,
    val firstName: String,
    val lastName: String,
    val planCode: String
)

@Serializable
data class PaymentResponse(
    val ok: Boolean = false,
    val status: String? = null,
    val message: String? = null,
    val reference: String? = null,
    val display_text: String? = null
)

@Serializable
data class PaymentStatusResponse(
    val status: String = "pending",
    val message: String? = null,
    val amountKes: Int? = null,
    val planCode: String? = null,
)

class PaystackPaymentClient(private val httpClient: HttpClient) {
    suspend fun requestMpesaPrompt(request: PaymentRequest): PaymentResponse {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        require(baseUrl.isNotBlank()) { "Supabase is not configured." }
        val token = SupabaseClientProvider.client.auth.currentAccessTokenOrNull()
            ?: error("Please sign in again before paying.")
        return httpClient.post("$baseUrl/functions/v1/paystack-mpesa-charge") {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $token")
            setBody(request)
        }.body()
    }

    suspend fun paymentStatus(reference: String): PaymentStatusResponse {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val token = SupabaseClientProvider.client.auth.currentAccessTokenOrNull()
            ?: error("Please sign in again before checking payment status.")
        return httpClient.get("$baseUrl/functions/v1/paystack-payment-status?reference=$reference") {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $token")
        }.body()
    }
}
