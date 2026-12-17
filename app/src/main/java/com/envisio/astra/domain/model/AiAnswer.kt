package com.envisio.astra.domain.model

data class AiAnswer(
    val answer: String,
    val explanation: String? = null,
    val modelUsed: String? = null,
    val requestId: String? = null
)
