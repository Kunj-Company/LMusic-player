package com.twilighty.lmusic.data.ai.provider

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class GeminiRestTest {

    @Test
    fun `request carries system instruction, user prompt and temperature`() {
        val body = Json.parseToJsonElement(
            GeminiRest.buildGenerateRequest("You curate playlists.", "Rainy evening \"jazz\"", 0.6f)
        ).jsonObject

        val system = body["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray[0].jsonObject
        assertThat(system["text"]!!.jsonPrimitive.content).isEqualTo("You curate playlists.")
        val content = body["contents"]!!.jsonArray[0].jsonObject
        assertThat(content["role"]!!.jsonPrimitive.content).isEqualTo("user")
        assertThat(content["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
            .isEqualTo("Rainy evening \"jazz\"")
        assertThat(body["generationConfig"]!!.jsonObject["temperature"]!!.jsonPrimitive.float).isEqualTo(0.6f)
    }

    @Test
    fun `request leaves out a blank system instruction`() {
        val body = Json.parseToJsonElement(GeminiRest.buildGenerateRequest(" ", "hi", 0.7f)).jsonObject
        assertThat(body.containsKey("systemInstruction")).isFalse()
    }

    @Test
    fun `url puts the model in the path and the key is not in it`() {
        assertThat(GeminiRest.generateContentUrl("gemini-3.5-flash-lite"))
            .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent")
    }

    @Test
    fun `response text joins answer parts and skips thoughts`() {
        val response = """
            {"candidates":[{"content":{"role":"model","parts":[
              {"text":"Let me think about jazz","thought":true},
              {"text":"```json\n[\"1\",","thoughtSignature":"abc"},
              {"text":"\"2\"]\n```"}
            ]},"finishReason":"STOP"}],"usageMetadata":{"totalTokenCount":42}}
        """.trimIndent()

        assertThat(GeminiRest.parseGenerateResponse(response)).isEqualTo("```json\n[\"1\",\"2\"]\n```")
    }

    @Test
    fun `blocked prompt says it was blocked`() {
        val error = assertThrows<GeminiEmptyResponseException> {
            GeminiRest.parseGenerateResponse("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        }
        assertThat(error.message).contains("safety")
        assertThat(error.message).contains("SAFETY")
    }

    @Test
    fun `empty candidate reports the finish reason`() {
        val error = assertThrows<GeminiEmptyResponseException> {
            GeminiRest.parseGenerateResponse("""{"candidates":[{"content":{"role":"model"},"finishReason":"MAX_TOKENS"}]}""")
        }
        assertThat(error.message).contains("MAX_TOKENS")
    }

    @Test
    fun `model list keeps text models that support generateContent`() {
        val body = """
            {"models":[
              {"name":"models/gemini-3.5-flash-lite","supportedGenerationMethods":["generateContent","countTokens"]},
              {"name":"models/gemini-3.8-flash","supportedGenerationMethods":["generateContent"]},
              {"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]},
              {"name":"models/gemini-3.8-flash-tts","supportedGenerationMethods":["generateContent"]},
              {"name":"models/gemini-4-live","supportedGenerationMethods":["bidiGenerateContent"]},
              {"name":"models/imagen-4.0-generate","supportedGenerationMethods":["predict"]}
            ],"nextPageToken":"x"}
        """.trimIndent()

        assertThat(GeminiRest.parseModelIds(body))
            .containsExactly("gemini-3.5-flash-lite", "gemini-3.8-flash").inOrder()
    }

    @Test
    fun `model list survives an unexpected body`() {
        assertThat(GeminiRest.parseModelIds("not json")).isEmpty()
    }

    @Test
    fun `fallback list has the default and no shut down models`() {
        assertThat(GeminiRest.FALLBACK_MODELS).contains(GeminiRest.DEFAULT_MODEL)
        assertThat(GeminiRest.FALLBACK_MODELS).containsNoneOf(
            "gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-3-pro-preview", "gemini-3.1-flash-lite-preview"
        )
    }

    @Test
    fun `invalid key error is read as an api key problem`() {
        val error = AiProviderSupport.createException(
            providerName = "Gemini",
            statusCode = 400,
            transportMessage = "Bad Request",
            responseBody = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}""",
            requestedModel = "gemini-3.5-flash-lite"
        )

        assertThat(error.message).contains("API key not valid")
        assertThat(error.isApiKeyIssue()).isTrue()
    }

    @Test
    fun `chain failure ignores providers that were never tried`() {
        assertThat(AiProviderSupport.describeChainFailure(emptyList())).contains("No API key configured")

        val single = AiProviderSupport.describeChainFailure(listOf("GEMINI: Gemini API error (500): Internal"))
        assertThat(single).isEqualTo("AI generation failed: GEMINI: Gemini API error (500): Internal")
        assertThat(single).doesNotContain("API key")
    }
}
