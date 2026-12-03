package com.twilighty.lmusic.data.equalizer

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.twilighty.lmusic.data.dsp.EqualizerState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.equalizerDataStore: DataStore<Preferences> by preferencesDataStore(name = EqualizerStore.STORE_NAME)

/** Where the equalizer state is kept. An interface so the controller can be tested on the JVM. */
interface EqualizerStateStore {
    suspend fun load(): EqualizerState
    suspend fun save(state: EqualizerState)
}

/**
 * The whole [EqualizerState] as one JSON string in its own DataStore file (`lmusic_equalizer`).
 *
 * The first load, when nothing is saved yet, takes over the old equalizer's settings from the
 * shared "settings" store ([LegacyEqualizerMigration]) and removes them there.
 */
@Singleton
class EqualizerStore internal constructor(
    private val store: DataStore<Preferences>,
    private val legacySettings: DataStore<Preferences>?,
    private val enabledHint: SharedPreferences?,
) : EqualizerStateStore {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        settings: DataStore<Preferences>,
    ) : this(
        store = context.equalizerDataStore,
        legacySettings = settings,
        enabledHint = context.getSharedPreferences(HINT_PREFS, Context.MODE_PRIVATE),
    )

    override suspend fun load(): EqualizerState {
        val raw = try {
            store.data.first()[STATE]
        } catch (e: IOException) {
            // Unreadable right now: run on defaults and leave the file alone.
            return EqualizerState()
        }
        decode(raw)?.let { saved ->
            writeHint(saved.enabled)
            return saved
        }
        val migrated = try {
            legacySettings?.let { LegacyEqualizerMigration.migrate(it.data.first()) } ?: EqualizerState()
        } catch (e: IOException) {
            EqualizerState()
        }
        try {
            // Saved even when it is all defaults: a filled store is what stops a second migration.
            save(migrated)
            legacySettings?.edit { LegacyEqualizerMigration.clear(it) }
        } catch (e: IOException) {
            // Not saved, so the next start migrates again.
        }
        return migrated
    }

    override suspend fun save(state: EqualizerState) {
        store.edit { it[STATE] = encode(state) }
        writeHint(state.enabled)
    }

    private fun writeHint(enabled: Boolean) {
        val prefs = enabledHint ?: return
        if (prefs.getBoolean(HINT_ENABLED, false) != enabled) {
            prefs.edit().putBoolean(HINT_ENABLED, enabled).apply()
        }
    }

    companion object {
        const val STORE_NAME = "lmusic_equalizer"
        const val STATE_KEY = "state"
        private const val HINT_PREFS = "lmusic_equalizer_hint"
        private const val HINT_ENABLED = "enabled"
        private val STATE = stringPreferencesKey(STATE_KEY)
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun encode(state: EqualizerState): String = json.encodeToString(EqualizerState.serializer(), state)

        /** Null when [raw] is empty or is not an equalizer state. */
        fun decode(raw: String?): EqualizerState? {
            if (raw.isNullOrBlank()) return null
            return runCatching { json.decodeFromString(EqualizerState.serializer(), raw) }.getOrNull()
        }

        /**
         * Whether the equalizer was on the last time the state was saved. A synchronous copy of
         * `state.enabled`: the player engine builds its players before the DataStore has loaded
         * and needs to know which audio pipeline to build.
         */
        fun readEnabledHint(context: Context): Boolean =
            runCatching {
                context.getSharedPreferences(HINT_PREFS, Context.MODE_PRIVATE).getBoolean(HINT_ENABLED, false)
            }.getOrDefault(false)
    }
}

/** For backup/restore (data/backup/module/EqualizerModuleHandler.kt). */
internal val Context.backupEqualizerDataStore: DataStore<Preferences> get() = equalizerDataStore
