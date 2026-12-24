package com.envisio.astra.profile

import com.envisio.astra.BuildConfig
import com.envisio.astra.auth.SupabaseClientProvider
import com.envisio.astra.core.util.normalizeKenyanPhone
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
        return runCatching {
            val bearer = token()
            httpClient.get(base("profiles?select=*&id=eq.${SupabaseClientProvider.client.auth.currentUserOrNull()?.id}")) {
                header("apikey", BuildConfig.SUPABASE_KEY)
                header(HttpHeaders.Authorization, "Bearer $bearer")
            }.body<List<StudentProfile>>().firstOrNull()?.normalized()
                ?: error("Could not load your profile.")
        }.onSuccess { cache(it) }.getOrElse { cached() ?: throw it }
    }

    suspend fun update(firstName: String, lastName: String, phone: String, school: String, studyLevel: String): StudentProfile {
        val normalizedPhone = normalizeKenyanPhone(phone)
            ?: error("Enter a valid Kenyan phone number, for example +254701845891.")
        val bearer = token()
        val id = SupabaseClientProvider.client.auth.currentUserOrNull()?.id ?: error("Please sign in again.")
        val response = httpClient.patch(base("profiles?id=eq.$id")) {
            contentType(ContentType.Application.Json)
            header("apikey", BuildConfig.SUPABASE_KEY)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            header("Prefer", "return=representation")
            setBody(mapOf("first_name" to firstName.trim(), "last_name" to lastName.trim(), "phone" to normalizedPhone, "school" to school.trim(), "study_level" to studyLevel.trim()))
        }
        if (response.status.value !in 200..299) error("Could not save your profile.")
        return (response.body<List<StudentProfile>>().firstOrNull() ?: load()).also { cache(it) }
    }

    private fun prefs() = run {
        val authUser = SupabaseClientProvider.client.auth.currentUserOrNull()
        val email = authUser?.email?.trim()?.lowercase()
            ?: com.envisio.astra.AssistantApplication.instance
                .getSharedPreferences("astra_auth_cache", 0)
                .getString("verified_email", null)?.trim()?.lowercase()
        email?.takeIf { it.isNotBlank() }?.let {
            val safeKey = it.replace(Regex("[^a-z0-9]"), "_")
            com.envisio.astra.AssistantApplication.instance
                .getSharedPreferences("astra_profile_$safeKey", 0)
        }
    }

    private fun cache(profile: StudentProfile) {
        prefs()?.edit()?.apply {
            putString("id", profile.id)
            putString("email", profile.email)
            putString("first_name", profile.firstName)
            putString("last_name", profile.lastName)
            putString("phone", profile.phone?.let(::normalizeKenyanPhone) ?: profile.phone)
            putString("school", profile.school)
            putString("study_level", profile.studyLevel)
            putString("referral_code", profile.referralCode)
            putString("email_verified_at", profile.emailVerifiedAt)
            apply()
        }
    }

    private fun StudentProfile.normalized(): StudentProfile = copy(
        phone = phone?.let { normalizeKenyanPhone(it) ?: it }
    )

    private fun cached(): StudentProfile? {
        val p = prefs() ?: return null
        val email = p.getString("email", null) ?: return null
        return StudentProfile(
            id = p.getString("id", "") ?: "",
            email = email,
            firstName = p.getString("first_name", null),
            lastName = p.getString("last_name", null),
            phone = p.getString("phone", null),
            school = p.getString("school", null),
            studyLevel = p.getString("study_level", null),
            referralCode = p.getString("referral_code", null),
            emailVerifiedAt = p.getString("email_verified_at", null)
        )
    }
}
