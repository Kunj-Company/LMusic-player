package com.twilighty.lmusic.data.crossfade

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.smartCrossfadeDataStore: DataStore<Preferences> by preferencesDataStore(name = "lmusic_smart_crossfade")

/** The Smart crossfade switch. It only has an effect while crossfade itself is on. */
@Singleton
class SmartCrossfadePreferences @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** On by default. A read error counts as "on" rather than breaking playback scheduling. */
    val enabled: Flow<Boolean> = context.smartCrossfadeDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it[ENABLED] ?: true }
        .distinctUntilChanged()

    suspend fun setEnabled(value: Boolean) {
        context.smartCrossfadeDataStore.edit { it[ENABLED] = value }
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
    }
}

/** For backup/restore (data/backup/module/FeatureDataStores.kt). */
internal val Context.backupSmartCrossfadeDataStore: DataStore<Preferences> get() = smartCrossfadeDataStore
