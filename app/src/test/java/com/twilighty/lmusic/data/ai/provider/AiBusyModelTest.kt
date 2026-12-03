package com.twilighty.lmusic.data.ai.provider

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class AiBusyModelTest {

    private fun failure(status: Int?, message: String, body: String? = null) = AiProviderException(
        providerName = "Gemini",
        statusCode = status,
        requestedModel = "gemini-3.8-flash",
        rawBody = body,
        message = message
    )

    @Test
    fun `gemini high demand 503 is a busy model and does not start a cooldown`() {
        val busy = failure(
            503,
            "Gemini API error (503) with model 'gemini-3.8-flash': This model is currently experiencing high demand.",
            """{"error":{"code":503,"status":"UNAVAILABLE"}}"""
        )

        assertThat(busy.isModelBusy()).isTrue()
        assertThat(busy.shouldCooldown()).isFalse()
    }

    @Test
    fun `other server errors still start a cooldown`() {
        val outage = failure(500, "Gemini API error (500): Internal error")

        assertThat(outage.isModelBusy()).isFalse()
        assertThat(outage.shouldCooldown()).isTrue()
    }

    @Test
    fun `quota and key problems are not busy models`() {
        assertThat(failure(503, "quota exceeded").isModelBusy()).isFalse()
        assertThat(failure(401, "API key not valid").isModelBusy()).isFalse()
    }

    @Test
    fun `busy model retries once on the default model`() {
        assertThat(AiProviderSupport.busyRetryModel("gemini-3.8-flash", "gemini-3.5-flash-lite"))
            .isEqualTo("gemini-3.5-flash-lite")
        assertThat(AiProviderSupport.busyRetryModel("gemini-3.5-flash-lite", "gemini-3.5-flash-lite")).isNull()
        assertThat(AiProviderSupport.busyRetryModel("gemini-3.8-flash", " ")).isNull()
    }
}
