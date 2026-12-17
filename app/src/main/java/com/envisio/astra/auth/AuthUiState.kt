package com.envisio.astra.auth

data class AuthUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val isEmailVerified: Boolean = false,
    val isPasswordRecovery: Boolean = false,
    val isPasswordUpdate: Boolean = false,
    val email: String = "",
    val pendingVerificationEmail: String? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)
