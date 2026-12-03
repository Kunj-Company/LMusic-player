package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.stats.PlaybackStatsRepository
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Early skips (`filesDir/skip_history.json`), used for the skip-rate insight and Taste. */
@Singleton
class SkipHistoryModuleHandler @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    @BackupGson private val gson: Gson,
    private val remapper: RestoreSongIdRemapper = RestoreSongIdRemapper()
) : BackupModuleHandler {

    override val section = BackupSection.SKIP_HISTORY

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(playbackStatsRepository.loadSkipEvents())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        playbackStatsRepository.loadSkipEvents().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = restoreEntries(payload, remap = true)

    // A rollback snapshot already holds this device's ids.
    override suspend fun rollback(snapshot: String) = restoreEntries(snapshot, remap = false)

    private suspend fun restoreEntries(payload: String, remap: Boolean) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, PlaybackStatsRepository.SkipEvent::class.java).type
        val parsed: List<PlaybackStatsRepository.SkipEvent?> =
            gson.fromJson<List<PlaybackStatsRepository.SkipEvent?>>(payload, type).orEmpty()
        val skips = parsed.mapNotNull { skip ->
            // Gson can leave a missing songId null despite the Kotlin type.
            @Suppress("SENSELESS_COMPARISON")
            if (skip == null || skip.songId == null) return@mapNotNull null
            val songId = (if (remap) remapper.resolve(skip.songId) else skip.songId) ?: return@mapNotNull null
            skip.copy(songId = songId)
        }
        playbackStatsRepository.importSkipsFromBackup(skips)
    }
}
