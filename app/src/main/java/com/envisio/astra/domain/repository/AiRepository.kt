package com.envisio.astra.domain.repository

import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.model.QuizPage

interface AiRepository {
    suspend fun answerScreenText(rawOcrText: String, sessionId: String? = null): AppResult<AiAnswer>
    suspend fun answerFollowUp(question: String, studyContext: String, sessionId: String? = null): AppResult<AiAnswer> =
        answerScreenText("Study context:\n$studyContext\n\nStudent follow-up:\n$question")
    suspend fun answerDocument(prompt: String): AppResult<AiAnswer> = answerScreenText(prompt)
    suspend fun answerQuiz(pages: List<QuizPage>, sessionId: String? = null): AppResult<AiAnswer> =
        answerScreenText(pages.joinToString("\n\n") { "--- PAGE ${it.number} ---\n${it.text}" }, sessionId)
}
