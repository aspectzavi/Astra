package com.envisio.astra

import com.envisio.astra.core.util.AppResult
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.repository.AiRepository
import com.envisio.astra.domain.usecase.AnswerScreenTextUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerScreenTextUseCaseTest {

    @Test
    fun invoke_withEmptyText_returnsErrorWithoutCallingRepository() = runTest {
        val fakeRepository = FakeAiRepository()
        val useCase = AnswerScreenTextUseCase(fakeRepository)

        val result = useCase("   ")

        assertTrue(result is AppResult.Error)
        val error = result as AppResult.Error
        assertTrue(error.message.contains("No visible text"))
        assertEquals(0, fakeRepository.callCount)
    }

    @Test
    fun invoke_withVeryShortText_returnsErrorWithoutCallingRepository() = runTest {
        val fakeRepository = FakeAiRepository()
        val useCase = AnswerScreenTextUseCase(fakeRepository)

        val result = useCase("hi")

        assertTrue(result is AppResult.Error)
        val error = result as AppResult.Error
        assertTrue(error.message.contains("too short"))
        assertEquals(0, fakeRepository.callCount)
    }

    @Test
    fun invoke_withValidText_callsRepositoryAndReturnsSuccess() = runTest {
        val fakeRepository = FakeAiRepository().apply {
            nextResult = AppResult.Success(AiAnswer(answer = "4", explanation = "2+2=4"))
        }
        val useCase = AnswerScreenTextUseCase(fakeRepository)

        val result = useCase("What is 2 + 2?")

        assertTrue(result is AppResult.Success)
        val success = result as AppResult.Success
        assertEquals("4", success.data.answer)
        assertEquals("2+2=4", success.data.explanation)
        assertEquals(1, fakeRepository.callCount)
    }

    private class FakeAiRepository : AiRepository {
        var callCount = 0
        var nextResult: AppResult<AiAnswer> = AppResult.Success(AiAnswer("Default"))

        override suspend fun answerScreenText(rawOcrText: String, sessionId: String?): AppResult<AiAnswer> {
            callCount++
            return nextResult
        }
    }
}
