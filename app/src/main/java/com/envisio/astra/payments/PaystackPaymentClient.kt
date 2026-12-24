package com.envisio.astra.payments

import com.envisio.astra.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.plugins.timeout
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import com.envisio.astra.auth.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import com.envisio.astra.analytics.AppEventTracker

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
data class CustomPreviewRequest(
    val email: String,
    val amountKes: Double,
    val preview: Boolean = true,
)

@Serializable
data class PaymentResponse(
    val ok: Boolean = false,
    val status: String? = null,
    val message: String? = null,
    val reference: String? = null,
    val display_text: String? = null,
    val code: String? = null
)

@Serializable
data class CustomPaymentPreview(
    val ok: Boolean = false,
    val credits: Int = 0,
    val rate: Double = 1.5,
    val message: String? = null,
)

@Serializable
data class PaymentStatusResponse(
    val status: String = "pending",
    val message: String? = null,
    val amountKes: Int? = null,
    val planCode: String? = null,
)

@Serializable
data class PaymentTransaction(
    val id: String,
    @SerialName("provider_reference") val providerReference: String,
    @SerialName("plan_code") val planCode: String,
    @SerialName("amount_kes") val amountKes: Int,
    val status: String,
    @SerialName("provider_message") val providerMessage: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

class PaystackPaymentClient(private val httpClient: HttpClient, private val eventTracker: AppEventTracker? = null) {
    suspend fun previewCustomCredits(amountKes: Double): CustomPaymentPreview {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val token = SupabaseClientProvider.accessTokenOrNull() ?: error("Please sign in again.")
        val response = httpClient.post("$baseUrl/functions/v1/paystack-mpesa-charge") {
            timeout {
                requestTimeoutMillis = 45_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 45_000
            }
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $token")
            setBody(CustomPreviewRequest(SupabaseClientProvider.client.auth.currentUserOrNull()?.email ?: "", amountKes))
        }.body<CustomPaymentPreview>()
        eventTracker?.track("payment_custom_preview", "payment", if (response.ok) "success" else "failed", metadata = mapOf("amount_kes" to amountKes.toString(), "credits" to response.credits.toString()))
        return response
    }

    suspend fun requestMpesaPrompt(request: PaymentRequest): PaymentResponse {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        require(baseUrl.isNotBlank()) { "Supabase is not configured." }
        val token = SupabaseClientProvider.accessTokenOrNull()
            ?: error("Please sign in again before paying.")
        val effectiveRequest = request.copy(
            email = request.email.ifBlank {
                SupabaseClientProvider.client.auth.currentUserOrNull()?.email.orEmpty()
            }
        )
        val response = httpClient.post("$baseUrl/functions/v1/paystack-mpesa-charge") {
            // Paystack may take a few seconds to create the STK prompt. Keep
            // this request separate from the shorter default app timeout.
            timeout {
                requestTimeoutMillis = 90_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 90_000
            }
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $token")
            setBody(effectiveRequest)
        }.body<PaymentResponse>()
        eventTracker?.track("payment_prompt_requested", "payment", if (response.ok) "success" else "failed", metadata = mapOf("amount_kes" to request.amountKes.toString(), "plan_code" to request.planCode))
        return response
    }

    suspend fun paymentStatus(reference: String): PaymentStatusResponse {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val token = SupabaseClientProvider.accessTokenOrNull()
            ?: error("Please sign in again before checking payment status.")
        val response = httpClient.get("$baseUrl/functions/v1/paystack-payment-status?reference=$reference") {
            timeout {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $token")
        }.body<PaymentStatusResponse>()
        eventTracker?.track("payment_status_checked", "payment", if (response.status == "success") "success" else "started", metadata = mapOf("status" to response.status, "reference_present" to "true"))
        return response
    }

    suspend fun transactions(): List<PaymentTransaction> {
        val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
        val token = SupabaseClientProvider.accessTokenOrNull()
            ?: error("Please sign in again before loading payment history.")
        return httpClient.get("$baseUrl/rest/v1/payment_transactions?select=id,provider_reference,plan_code,amount_kes,status,provider_message,created_at&order=created_at.desc&limit=20") {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $token")
        }.body()
    }
}
