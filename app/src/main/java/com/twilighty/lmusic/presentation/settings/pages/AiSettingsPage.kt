package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.ai.provider.AiProvider
import com.twilighty.lmusic.data.preferences.AiPreferencesRepository
import com.twilighty.lmusic.presentation.screens.ActionSettingsItem
import com.twilighty.lmusic.presentation.screens.AiApiKeyItem
import com.twilighty.lmusic.presentation.screens.AiSystemPromptItem
import com.twilighty.lmusic.presentation.screens.AiUsageDateHeader
import com.twilighty.lmusic.presentation.screens.AiUsageLogItem
import com.twilighty.lmusic.presentation.screens.SwitchSettingItem
import com.twilighty.lmusic.presentation.screens.ThemeSelectorItem
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.ui.theme.GoogleSansRounded
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

// Owner: page agent B4. Page: SettingsPage.AI.
// AI features (beta): provider, API key, model, system prompt, usage.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "ai"

private const val ROW_PROVIDER = "ai_provider"
private const val ROW_SAFE_TOKEN = "safe_token_limit"
private const val ROW_API_KEY = "ai_api_key"
private const val ROW_MODEL = "ai_model"
private const val ROW_SYSTEM_PROMPT = "ai_system_prompt"
private const val ROW_USAGE = "ai_usage_report"
private const val ROW_ACTIVITY_LOG = "ai_activity_log"

private const val SECTION_PROVIDER = "Provider"
private const val SECTION_KEY = "API key"
private const val SECTION_MODEL = "Model"
private const val SECTION_PROMPT = "Prompt"
private const val SECTION_USAGE = "Usage"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val aiSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_PROVIDER, pageId = PAGE_ID, title = "AI provider",
        keywords = listOf(
            "provider", "gemini", "google", "deepseek", "groq", "mistral", "nvidia", "kimi",
            "moonshot", "glm", "zhipu", "openai", "chatgpt", "openrouter",
        ),
        section = SECTION_PROVIDER,
    ),
    SettingsSearchEntry(
        rowId = ROW_SAFE_TOKEN, pageId = PAGE_ID, title = "Safe token mode",
        keywords = listOf(
            "tokens", "token limit", "cost", "cheap", "deep context", "listening profile",
            "data sent to ai", "privacy",
        ),
        section = SECTION_PROVIDER,
    ),
    SettingsSearchEntry(
        rowId = ROW_API_KEY, pageId = PAGE_ID, title = "API key",
        keywords = listOf("credentials", "key", "token", "secret", "gemini api key", "sign in"),
        section = SECTION_KEY,
    ),
    SettingsSearchEntry(
        rowId = ROW_MODEL, pageId = PAGE_ID, title = "AI model",
        keywords = listOf("model selection", "model", "flash", "pro", "gpt", "llm"),
        section = SECTION_MODEL,
    ),
    SettingsSearchEntry(
        rowId = ROW_SYSTEM_PROMPT, pageId = PAGE_ID, title = "System prompt",
        keywords = listOf(
            "prompt behavior", "prompt behaviour", "instructions", "presets", "personality",
            "reset prompt",
        ),
        section = SECTION_PROMPT,
    ),
    SettingsSearchEntry(
        rowId = ROW_USAGE, pageId = PAGE_ID, title = "Usage report",
        keywords = listOf(
            "ai usage report", "total consumption", "tokens used", "clear logs", "cost", "usage",
        ),
        section = SECTION_USAGE,
    ),
    SettingsSearchEntry(
        rowId = ROW_ACTIVITY_LOG, pageId = PAGE_ID, title = "Activity log",
        keywords = listOf("ai activity log", "history", "requests", "logs", "recent ai calls"),
        section = SECTION_USAGE,
    ),
)

