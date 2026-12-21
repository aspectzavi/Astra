package com.envisio.astra.data.repository

import com.envisio.astra.ai.NvidiaAiClient
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.model.QuizPage
import com.envisio.astra.domain.repository.AiRepository

class AiRepositoryImpl(
    private val nvidiaAiClient: NvidiaAiClient
) : AiRepository {

    override suspend fun answerScreenText(rawOcrText: String, sessionId: String?): AppResult<AiAnswer> {
        return nvidiaAiClient.generateAnswer(rawOcrText, sessionId)
    }

    override suspend fun answerFollowUp(question: String, studyContext: String, sessionId: String?): AppResult<AiAnswer> =
        nvidiaAiClient.generateFollowUp(question, studyContext, sessionId)

    override suspend fun answerDocument(prompt: String): AppResult<AiAnswer> =
        nvidiaAiClient.generateDocumentAnswer(prompt)

    override suspend fun answerQuiz(pages: List<QuizPage>, sessionId: String?): AppResult<AiAnswer> {
        return nvidiaAiClient.generateQuizAnswer(pages, sessionId)
    }
}
