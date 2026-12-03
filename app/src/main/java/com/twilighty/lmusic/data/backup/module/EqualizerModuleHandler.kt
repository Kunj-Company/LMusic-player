package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.data.dsp.EqualizerState
import com.twilighty.lmusic.data.equalizer.EqualizerController
import com.twilighty.lmusic.data.equalizer.EqualizerStore
import com.twilighty.lmusic.data.equalizer.LegacyEqualizerMigration
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backs up the whole equalizer state (profiles, per-output profiles, your presets) as one
 * [StoreBackupEntry] holding the state JSON of the `lmusic_equalizer` store.
 *
 * It goes through [EqualizerController] rather than the DataStore, so a backup includes edits that
 * are not saved yet and a restore takes effect at once.
 */
@Singleton
class EqualizerModuleHandler @Inject constructor(
    private val controller: EqualizerController,
    @BackupGson private val gson: Gson
) : BackupModuleHandler {

    override val section = BackupSection.EQUALIZER

    override suspend fun export(): String {
        val state = currentState()
        val entry = StoreBackupEntry(
            store = EqualizerStore.STORE_NAME,
            key = EqualizerStore.STATE_KEY,
            type = "string",
            stringValue = EqualizerStore.encode(state)
        )
        return gson.toJson(listOf(entry))
    }

    /** The default profile plus each output profile and each of your presets. */
    override suspend fun countEntries(): Int {
        val state = currentState()
        return 1 + state.routeProfiles.size + state.userPresets.size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) {
        val payloadContent = parse(payload)
        val state = payloadContent.state
        withContext(Dispatchers.Main) {
            controller.awaitLoaded()
            if (state != null) {
                controller.replaceState(state)
            } else {
                // A backup from the old equalizer: only its saved presets carry over.
                val existing = controller.state.value.userPresets.map { it.name.lowercase() }.toSet()
                payloadContent.legacyPresets
                    .filter { it.name.lowercase() !in existing }
                    .forEach { controller.addUserPreset(it) }
            }
        }
    }

    override suspend fun rollback(snapshot: String) {
        val state = parse(snapshot).state ?: return
        withContext(Dispatchers.Main) {
            controller.awaitLoaded()
            controller.replaceState(state)
        }
    }

    private suspend fun currentState(): EqualizerState = withContext(Dispatchers.Main) {
        controller.awaitLoaded()
        controller.state.value
    }

    private class Payload(val state: EqualizerState?, val legacyPresets: List<EqPreset>)

    /** Reads either format. Anything unreadable is ignored instead of failing the whole restore. */
    private fun parse(payload: String): Payload {
        var state: EqualizerState? = null
        var legacyPresets: List<EqPreset> = emptyList()
        runCatching {
            val root = JsonParser.parseString(payload)
            if (!root.isJsonArray) return@runCatching
            for (element in root.asJsonArray) {
                if (!element.isJsonObject) continue
                val entry = element.asJsonObject
                val key = entry.get("key")?.takeIf { it.isJsonPrimitive }?.asString
                val value = entry.get("stringValue")?.takeIf { it.isJsonPrimitive }?.asString
                val store = entry.get("store")?.takeIf { it.isJsonPrimitive }?.asString
                when {
                    store == EqualizerStore.STORE_NAME && key == EqualizerStore.STATE_KEY ->
                        state = EqualizerStore.decode(value)
                    store == null && key == LegacyEqualizerMigration.KEY_CUSTOM_PRESETS ->
                        legacyPresets = LegacyEqualizerMigration.userPresets(value)
                }
            }
        }
        return Payload(state, legacyPresets)
    }

    companion object {
        /**
         * The old equalizer's keys in the shared settings store that this section used to own.
         * They stay out of the global settings backup; [LegacyEqualizerMigration] removes them.
         */
        val EQUALIZER_KEYS = setOf(
            "custom_presets_json",
            "pinned_presets_json"
        )
    }
}
