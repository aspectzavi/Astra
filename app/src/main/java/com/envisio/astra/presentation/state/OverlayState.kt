package com.envisio.astra.presentation.state

sealed interface OverlayState {
    data object Idle : OverlayState
    data object Processing : OverlayState
    data class Success(
        val answer: String,
        val explanation: String? = null,
        val modelUsed: String? = null,
        val pageCount: Int = 1
    ) : OverlayState
    data class Error(
        val message: String,
        val isRetryable: Boolean = true,
        val pageCount: Int = 0
    ) : OverlayState
}
