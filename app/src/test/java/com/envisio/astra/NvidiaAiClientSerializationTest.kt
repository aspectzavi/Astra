package com.envisio.astra

import com.envisio.astra.data.model.ChatCompletionRequest
import com.envisio.astra.data.model.ChatCompletionResponse
import com.envisio.astra.data.model.ChatMessage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class NvidiaAiClientSerializationTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun serializeChatCompletionRequest_producesValidJson() {
        val request = ChatCompletionRequest(
            model = "nvidia/nemotron-3.5-bolt-e4b",
            messages = listOf(
                ChatMessage(role = "system", content = "Sys prompt"),
                ChatMessage(role = "user", content = "User prompt")
            ),
            temperature = 0.2,
            maxTokens = 1024
        )

        val jsonString = json.encodeToString(request)
        val decoded = json.decodeFromString<ChatCompletionRequest>(jsonString)

        assertEquals("nvidia/nemotron-3.5-bolt-e4b", decoded.model)
        assertEquals(2, decoded.messages.size)
        assertEquals("Sys prompt", decoded.messages[0].content)
        assertEquals("User prompt", decoded.messages[1].content)
        assertEquals(1024, decoded.maxTokens)
    }

    @Test
    fun deserializeChatCompletionResponse_parsesCorrectly() {
        val rawJsonResponse = """
            {
              "id": "chatcmpl-12345",
              "object": "chat.completion",
              "created": 1677652288,
              "model": "nvidia/nemotron-3.5-bolt-e4b",
              "choices": [
                {
                  "index": 0,
                  "message": {
                    "role": "assistant",
                    "content": "The answer is 4."
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()

        val response = json.decodeFromString<ChatCompletionResponse>(rawJsonResponse)

        assertEquals("chatcmpl-12345", response.id)
        assertEquals("nvidia/nemotron-3.5-bolt-e4b", response.model)
        assertEquals(1, response.choices.size)
        assertEquals("The answer is 4.", response.choices[0].message.content)
    }
}
