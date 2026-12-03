package com.twilighty.lmusic.data.ai.provider

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class AnthropicAiClientTest {

    @Test
    fun `server fallbacks are sent only to models that accept them`() {
        assertThat(AnthropicAiClient.supportsServerFallbacks("claude-opus-5-5")).isTrue()
        assertThat(AnthropicAiClient.supportsServerFallbacks(" claude-sonnet-5-5 ")).isTrue()
        assertThat(AnthropicAiClient.supportsServerFallbacks("claude-haiku-5-5")).isFalse()
        assertThat(AnthropicAiClient.supportsServerFallbacks("claude-opus-4-8")).isFalse()
    }

    @Test
    fun `default model is in the fallback model list`() {
        val client = AnthropicAiClient("test-key")
        assertThat(AnthropicAiClient.FALLBACK_MODELS).contains(client.getDefaultModel())
    }
}
