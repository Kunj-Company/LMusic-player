package com.twilighty.lmusic.data.ai

import com.twilighty.lmusic.data.ai.provider.GeminiAiClient
import com.twilighty.lmusic.data.ai.provider.GeminiRest
import com.twilighty.lmusic.data.repository.MusicRepository
import com.twilighty.lmusic.data.worker.AiWorkerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class GeminiModel(
    val name: String,
    val displayName: String
)

@Singleton
class GeminiModelService @Inject constructor(
    private val orchestrator: AiOrchestrator,
    private val digestGenerator: UserProfileDigestGenerator,
    private val musicRepository: MusicRepository,
    private val workerManager: AiWorkerManager
) {

    /**
     * Fetches available Gemini models using the provided API key.
     * Returns a list of model names that are available for the user.
     */
    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModel>> {
        return withContext(Dispatchers.IO) {
            try {
                if (apiKey.isBlank()) {
                    return@withContext Result.failure(Exception("API Key is required"))
                }

                // Use a lightweight model to test the API key and fetch available models
                // We'll make a request to list models using the Gemini API
                val response = makeModelsListRequest(apiKey)

                Result.success(response)
            } catch (e: Exception) {
                Timber.e(e, "Error fetching Gemini models")
                Result.failure(e)
            }
        }
    }

    private suspend fun makeModelsListRequest(apiKey: String): List<GeminiModel> {
        return withContext(Dispatchers.IO) {
            val ids = try {
                GeminiAiClient(apiKey).fetchModelIds(apiKey)
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch Gemini models, returning defaults")
                emptyList()
            }
            if (ids.isEmpty()) {
                getDefaultModels()
            } else {
                ids.map { GeminiModel(name = it, displayName = formatDisplayName(it)) }
                    .sortedBy { it.displayName.lowercase() }
            }
        }
    }

    /**
     * Estimates the token count for a piece of text.
     * Uses a conservative 4 chars per token rule for non-Gemini providers,
     * but we recommend using the specific countTokens method on AiClient for accuracy.
     */
    fun estimateTokens(text: String): Int {
        return (text.length / 4).coerceAtLeast(1)
    }

    /**
     * High-level method to perform an AI operation.
     * Starts a background worker if [runInBackground] is true, 
     * otherwise executes immediately and returns the result.
     */
    suspend fun performAiTask(
        prompt: String,
        type: AiSystemPromptType,
        runInBackground: Boolean = false,
        temperature: Float = 0.7f
    ): String? {
        if (runInBackground) {
            workerManager.enqueueAiTask(prompt, type, temperature)
            return null
        } else {
            val allSongs = musicRepository.getAllSongsOnce()
            val context = if (type == AiSystemPromptType.PLAYLIST || 
                            type == AiSystemPromptType.TAGGING || 
                            type == AiSystemPromptType.PERSONA) {
                digestGenerator.generateDigest(allSongs)
            } else ""

            return orchestrator.generateContent(
                prompt = prompt,
                type = type,
                temperature = temperature,
                context = context
            )
        }
    }

    private fun formatDisplayName(modelName: String): String {
        // Convert "gemini-2.5-flash" to "Gemini 2.5 Flash"
        return modelName
            .split("-")
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
    }

    private fun getDefaultModels(): List<GeminiModel> =
        GeminiRest.FALLBACK_MODELS.map { GeminiModel(name = it, displayName = formatDisplayName(it)) }
}
