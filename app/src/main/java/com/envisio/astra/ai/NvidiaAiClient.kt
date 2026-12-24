package com.envisio.astra.ai

import com.envisio.astra.BuildConfig
import com.envisio.astra.analytics.AppEventTracker
import com.envisio.astra.auth.SupabaseClientProvider
import com.envisio.astra.core.config.AppConfig
import com.envisio.astra.core.logging.AppLogger
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.data.model.ChatCompletionResponse
import com.envisio.astra.data.model.ChatMessage
import com.envisio.astra.data.model.ManagedAiRequest
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.model.QuizPage
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Managed Astra gateway client. Provider credentials never live in the APK. */
class NvidiaAiClient(
    private val httpClient: HttpClient,
    private val config: AppConfig,
    private val eventTracker: AppEventTracker? = null
) {
    suspend fun generateAnswer(rawOcrText: String, sessionId: String? = null): AppResult<AiAnswer> =
        requestManaged(rawOcrText, "screen_question", sessionId)

    suspend fun generateDocumentAnswer(prompt: String): AppResult<AiAnswer> =
        requestManaged(prompt, "pdf_question")

    suspend fun generateQuizAnswer(pages: List<QuizPage>, sessionId: String? = null): AppResult<AiAnswer> {
        val combined = pages.joinToString("\n\n") {
            "--- PAGE ${it.number} ---\n${PromptBuilder.sanitizeOcrText(it.text)}"
        }
        return requestManaged(combined, "quiz_answer", sessionId)
    }

    suspend fun listModels(): AppResult<List<String>> =
        AppResult.Success(listOf(config.nvidiaModel))

    suspend fun generateFollowUp(question: String, studyContext: String, sessionId: String? = null): AppResult<AiAnswer> =
        requestManaged("Study context:\n$studyContext\n\nStudent follow-up:\n$question", "tutor_session", sessionId)

    private suspend fun requestManaged(rawText: String, eventType: String, sessionId: String? = null): AppResult<AiAnswer> {
        val startedAt = System.currentTimeMillis()
        if (!SupabaseClientProvider.isConfigured) {
            return AppResult.Error("Astra is not connected to its study service yet.", isRetryable = false)
        }
        val token = SupabaseClientProvider.accessTokenOrNull()
            ?: return AppResult.Error("Please sign in again to continue studying.", isRetryable = false)
        if (rawText.isBlank()) return AppResult.Error("There is no study content to analyze.", isRetryable = false)

        val payload = ManagedAiRequest(
            eventType = eventType,
            model = config.nvidiaModel,
            messages = listOf(
                ChatMessage("system", PromptBuilder.buildSystemMessage().content),
                ChatMessage("user", PromptBuilder.buildUserMessage(rawText).content)
            ),
            sessionId = sessionId
        )

        var attempt = 0
        var backoffMs = 750L
        while (attempt < 3) {
            attempt++
            try {
                val response = httpClient.post("${BuildConfig.SUPABASE_URL}/functions/v1/astra-ai") {
                    contentType(ContentType.Application.Json)
                    header("apikey", BuildConfig.SUPABASE_KEY)
                    header(HttpHeaders.Authorization, "Bearer $token")
                    setBody(payload)
                }
                when {
                    response.status == HttpStatusCode.OK -> {
                        val body = response.body<ChatCompletionResponse>()
                        val content = body.choices.firstOrNull()?.message?.content?.trim()
                        if (content.isNullOrEmpty()) return AppResult.Error("Astra returned an empty study answer.")
                        val parsed = parseAnswerContent(content)
                        eventTracker?.track("ai_request", "ai", "success", sessionId, System.currentTimeMillis() - startedAt, metadata = mapOf("event_type" to eventType, "model" to (body.model ?: config.nvidiaModel)))
                        return AppResult.Success(AiAnswer(parsed.first, parsed.second, body.model ?: config.nvidiaModel, body.id))
                    }
                    response.status.value == 402 -> { eventTracker?.track("ai_request", "ai", "failed", sessionId, System.currentTimeMillis() - startedAt, "insufficient_credits", mapOf("event_type" to eventType)); return AppResult.Error(
                        "Your Astra study credits are used up. Choose a package to continue.", isRetryable = false
                    ) }
                    response.status == HttpStatusCode.Unauthorized -> { eventTracker?.track("ai_request", "ai", "failed", sessionId, System.currentTimeMillis() - startedAt, "unauthorized", mapOf("event_type" to eventType)); return AppResult.Error(
                        "Please sign in again to continue studying.", isRetryable = false
                    ) }
                    response.status.value in 500..599 && attempt < 3 -> {
                        delay(backoffMs)
                        backoffMs *= 2
                    }
                    else -> { eventTracker?.track("ai_request", "ai", "failed", sessionId, System.currentTimeMillis() - startedAt, "http_${response.status.value}", mapOf("event_type" to eventType)); return AppResult.Error(
                        if (response.status.value in 500..599) "Astra is temporarily unavailable. Please try again."
                        else "Astra could not process that study request.",
                        isRetryable = response.status.value >= 500
                    ) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Managed AI request failed", e)
                if (attempt == 3) { eventTracker?.track("ai_request", "ai", "failed", sessionId, System.currentTimeMillis() - startedAt, "network_error", mapOf("event_type" to eventType)); return AppResult.Error("Astra could not connect right now.", e, true) }
                delay(backoffMs)
                backoffMs *= 2
            }
        }
        return AppResult.Error("Astra could not complete the request.", isRetryable = true)
    }

    private fun parseAnswerContent(content: String): Pair<String, String?> {
        val marker = "\n\nExplanation:"
        return if (content.contains(marker, ignoreCase = true)) {
            val index = content.indexOf(marker, ignoreCase = true)
            content.substring(0, index).trim() to content.substring(index + marker.length).trim().ifEmpty { null }
        } else content to null
    }

    companion object { private const val TAG = "NvidiaAiClient" }
}
