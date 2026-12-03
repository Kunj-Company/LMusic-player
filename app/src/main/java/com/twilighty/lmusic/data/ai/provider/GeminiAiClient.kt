package com.twilighty.lmusic.data.ai.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Gemini provider over the REST API. See [GeminiRest] for why the SDK is not used.
 */
class GeminiAiClient(private val apiKey: String) : AiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun generateContent(
        model: String,
        systemPrompt: String,
        prompt: String,
        temperature: Float
    ): String {
        return withContext(Dispatchers.IO) {
            val resolvedModel = model.ifBlank { GeminiRest.DEFAULT_MODEL }
            val body = GeminiRest.buildGenerateRequest(systemPrompt, prompt, temperature)
                .toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(GeminiRest.generateContentUrl(resolvedModel))
                .header(GeminiRest.API_KEY_HEADER, apiKey)
                .post(body)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string()
                    if (!response.isSuccessful) {
                        throw AiProviderSupport.createException(
                            providerName = PROVIDER_NAME,
                            statusCode = response.code,
                            transportMessage = response.message,
                            responseBody = responseBody,
                            requestedModel = resolvedModel
                        )
                    }
                    GeminiRest.parseGenerateResponse(responseBody.orEmpty())
                }
            } catch (e: Exception) {
                throw AiProviderSupport.wrapThrowable(PROVIDER_NAME, e, resolvedModel)
            }
        }
    }

    override suspend fun countTokens(model: String, systemPrompt: String, prompt: String): Int {
        return (systemPrompt.length + prompt.length) / 4
    }

    override suspend fun getAvailableModels(apiKey: String): List<String> {
        return withContext(Dispatchers.IO) {
            runCatching { fetchModelIds(apiKey) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: GeminiRest.FALLBACK_MODELS
        }
    }

    override suspend fun validateApiKey(apiKey: String): Boolean {
        return withContext(Dispatchers.IO) {
            runCatching { listModelsRequest(apiKey).use { it.isSuccessful } }.getOrDefault(false)
        }
    }

    override fun getDefaultModel(): String = GeminiRest.DEFAULT_MODEL

    /** Models available to [apiKey]; throws when the list request fails. */
    internal fun fetchModelIds(apiKey: String): List<String> {
        listModelsRequest(apiKey).use { response ->
            val body = response.body?.string()
            if (!response.isSuccessful) {
                throw AiProviderSupport.createException(
                    providerName = PROVIDER_NAME,
                    statusCode = response.code,
                    transportMessage = response.message,
                    responseBody = body,
                    requestedModel = null
                )
            }
            return GeminiRest.parseModelIds(body.orEmpty())
        }
    }

    private fun listModelsRequest(apiKey: String) = client.newCall(
        Request.Builder()
            .url(GeminiRest.listModelsUrl())
            .header(GeminiRest.API_KEY_HEADER, apiKey)
            .get()
            .build()
    ).execute()

    private companion object {
        const val PROVIDER_NAME = "Gemini"
    }
}
