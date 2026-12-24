package com.envisio.astra.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(
    private val repository: AuthRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AuthUiState(
            isAuthenticated = repository.cachedVerifiedEmail() != null,
            isEmailVerified = repository.cachedVerifiedEmail() != null,
            email = repository.cachedVerifiedEmail().orEmpty(),
            infoMessage = repository.cachedVerifiedEmail()?.let { "Offline mode: your saved Astra workspace is available. Connect to the internet for AI and account updates." },
            errorMessage = if (SupabaseClientProvider.isConfigured) null
            else "Authentication is temporarily unavailable. Please try again later."
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        if (SupabaseClientProvider.isConfigured) {
            viewModelScope.launch {
                repository.sessionStatus.collect { status ->
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val email = repository.currentUserEmail().orEmpty()
                            val verified = repository.isEmailVerified()
                            if (!verified) {
                                repository.signOut()
                                _uiState.value = _uiState.value.copy(
                                    isLoading = false,
                                    isAuthenticated = false,
                                    pendingVerificationEmail = email,
                                    infoMessage = "Please verify your email address before using Astra."
                                )
                                return@collect
                            }
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                isAuthenticated = true,
                                isEmailVerified = verified,
                                email = email,
                                errorMessage = null
                            )
                            repository.cacheVerifiedSession(email)
                        }
                        is SessionStatus.NotAuthenticated -> {
                            if (repository.cachedVerifiedEmail() == null) {
                                _uiState.value = _uiState.value.copy(
                                    isLoading = false,
                                    isAuthenticated = false,
                                    isEmailVerified = false
                                )
                            } else {
                                _uiState.value = _uiState.value.copy(
                                    isLoading = false,
                                    isAuthenticated = true,
                                    isEmailVerified = true,
                                    infoMessage = "Offline mode: connect to the internet for AI and account updates."
                                )
                            }
                        }
                        SessionStatus.Initializing -> {
                            _uiState.updateLoading(true)
                        }
                        else -> _uiState.updateLoading(false)
                    }
                }
            }
        }
    }

    fun signIn(email: String, password: String) = execute(email) {
        repository.signIn(email.trim(), password)
        if (!repository.isEmailVerified()) {
            repository.signOut()
            throw IllegalStateException("Please verify your email address before signing in.")
        }
    }

    fun signUp(email: String, password: String, firstName: String, lastName: String, phone: String) = execute(email) {
        val cleanFirstName = firstName.trim()
        val cleanLastName = lastName.trim()
        val cleanPhone = phone.trim()
        if (cleanFirstName.isBlank() || cleanLastName.isBlank() || cleanPhone.isBlank()) {
            throw IllegalArgumentException("Enter your first name, last name, and phone number.")
        }
        repository.signUp(email.trim(), password, cleanFirstName, cleanLastName, cleanPhone)
        _uiState.value = _uiState.value.copy(
            pendingVerificationEmail = email.trim(),
            infoMessage = "Account created. Check your email and tap the verification link before signing in."
        )
    }

    fun resendVerification() = execute(_uiState.value.pendingVerificationEmail.orEmpty()) {
        val email = _uiState.value.pendingVerificationEmail.orEmpty()
        if (email.isBlank()) throw IllegalStateException("Enter your email address first.")
        repository.resendVerification(email)
        _uiState.value = _uiState.value.copy(infoMessage = "Verification email sent again.")
    }

    fun startPasswordRecovery() {
        _uiState.value = _uiState.value.copy(
            isPasswordRecovery = true,
            isPasswordUpdate = false,
            errorMessage = null,
            infoMessage = null
        )
    }

    fun startPasswordUpdate() {
        _uiState.value = _uiState.value.copy(
            isPasswordRecovery = false,
            isPasswordUpdate = true,
            errorMessage = null,
            infoMessage = null
        )
    }

    fun cancelPasswordRecovery() {
        _uiState.value = _uiState.value.copy(
            isPasswordRecovery = false,
            isPasswordUpdate = false,
            errorMessage = null,
            infoMessage = null
        )
    }

    fun sendPasswordReset(email: String) = execute(email) {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isBlank()) throw IllegalArgumentException("Enter your email address.")
        repository.sendPasswordReset(normalizedEmail)
        _uiState.value = _uiState.value.copy(
            infoMessage = "If an account matches that email, a password reset link has been sent."
        )
    }

    fun updatePassword(password: String) = execute(_uiState.value.email) {
        if (password.length < 8) throw IllegalArgumentException("Choose a password with at least 8 characters.")
        repository.updatePassword(password)
        _uiState.value = _uiState.value.copy(
            isAuthenticated = true,
            isEmailVerified = true,
            email = repository.currentUserEmail().orEmpty(),
            isPasswordUpdate = false,
            infoMessage = "Password updated. You are now signed in."
        )
    }

    fun signOut() = execute(_uiState.value.email) {
        repository.signOut()
        _uiState.value = AuthUiState()
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, infoMessage = null)
    }

    private fun execute(email: String, action: suspend () -> Unit) {
        if (!SupabaseClientProvider.isConfigured) {
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                errorMessage = "Authentication is temporarily unavailable. Please try again later."
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            try {
                action()
                _uiState.value = _uiState.value.copy(isLoading = false)
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = safeAuthMessage(error)
                )
            }
        }
    }

    private fun safeAuthMessage(error: Exception): String {
        val message = error.message.orEmpty().lowercase()
        return when {
            message.contains("password") && (message.contains("8") || message.contains("weak")) ->
                "Choose a stronger password with at least 8 characters."
            message.contains("invalid") || message.contains("credentials") || message.contains("password") ->
                "Invalid email or password."
            message.contains("already") && message.contains("email") ->
                "Unable to create the account with those details."
            message.contains("kenyan phone") || message.contains("valid kenyan") ->
                "Enter a valid Kenyan phone number, for example +254701845891."
            message.contains("rate") || message.contains("too many") ->
                "Please wait a moment and try again."
            else -> "Authentication failed. Please check your details and try again."
        }
    }

    private fun MutableStateFlow<AuthUiState>.updateLoading(value: Boolean) {
        this.value = this.value.copy(isLoading = value)
    }

    class Factory(private val repository: AuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AuthViewModel(repository) as T
    }
}
