package com.envisio.astra.domain.usecase

import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.repository.AiRepository
import com.envisio.astra.domain.model.QuizPage

class AnswerScreenTextUseCase(
    private val aiRepository: AiRepository
) {
    suspend operator fun invoke(rawOcrText: String): AppResult<AiAnswer> {
        val trimmedText = rawOcrText.trim()
        if (trimmedText.isBlank()) {
            return AppResult.Error(
                message = "No visible text was detected on the screen. Please ensure text is visible and try again.",
                isRetryable = true
            )
        }

        if (trimmedText.length < 3) {
            return AppResult.Error(
                message = "Extracted text is too short to form a meaningful query.",
                isRetryable = true
            )
        }

        return aiRepository.answerScreenText(trimmedText)
    }

    suspend fun answerQuiz(pages: List<QuizPage>): AppResult<AiAnswer> {
        if (pages.isEmpty()) return AppResult.Error("Capture at least one quiz page first.")
        return aiRepository.answerQuiz(pages)
    }

    suspend fun answerDocument(prompt: String): AppResult<AiAnswer> =
        aiRepository.answerDocument(prompt)
}
