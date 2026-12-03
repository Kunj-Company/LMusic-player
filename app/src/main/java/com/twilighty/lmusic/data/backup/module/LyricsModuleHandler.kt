package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.database.LyricsDao
import com.twilighty.lmusic.data.database.LyricsEntity
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LyricsModuleHandler @Inject constructor(
    private val lyricsDao: LyricsDao,
    @BackupGson private val gson: Gson,
    private val remapper: RestoreSongIdRemapper = RestoreSongIdRemapper()
) : BackupModuleHandler {

    override val section = BackupSection.LYRICS

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(lyricsDao.getAll())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        lyricsDao.getAll().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = restoreEntries(payload, remap = true)

    // A rollback snapshot already holds this device's ids.
    override suspend fun rollback(snapshot: String) = restoreEntries(snapshot, remap = false)

    private suspend fun restoreEntries(payload: String, remap: Boolean) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, LyricsEntity::class.java).type
        val parsed: List<LyricsEntity> = gson.fromJson<List<LyricsEntity>>(payload, type).orEmpty()
        val lyrics = if (!remap) parsed else parsed.mapNotNull { entry ->
            remapper.resolve(entry.songId.toString())?.toLongOrNull()?.let { entry.copy(songId = it) }
        }.distinctBy { it.songId }
        lyricsDao.replaceAll(lyrics)
    }
}
