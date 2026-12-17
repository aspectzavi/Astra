package com.envisio.astra.ai

import com.envisio.astra.core.config.AppConfig
import com.envisio.astra.core.logging.AppLogger
import com.envisio.astra.core.util.AppResult
import com.envisio.astra.data.model.ApiErrorResponse
import com.envisio.astra.data.model.ChatCompletionRequest
import com.envisio.astra.data.model.ChatCompletionResponse
import com.envisio.astra.data.model.NvidiaModelsResponse
import com.envisio.astra.domain.model.AiAnswer
import com.envisio.astra.domain.model.QuizPage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

class NvidiaAiClient(
    private val httpClient: HttpClient,
    private val config: AppConfig
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun generateAnswer(rawOcrText: String): AppResult<AiAnswer> {
        val apiKey = config.apiKey.trim()
        if (!config.isApiKeyConfigured()) {
            return AppResult.Error(
                message = "NVIDIA API key is not configured. Please set a valid key in settings.",
                isRetryable = false
            )
        }

        val systemMessage = PromptBuilder.buildSystemMessage()
        val userMessage = PromptBuilder.buildUserMessage(rawOcrText)

        val requestPayload = ChatCompletionRequest(
            model = config.nvidiaModel,
            messages = listOf(systemMessage, userMessage),
            temperature = config.temperature,
            maxTokens = config.maxTokens
        )

        var attempt = 0
        val maxAttempts = 3
        var backoffMs = 1000L

        while (attempt < maxAttempts) {
            attempt++
            val startTime = System.currentTimeMillis()
            AppLogger.i(TAG, "Executing AI completion request (Attempt $attempt of $maxAttempts)")

            try {
                val httpResponse: HttpResponse = httpClient.post(config.nvidiaBaseUrl) {
                    contentType(ContentType.Application.Json)
                    header(HttpHeaders.Authorization, "Bearer $apiKey")
                    setBody(requestPayload)
                }

                val duration = System.currentTimeMillis() - startTime
                AppLogger.i(TAG, "Received HTTP status ${httpResponse.status.value} in ${duration}ms")

                when (httpResponse.status) {
                    HttpStatusCode.OK -> {
                        val responseBody = httpResponse.body<ChatCompletionResponse>()
                        val choice = responseBody.choices.firstOrNull()
                        val content = choice?.message?.content?.trim()

                        if (content.isNullOrEmpty()) {
                            return AppResult.Error("Received empty response from AI model.")
                        }

                        val parsedAnswer = parseAnswerContent(content)
                        return AppResult.Success(
                            AiAnswer(
                                answer = parsedAnswer.first,
                                explanation = parsedAnswer.second,
                                modelUsed = responseBody.model ?: config.nvidiaModel,
                                requestId = responseBody.id
                            )
                        )
                    }

                    HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> {
                        val errorText = parseErrorText(httpResponse.bodyAsText())
                        return AppResult.Error(
                            message = "Authentication failed (HTTP ${httpResponse.status.value}): $errorText",
                            isRetryable = false
                        )
                    }

                    HttpStatusCode.BadRequest -> {
                        val errorText = parseErrorText(httpResponse.bodyAsText())
                        return AppResult.Error(
                            message = "Invalid request (HTTP 400): $errorText",
                            isRetryable = false
                        )
                    }

                    HttpStatusCode.TooManyRequests,
                    HttpStatusCode.ServiceUnavailable,
                    HttpStatusCode.GatewayTimeout,
                    HttpStatusCode.RequestTimeout -> {
                        if (attempt < maxAttempts) {
                            AppLogger.w(TAG, "Transient error ${httpResponse.status.value}. Retrying in ${backoffMs}ms...")
                            delay(backoffMs)
                            backoffMs *= 2
                            continue
                        } else {
                            val errorText = parseErrorText(httpResponse.bodyAsText())
                            return AppResult.Error(
                                message = "Server busy or rate limited (${httpResponse.status.value}): $errorText",
                                isRetryable = true
                            )
                        }
                    }

                    else -> {
                        val errorText = parseErrorText(httpResponse.bodyAsText())
                        return AppResult.Error(
                            message = "NVIDIA API error (HTTP ${httpResponse.status.value}): $errorText",
                            isRetryable = httpResponse.status.value >= 500
                        )
                    }
                }
            } catch (e: CancellationException) {
                AppLogger.i(TAG, "Request was cancelled.")
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Network or execution error on attempt $attempt", e)
                if (attempt < maxAttempts) {
                    delay(backoffMs)
                    backoffMs *= 2
                } else {
                    return AppResult.Error(
                        message = e.localizedMessage ?: "Network connection error occurred.",
                        cause = e,
                        isRetryable = true
                    )
                }
            }
        }

        return AppResult.Error("Failed to complete request after $maxAttempts attempts.")
    }

    suspend fun generateQuizAnswer(pages: List<QuizPage>): AppResult<AiAnswer> {
        val combined = pages.joinToString("\n\n") {
            "--- PAGE ${it.number} ---\n${PromptBuilder.sanitizeOcrText(it.text)}"
        }
        return generateAnswer(combined)
    }

    suspend fun listModels(): AppResult<List<String>> {
        val apiKey = config.apiKey.trim()
        if (!config.isApiKeyConfigured()) {
            return AppResult.Error("Enter a valid NVIDIA API key before loading models.", isRetryable = false)
        }

        return try {
            val response: HttpResponse = httpClient.get(modelsUrl()) {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
            }
            if (response.status == HttpStatusCode.OK) {
                AppResult.Success(
                    response.body<NvidiaModelsResponse>().data
                        .map { it.id }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                )
            } else {
                AppResult.Error(
                    "Could not load NVIDIA models (HTTP ${response.status.value}): ${parseErrorText(response.bodyAsText())}",
                    isRetryable = response.status.value >= 500
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Error(e.localizedMessage ?: "Could not load NVIDIA models.", cause = e, isRetryable = true)
        }
    }

    private fun modelsUrl(): String = config.nvidiaBaseUrl
        .substringBeforeLast("/chat/completions")
        .trimEnd('/') + "/models"

    private fun parseErrorText(rawBody: String): String {
        return try {
            val apiError = json.decodeFromString<ApiErrorResponse>(rawBody)
            apiError.error?.message ?: rawBody.take(200)
        } catch (_: Exception) {
            rawBody.take(200)
        }
    }

    private fun parseAnswerContent(content: String): Pair<String, String?> {
        val explanationMarker = "\n\nExplanation:"
        return if (content.contains(explanationMarker, ignoreCase = true)) {
            val index = content.indexOf(explanationMarker, ignoreCase = true)
            val mainAnswer = content.substring(0, index).trim()
            val explanation = content.substring(index + explanationMarker.length).trim()
            Pair(mainAnswer, explanation.ifEmpty { null })
        } else {
            Pair(content, null)
        }
    }

    companion object {
        private const val TAG = "NvidiaAiClient"
    }
}
