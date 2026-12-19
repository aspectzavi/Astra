package com.envisio.astra.auth

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
        client.auth.signUpWith(Email, redirectUrl = AUTH_REDIRECT_URL) {
            this.email = email
            this.password = password
            data = buildJsonObject {
                put("first_name", firstName)
                put("last_name", lastName)
                put("phone", phone)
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
    }

    fun currentUserEmail(): String? = client.auth.currentUserOrNull()?.email

    fun isEmailVerified(): Boolean = client.auth.currentUserOrNull()?.emailConfirmedAt != null

    companion object {
        const val AUTH_REDIRECT_URL = "astra://auth/callback"
    }
}
