package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.backup.model.PlaybackHistoryBackupEntry
import com.twilighty.lmusic.data.stats.PlaybackStatsRepository
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackHistoryModuleHandler @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    @BackupGson private val gson: Gson,
    private val remapper: RestoreSongIdRemapper = RestoreSongIdRemapper()
) : BackupModuleHandler {

    override val section = BackupSection.PLAYBACK_HISTORY

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        val entries = playbackStatsRepository.exportEventsForBackup().map { event ->
            PlaybackHistoryBackupEntry(
                songId = event.songId,
                timestamp = event.timestamp,
                durationMs = event.durationMs,
                startTimestamp = event.startTimestamp,
                endTimestamp = event.endTimestamp
            )
        }
        gson.toJson(entries)
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        playbackStatsRepository.exportEventsForBackup().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = restoreEntries(payload, remap = true)

    // A rollback snapshot already holds this device's ids.
    override suspend fun rollback(snapshot: String) = restoreEntries(snapshot, remap = false)

    private suspend fun restoreEntries(payload: String, remap: Boolean) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, PlaybackHistoryBackupEntry::class.java).type
        val entries: List<PlaybackHistoryBackupEntry> =
            gson.fromJson<List<PlaybackHistoryBackupEntry>>(payload, type).orEmpty()
        playbackStatsRepository.importEventsFromBackup(
            events = entries.mapNotNull { entry ->
                val songId = (if (remap) remapper.resolve(entry.songId) else entry.songId) ?: return@mapNotNull null
                PlaybackStatsRepository.PlaybackEvent(
                    songId = songId,
                    timestamp = entry.timestamp,
                    durationMs = entry.durationMs,
                    startTimestamp = entry.startTimestamp,
                    endTimestamp = entry.endTimestamp
                )
            },
            clearExisting = true
        )
    }
}
