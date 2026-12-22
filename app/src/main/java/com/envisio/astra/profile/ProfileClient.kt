package com.envisio.astra.profile

import com.envisio.astra.BuildConfig
import com.envisio.astra.auth.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudentProfile(
    val id: String = "",
    val email: String = "",
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val phone: String? = null,
    val school: String? = null,
    @SerialName("study_level") val studyLevel: String? = null,
    @SerialName("referral_code") val referralCode: String? = null,
    @SerialName("email_verified_at") val emailVerifiedAt: String? = null,
)

class ProfileClient(private val httpClient: HttpClient) {
    private suspend fun token() = SupabaseClientProvider.client.auth.currentAccessTokenOrNull()
        ?: error("Please sign in again.")

    private fun base(path: String) = "${BuildConfig.SUPABASE_URL}/rest/v1/$path"

    suspend fun load(): StudentProfile {
        val bearer = token()
        return httpClient.get(base("profiles?select=*&id=eq.${SupabaseClientProvider.client.auth.currentUserOrNull()?.id}")) {
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
        }.body<List<StudentProfile>>().firstOrNull() ?: error("Could not load your profile.")
    }

    suspend fun update(firstName: String, lastName: String, phone: String, school: String, studyLevel: String): StudentProfile {
        val bearer = token()
        val id = SupabaseClientProvider.client.auth.currentUserOrNull()?.id ?: error("Please sign in again.")
        val response = httpClient.patch(base("profiles?id=eq.$id")) {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            header("Prefer", "return=representation")
            setBody(mapOf("first_name" to firstName.trim(), "last_name" to lastName.trim(), "phone" to phone.trim(), "school" to school.trim(), "study_level" to studyLevel.trim()))
        }
        if (response.status.value !in 200..299) error("Could not save your profile.")
        return response.body<List<StudentProfile>>().firstOrNull() ?: load()
    }
}
