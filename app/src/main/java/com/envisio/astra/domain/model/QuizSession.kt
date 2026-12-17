package com.envisio.astra.domain.model

data class QuizPage(
    val number: Int,
    val text: String,
    val contentHash: String
)

data class QuizSession(
    val mode: QuizCaptureMode,
    val pages: List<QuizPage> = emptyList()
) {
    val combinedText: String
        get() = pages.joinToString("\n\n") {
            "--- PAGE ${it.number} ---\n${it.text}"
        }
}
