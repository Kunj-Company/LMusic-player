package com.twilighty.lmusic.data.ai.provider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Request and response handling for the Gemini REST API (`models.generateContent`, `models.list`).
 *
 * The app talks to Gemini over plain HTTP instead of Google's `generativeai` SDK: that SDK is built
 * on Ktor client 2, and the app's Ktor 3 server replaces Ktor's shared modules with versions it
 * can't call (`NoSuchMethodError` on every request). Kept free of Android and OkHttp so it runs in
 * JVM tests.
 */
internal object GeminiRest {

    const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    const val API_KEY_HEADER = "x-goog-api-key"

    /** Stable, free-tier text model (checked against the Gemini model list, 2026-12). */
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

    /** Shown when the model list can't be fetched. Shut-down ids must not be listed here. */
    val FALLBACK_MODELS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.6-flash",
        "gemini-3.8-flash",
        "gemini-3.1-flash-lite",
        "gemini-3-flash-preview",
        "gemini-3.1-pro-preview",
        "gemini-2.5-flash-lite"
    )

    /** Words in model ids that mark models which can't answer a text prompt with text. */
    private val NON_TEXT_MODEL_MARKERS = listOf(
        "embedding", "tts", "image", "live", "audio", "transcribe", "robotics", "computer-use", "aqa"
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun generateContentUrl(model: String): String = "$BASE_URL/models/${model.trim()}:generateContent"

    fun listModelsUrl(): String = "$BASE_URL/models?pageSize=1000"

    fun buildGenerateRequest(systemPrompt: String, prompt: String, temperature: Float): String {
        val body = buildJsonObject {
            if (systemPrompt.isNotBlank()) {
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") { add(textPart(systemPrompt)) }
                }
            }
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") { add(textPart(prompt)) }
                    }
                )
            }
            putJsonObject("generationConfig") {
                put("temperature", temperature)
                put("topP", 0.95f)
            }
        }
        return body.toString()
    }

    /**
     * Returns the answer text of the first candidate, leaving out thought parts.
     * Throws [GeminiEmptyResponseException] when there is no text, saying why when Gemini does.
     */
    fun parseGenerateResponse(body: String): String {
        val root = json.parseToJsonElement(body) as? JsonObject
            ?: throw GeminiEmptyResponseException("Gemini returned a response that is not a JSON object.")

        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        val parts = ((candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray).orEmpty()
        val text = parts
            .mapNotNull { it as? JsonObject }
            .filterNot { (it["thought"] as? JsonPrimitive)?.booleanOrNull == true }
            .mapNotNull { (it["text"] as? JsonPrimitive)?.contentOrNull }
            .joinToString("")

        if (text.isNotBlank()) return text

        val blockReason = ((root["promptFeedback"] as? JsonObject)?.get("blockReason") as? JsonPrimitive)
            ?.contentOrNull
        if (blockReason != null) {
            throw GeminiEmptyResponseException("Gemini blocked the prompt by its safety filters ($blockReason).")
        }
        val finishReason = (candidate?.get("finishReason") as? JsonPrimitive)?.contentOrNull
        throw when (finishReason) {
            null, "STOP" -> GeminiEmptyResponseException("Gemini returned an empty response.")
            "SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "RECITATION" ->
                GeminiEmptyResponseException("Gemini's answer was blocked by its safety filters ($finishReason).")
            else -> GeminiEmptyResponseException("Gemini returned an empty response (finish reason $finishReason).")
        }
    }

    /** Ids (without `models/`) of Gemini models that support `generateContent` and answer in text. */
    fun parseModelIds(body: String): List<String> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return emptyList()
        return (root["models"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { model ->
                val methods = (model["supportedGenerationMethods"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                methods == null || "generateContent" in methods
            }
            .mapNotNull { (it["name"] as? JsonPrimitive)?.contentOrNull?.removePrefix("models/") }
            .filter { id ->
                id.startsWith("gemini", ignoreCase = true) &&
                    NON_TEXT_MODEL_MARKERS.none { id.contains(it, ignoreCase = true) }
            }
            .distinct()
    }

    private fun textPart(text: String) = buildJsonObject { put("text", text) }

    private fun JsonArray?.orEmpty(): JsonArray = this ?: buildJsonArray { }
}

internal class GeminiEmptyResponseException(message: String) : Exception(message)
