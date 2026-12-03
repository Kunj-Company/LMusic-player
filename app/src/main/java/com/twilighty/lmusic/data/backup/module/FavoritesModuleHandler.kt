package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.database.FavoritesDao
import com.twilighty.lmusic.data.database.FavoritesEntity
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FavoritesModuleHandler @Inject constructor(
    private val favoritesDao: FavoritesDao,
    @BackupGson private val gson: Gson,
    private val remapper: RestoreSongIdRemapper = RestoreSongIdRemapper()
) : BackupModuleHandler {

    override val section = BackupSection.FAVORITES

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(favoritesDao.getAllFavoritesOnce())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        favoritesDao.getAllFavoritesOnce().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = restoreEntries(payload, remap = true)

    // A rollback snapshot already holds this device's ids.
    override suspend fun rollback(snapshot: String) = restoreEntries(snapshot, remap = false)

    private suspend fun restoreEntries(payload: String, remap: Boolean) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, FavoritesEntity::class.java).type
        val parsed: List<FavoritesEntity> = gson.fromJson<List<FavoritesEntity>>(payload, type).orEmpty()
        val favorites = if (!remap) parsed else parsed.mapNotNull { favorite ->
            remapper.resolve(favorite.songId.toString())?.toLongOrNull()?.let { favorite.copy(songId = it) }
        }.distinctBy { it.songId }
        favoritesDao.replaceAll(favorites)
    }
}
