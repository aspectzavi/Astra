package com.envisio.astra.auth

import com.envisio.astra.AssistantApplication
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.envisio.astra.core.util.normalizeKenyanPhone

class AuthRepository {
    private val client by lazy { SupabaseClientProvider.client }

    val sessionStatus = client.auth.sessionStatus

    suspend fun signIn(email: String, password: String) {
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    suspend fun signUp(email: String, password: String, firstName: String, lastName: String, phone: String) {
        val normalizedPhone = normalizeKenyanPhone(phone)
            ?: throw IllegalArgumentException("Enter a valid Kenyan phone number.")
        client.auth.signUpWith(Email, redirectUrl = AUTH_REDIRECT_URL) {
            this.email = email
            this.password = password
            data = buildJsonObject {
                put("first_name", firstName)
                put("last_name", lastName)
                put("phone", normalizedPhone)
                put("full_name", "$firstName $lastName")
            }
        }
    }

    suspend fun resendVerification(email: String) {
        client.auth.resendEmail(OtpType.Email.SIGNUP, email)
    }

    suspend fun sendPasswordReset(email: String) {
        client.auth.resetPasswordForEmail(
            email = email,
            redirectUrl = AUTH_REDIRECT_URL
        )
    }

    suspend fun updatePassword(password: String) {
        client.auth.updateUser {
            this.password = password
        }
    }

    suspend fun signOut() {
        client.auth.signOut()
        clearCachedSession()
    }

    fun currentUserEmail(): String? = client.auth.currentUserOrNull()?.email

    fun isEmailVerified(): Boolean = client.auth.currentUserOrNull()?.emailConfirmedAt != null

    fun cacheVerifiedSession(email: String) {
        val prefs = AssistantApplication.instance.getSharedPreferences(SESSION_PREFS, 0)
        prefs.edit()
            .putString(KEY_EMAIL, email)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    fun cachedVerifiedEmail(): String? {
        val prefs = AssistantApplication.instance.getSharedPreferences(SESSION_PREFS, 0)
        val email = prefs.getString(KEY_EMAIL, null)?.trim().orEmpty()
        val savedAt = prefs.getLong(KEY_SAVED_AT, 0L)
        return email.takeIf {
            it.isNotBlank() && savedAt > 0L &&
                System.currentTimeMillis() - savedAt <= SESSION_CACHE_MAX_AGE_MS
        }
    }

    private fun clearCachedSession() {
        AssistantApplication.instance.getSharedPreferences(SESSION_PREFS, 0)
            .edit().clear().apply()
    }

    companion object {
        const val AUTH_REDIRECT_URL = "astra://auth/callback"
        private const val SESSION_PREFS = "astra_auth_cache"
        private const val KEY_EMAIL = "verified_email"
        private const val KEY_SAVED_AT = "verified_at"
        private const val SESSION_CACHE_MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L
    }
}
