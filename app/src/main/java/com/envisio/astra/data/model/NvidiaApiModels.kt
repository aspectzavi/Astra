package com.envisio.astra.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChatMessage(
    @SerialName("role") val role: String,
    @SerialName("content") val content: String
)

@Serializable
data class ChatCompletionRequest(
    @SerialName("model") val model: String,
    @SerialName("messages") val messages: List<ChatMessage>,
    @SerialName("temperature") val temperature: Double = 0.2,
    @SerialName("max_tokens") val maxTokens: Int = 1024
)

@Serializable
data class ChatChoice(
    @SerialName("index") val index: Int = 0,
    @SerialName("message") val message: ChatMessage,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
data class ChatUsage(
    @SerialName("prompt_tokens") val promptTokens: Int? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
    @SerialName("total_tokens") val totalTokens: Int? = null
)

@Serializable
data class ChatCompletionResponse(
    @SerialName("id") val id: String? = null,
    @SerialName("object") val objectType: String? = null,
    @SerialName("created") val created: Long? = null,
    @SerialName("model") val model: String? = null,
    @SerialName("choices") val choices: List<ChatChoice> = emptyList(),
    @SerialName("usage") val usage: ChatUsage? = null
)

@Serializable
data class ApiErrorDetail(
    @SerialName("message") val message: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("code") val code: String? = null
)

@Serializable
data class ApiErrorResponse(
    @SerialName("error") val error: ApiErrorDetail? = null
)

@Serializable
data class ManagedAiRequest(
    @SerialName("eventType") val eventType: String,
    @SerialName("messages") val messages: List<ChatMessage>,
    @SerialName("model") val model: String,
    @SerialName("sessionId") val sessionId: String? = null
)

@Serializable
data class NvidiaModelsResponse(
    @SerialName("data") val data: List<NvidiaModel> = emptyList()
)

@Serializable
data class NvidiaModel(
    @SerialName("id") val id: String,
    @SerialName("owned_by") val ownedBy: String? = null
)