@Composable
fun AiSettingsPage(ctx: SettingsPageContext) {
    val settingsViewModel = ctx.settingsViewModel
    val uiState = ctx.uiState
    val currentAiApiKey by settingsViewModel.currentAiApiKey.collectAsStateWithLifecycle()
    val currentAiModel by settingsViewModel.currentAiModel.collectAsStateWithLifecycle()
    val currentAiSystemPrompt by settingsViewModel.currentAiSystemPrompt.collectAsStateWithLifecycle()
    val aiProvider by settingsViewModel.aiProvider.collectAsStateWithLifecycle()

    // Load the models when the page opens and again when the provider changes.
    LaunchedEffect(aiProvider) {
        // Small delay to let StateFlows settle after navigation
        delay(200)
        settingsViewModel.loadModelsForCurrentProvider()
    }

    // Provider
    SettingsGroup(title = stringResource(R.string.settings2_ai_provider_section)) {
        SettingsRow(ctx, ROW_PROVIDER) {
            ThemeSelectorItem(
                label = stringResource(R.string.settings2_ai_provider),
                description = stringResource(R.string.settings2_ai_provider_desc),
                options = AiProvider.entries.associate { it.name to it.displayName },
                selectedKey = aiProvider,
                onSelectionChanged = { settingsViewModel.onAiProviderChange(it) },
                leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) }
            )
        }
        SettingsRow(ctx, ROW_SAFE_TOKEN) {
            SwitchSettingItem(
                title = stringResource(R.string.settings2_ai_safe_token),
                subtitle = if (uiState.isSafeTokenLimitEnabled) {
                    stringResource(R.string.settings2_ai_safe_token_on)
                } else {
                    stringResource(R.string.settings2_ai_safe_token_off)
                },
                checked = uiState.isSafeTokenLimitEnabled,
                onCheckedChange = { settingsViewModel.setSafeTokenLimitEnabled(it) },
                leadingIcon = {
                    Icon(
                        painterResource(R.drawable.rounded_monitoring_24),
                        null,
                        tint = if (uiState.isSafeTokenLimitEnabled) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            )
        }
    }

    // API key
    SettingsGroup(title = stringResource(R.string.settings2_ai_key_section)) {
        val provider = AiProvider.fromString(aiProvider)
        val sourceLabel = when (provider) {
            AiProvider.GEMINI -> stringResource(R.string.settings2_ai_source_gemini)
            AiProvider.DEEPSEEK -> stringResource(R.string.settings2_ai_source_deepseek)
            AiProvider.GROQ -> stringResource(R.string.settings2_ai_source_groq)
            AiProvider.MISTRAL -> stringResource(R.string.settings2_ai_source_mistral)
            AiProvider.NVIDIA -> stringResource(R.string.settings2_ai_source_nvidia)
            AiProvider.KIMI -> stringResource(R.string.settings2_ai_source_kimi)
            AiProvider.GLM -> stringResource(R.string.settings2_ai_source_glm)
            AiProvider.OPENAI -> stringResource(R.string.settings2_ai_source_openai)
            AiProvider.OPENROUTER -> stringResource(R.string.settings2_ai_source_openrouter)
        }

        SettingsRow(ctx, ROW_API_KEY) {
            AiApiKeyItem(
                apiKey = currentAiApiKey,
                onApiKeySave = { settingsViewModel.onAiApiKeyChange(it) },
                title = stringResource(R.string.settings2_ai_key_title, provider.displayName),
                subtitle = stringResource(R.string.settings2_ai_key_desc, sourceLabel)
            )
        }
    }

    // Model: only once a key is saved.
    if (currentAiApiKey.isNotBlank()) {
        SettingsGroup(title = stringResource(R.string.settings2_ai_model_section)) {
            SettingsRow(ctx, ROW_MODEL) {
                if (uiState.isLoadingModels) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(R.string.settings2_ai_models_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (uiState.modelsFetchError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.modelsFetchError ?: stringResource(R.string.models_fetch_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else if (uiState.availableModels.isNotEmpty()) {
                    ThemeSelectorItem(
                        label = stringResource(R.string.settings2_ai_model),
                        description = stringResource(R.string.settings2_ai_model_desc),
                        options = uiState.availableModels.associate { it.name to it.displayName },
                        selectedKey = currentAiModel.ifEmpty { uiState.availableModels.firstOrNull()?.name ?: "" },
                        onSelectionChanged = { settingsViewModel.onAiModelChange(it) },
                        leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) }
                    )
                }
            }
        }
    }

    // System prompt (with presets and reset)
    SettingsGroup(title = stringResource(R.string.settings2_ai_prompt_section)) {
        SettingsRow(ctx, ROW_SYSTEM_PROMPT) {
            AiSystemPromptItem(
                systemPrompt = currentAiSystemPrompt,
                defaultPrompt = AiPreferencesRepository.DEFAULT_SYSTEM_PROMPT,
                onSystemPromptSave = { settingsViewModel.onAiSystemPromptChange(it) },
                onReset = { settingsViewModel.resetAiSystemPrompt() },
                title = stringResource(R.string.settings2_ai_system_prompt),
                subtitle = stringResource(R.string.settings2_ai_system_prompt_desc)
            )
        }
    }

    // Usage report and activity log
    SettingsGroup(title = stringResource(R.string.settings2_ai_usage_section)) {
        val recentAiUsage by settingsViewModel.recentAiUsage.collectAsStateWithLifecycle()
        val totalPromptTokens by settingsViewModel.totalPromptTokens.collectAsStateWithLifecycle()
        val totalOutputTokens by settingsViewModel.totalOutputTokens.collectAsStateWithLifecycle()
        val totalThoughtTokens by settingsViewModel.totalThoughtTokens.collectAsStateWithLifecycle()

        val totalTokens = totalPromptTokens + totalOutputTokens + totalThoughtTokens
        val totalTokStr = String.format(Locale.US, "%,d", totalTokens)
        val promptTokStr = String.format(Locale.US, "%,d", totalPromptTokens)
        val outputTokStr = String.format(Locale.US, "%,d", totalOutputTokens)
        val thoughtTokStr = String.format(Locale.US, "%,d", totalThoughtTokens)

        SettingsRow(ctx, ROW_USAGE) {
            ActionSettingsItem(
                title = stringResource(R.string.settings2_ai_usage),
                subtitle = stringResource(
                    R.string.settings2_ai_usage_desc,
                    totalTokStr,
                    promptTokStr,
                    outputTokStr,
                    thoughtTokStr
                ),
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.rounded_monitoring_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                },
                primaryActionLabel = stringResource(R.string.settings2_ai_clear_logs),
                onPrimaryAction = { settingsViewModel.clearAiUsageData() }
            )
        }

        if (recentAiUsage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            var expanded by remember { mutableStateOf(false) }
            val rotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f)

            SettingsRow(ctx, ROW_ACTIVITY_LOG) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                    color = Color.Transparent
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.rounded_monitoring_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.settings2_ai_activity_log, recentAiUsage.size),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = GoogleSansRounded),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) stringResource(R.string.cd_hide) else stringResource(R.string.cd_show),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.rotate(rotation)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 8.dp)
                    ) {
                        val dateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
                        val groupedUsage = recentAiUsage.groupBy {
                            dateFormat.format(Date(it.timestamp))
                        }

                        groupedUsage.forEach { (date, items) ->
                            AiUsageDateHeader(date = date)
                            items.forEach { usage ->
                                AiUsageLogItem(usage = usage)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}
