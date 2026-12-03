package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.preferences.PreferenceBackupEntry
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GlobalSettingsModuleHandler @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    @BackupGson private val gson: Gson
) : BackupModuleHandler {

    override val section = BackupSection.GLOBAL_SETTINGS

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        val entries = userPreferencesRepository.exportPreferencesForBackup()
            .filter { isBackedUp(it.key) }
        gson.toJson(entries)
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        userPreferencesRepository.exportPreferencesForBackup()
            .count { isBackedUp(it.key) }
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, PreferenceBackupEntry::class.java).type
        val entries: List<PreferenceBackupEntry> = gson.fromJson<List<PreferenceBackupEntry>>(payload, type)
            .orEmpty()
            .filterNot { isSecretKey(it.key) }
        // Clear only the keys this handler owns (exclude playlist, quickfill, equalizer keys).
        // AI API keys are never in a backup, so the ones on this phone are kept.
        userPreferencesRepository.clearPreferencesExceptKeys(
            PlaylistsModuleHandler.PLAYLIST_KEYS +
            QuickFillModuleHandler.QUICK_FILL_KEYS +
            EqualizerModuleHandler.EQUALIZER_KEYS +
            AI_API_KEY_NAMES
        )
        if (entries.isNotEmpty()) {
            userPreferencesRepository.importPreferencesFromBackup(entries, clearExisting = false)
        }
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    companion object {
        /** Keys managed by dedicated module handlers, excluded from global settings. */
        val EXCLUDED_KEYS = PlaylistsModuleHandler.PLAYLIST_KEYS +
            QuickFillModuleHandler.QUICK_FILL_KEYS +
            EqualizerModuleHandler.EQUALIZER_KEYS

        /** AiPreferencesRepository stores provider API keys in the same "settings" DataStore. */
        val AI_API_KEY_NAMES: Set<String> =
            com.twilighty.lmusic.data.ai.provider.AiProvider.entries.map { "${it.name.lowercase()}_api_key" }.toSet()

        /** Secrets never leave the phone in a backup, and are ignored if an older backup has them. */
        fun isSecretKey(key: String?): Boolean =
            key != null && (key in AI_API_KEY_NAMES || key.endsWith("_api_key"))

        fun isBackedUp(key: String): Boolean = key !in EXCLUDED_KEYS && !isSecretKey(key)
    }
}
