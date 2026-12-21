package com.envisio.astra.domain.usecase

import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.repository.AiRepository
import com.envisio.astra.domain.model.QuizPage

class AnswerScreenTextUseCase(
    private val aiRepository: AiRepository
) {
    suspend operator fun invoke(rawOcrText: String, sessionId: String? = null): AppResult<AiAnswer> {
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

        return aiRepository.answerScreenText(trimmedText, sessionId)
    }

    suspend fun answerQuiz(pages: List<QuizPage>, sessionId: String? = null): AppResult<AiAnswer> {
        if (pages.isEmpty()) return AppResult.Error("Capture at least one quiz page first.")
        return aiRepository.answerQuiz(pages, sessionId)
    }

    suspend fun answerDocument(prompt: String): AppResult<AiAnswer> =
        aiRepository.answerDocument(prompt)

    suspend fun answerFollowUp(question: String, studyContext: String, sessionId: String? = null): AppResult<AiAnswer> {
        if (question.isBlank()) return AppResult.Error("Enter a follow-up question.", isRetryable = true)
        return aiRepository.answerFollowUp(question.trim(), studyContext, sessionId)
    }
}
