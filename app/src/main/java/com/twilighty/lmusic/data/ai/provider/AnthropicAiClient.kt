package com.twilighty.lmusic.data.ai.provider

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaFallbacksParam
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import kotlin.jvm.optionals.getOrNull

/**
 * Anthropic (Claude) provider through the official Java SDK.
 *
 * No temperature is sent: current Claude models reject sampling parameters. Thinking is left at
 * the model's default (adaptive on current models), so the reply's text blocks hold the answer.
 * On models that support it, a refused request is retried server-side on another model
 * (`fallbacks: "default"`, beta), so a playlist prompt that trips a safety classifier still
 * gets an answer.
 */
class AnthropicAiClient(private val apiKey: String) : AiClient {

    override suspend fun generateContent(
        model: String,
        systemPrompt: String,
        prompt: String,
        temperature: Float
    ): String = withContext(Dispatchers.IO) {
        val resolvedModel = model.ifBlank { DEFAULT_MODEL }
        val builder = MessageCreateParams.builder()
            .model(resolvedModel)
            .maxTokens(MAX_TOKENS)
            .system(systemPrompt)
            .addUserMessage(prompt)
        if (supportsServerFallbacks(resolvedModel)) {
            builder.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacks(BetaFallbacksParam.ofDefault())
        }
        val params = builder.build()

        withClient(resolvedModel) { client ->
            replyText(client.beta().messages().create(params), resolvedModel)
        }
    }

    override suspend fun countTokens(model: String, systemPrompt: String, prompt: String): Int {
        return (systemPrompt.length + prompt.length) / 4
    }

    override suspend fun getAvailableModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        runCatching { fetchModelIds(apiKey) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: FALLBACK_MODELS
    }

    override suspend fun validateApiKey(apiKey: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { fetchModelIds(apiKey) }.isSuccess
    }

    override fun getDefaultModel(): String = DEFAULT_MODEL

    private fun fetchModelIds(key: String): List<String> {
        val client = buildClient(key)
        try {
            return client.models().list().autoPager()
                .map { it.id() }
                .filter { it.startsWith("claude-") }
                .distinct()
        } finally {
            client.close()
        }
    }

    private fun <T> withClient(model: String, block: (AnthropicClient) -> T): T {
        val client = buildClient(apiKey)
        try {
            return block(client)
        } catch (e: AnthropicServiceException) {
            throw AiProviderSupport.createException(
                providerName = PROVIDER_NAME,
                statusCode = e.statusCode(),
                transportMessage = e.message,
                responseBody = e.body().toString(),
                requestedModel = model,
                cause = e
            )
        } catch (e: Exception) {
            throw AiProviderSupport.wrapThrowable(PROVIDER_NAME, e, model)
        } finally {
            client.close()
        }
    }

    private fun buildClient(key: String): AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(key)
        // The orchestrator gives up after 60 s, so don't let the SDK's own retries outlast it.
        .timeout(Duration.ofSeconds(55))
        .maxRetries(1)
        .build()

    private fun replyText(message: BetaMessage, model: String): String {
        if (message.stopReason().getOrNull() == BetaStopReason.REFUSAL) {
            throw AiProviderSupport.createException(
                providerName = PROVIDER_NAME,
                statusCode = null,
                transportMessage = "Claude declined this request. Try rewording the playlist description.",
                responseBody = null,
                requestedModel = model
            )
        }
        val text = message.content()
            .mapNotNull { block -> block.text().getOrNull()?.text() }
            .joinToString("")
        if (text.isBlank()) {
            throw AiProviderSupport.createException(
                providerName = PROVIDER_NAME,
                statusCode = null,
                transportMessage = "Claude returned an empty reply.",
                responseBody = null,
                requestedModel = model
            )
        }
        return text
    }

    companion object {
        private const val PROVIDER_NAME = "Anthropic"
        private const val MAX_TOKENS = 16_000L

        const val DEFAULT_MODEL = "claude-opus-5-5"

        /** Models that accept `fallbacks: "default"`; others reject the parameter. */
        private val SERVER_FALLBACK_MODELS = setOf(
            "claude-opus-5-5",
            "claude-sonnet-5-5",
            "claude-fable-5-2",
            "claude-fable-5-1"
        )

        internal fun supportsServerFallbacks(model: String): Boolean = model.trim() in SERVER_FALLBACK_MODELS

        /** Shown when the model list can't be fetched. */
        val FALLBACK_MODELS = listOf(
            "claude-opus-5-5",
            "claude-sonnet-5-5",
            "claude-haiku-5-5"
        )
    }
}
