package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.database.EngagementDao
import com.twilighty.lmusic.data.database.SongEngagementEntity
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EngagementStatsModuleHandler @Inject constructor(
    private val engagementDao: EngagementDao,
    @BackupGson private val gson: Gson,
    private val remapper: RestoreSongIdRemapper = RestoreSongIdRemapper()
) : BackupModuleHandler {

    override val section = BackupSection.ENGAGEMENT_STATS

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(engagementDao.getAllEngagements())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        engagementDao.getAllEngagements().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = restoreEntries(payload, remap = true)

    // A rollback snapshot already holds this device's ids.
    override suspend fun rollback(snapshot: String) = restoreEntries(snapshot, remap = false)

    private suspend fun restoreEntries(payload: String, remap: Boolean) = withContext(Dispatchers.IO) {
        val parsed = JsonParser.parseString(payload)
        require(parsed.isJsonArray) { "Engagement stats payload must be a JSON array." }

        val sourceEntries = parsed.asJsonArray.size()
        val parsedStats = parseEntries(parsed.asJsonArray)
        val stats = if (remap) remapEntries(parsedStats) else parsedStats
        if (sourceEntries > 0 && parsedStats.isEmpty()) {
            throw IllegalArgumentException("Engagement stats backup does not contain any valid entries.")
        }
        engagementDao.replaceAll(stats)
    }

    /** Moves entries to this device's song ids; entries whose song became another song are dropped. */
    private fun remapEntries(entries: List<SongEngagementEntity>): List<SongEngagementEntity> {
        val merged = linkedMapOf<String, SongEngagementEntity>()
        entries.forEach { entry ->
            val id = remapper.resolve(entry.songId) ?: return@forEach
            merged.merge(id, entry.copy(songId = id), ::mergeEntries)
        }
        return merged.values.toList()
    }

    private fun parseEntries(array: com.google.gson.JsonArray): List<SongEngagementEntity> {
        val merged = linkedMapOf<String, SongEngagementEntity>()
        array.forEach { element ->
            val entry = parseEntry(element) ?: return@forEach
            merged.merge(entry.songId, entry, ::mergeEntries)
        }
        return merged.values.toList()
    }

    private fun parseEntry(element: JsonElement): SongEngagementEntity? {
        if (!element.isJsonObject) return null

        val obj = element.asJsonObject
        val songId = readString(obj, "songId", "song_id")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        return SongEngagementEntity(
            songId = songId,
            playCount = (readInt(obj, "playCount", "play_count", "score", "plays") ?: 0).coerceAtLeast(0),
            totalPlayDurationMs = (
                readLong(
                    obj,
                    "totalPlayDurationMs",
                    "total_play_duration_ms",
                    "totalDuration",
                    "total_duration",
                    "durationMs",
                    "duration_ms"
                ) ?: 0L
            ).coerceAtLeast(0L),
            lastPlayedTimestamp = (
                readLong(
                    obj,
                    "lastPlayedTimestamp",
                    "last_played_timestamp",
                    "lastPlayedAt",
                    "last_played_at",
                    "timestamp"
                ) ?: 0L
            ).coerceAtLeast(0L)
        )
    }

    private fun mergeEntries(
        existing: SongEngagementEntity,
        incoming: SongEngagementEntity
    ): SongEngagementEntity {
        return SongEngagementEntity(
            songId = existing.songId,
            playCount = maxOf(existing.playCount, incoming.playCount),
            totalPlayDurationMs = maxOf(existing.totalPlayDurationMs, incoming.totalPlayDurationMs),
            lastPlayedTimestamp = maxOf(existing.lastPlayedTimestamp, incoming.lastPlayedTimestamp)
        )
    }

    private fun readString(obj: JsonObject, vararg keys: String): String? {
        return keys.asSequence()
            .mapNotNull { key ->
                obj.get(key)
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
            }
            .firstOrNull()
    }

    private fun readInt(obj: JsonObject, vararg keys: String): Int? {
        return keys.asSequence()
            .mapNotNull { key -> readLongValue(obj.get(key))?.toInt() }
            .firstOrNull()
    }

    private fun readLong(obj: JsonObject, vararg keys: String): Long? {
        return keys.asSequence()
            .mapNotNull { key -> readLongValue(obj.get(key)) }
            .firstOrNull()
    }

    private fun readLongValue(element: JsonElement?): Long? {
        val primitive = element?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: return null
        return when {
            primitive.isNumber -> primitive.asNumber.toLong()
            primitive.isString -> primitive.asString.toLongOrNull()
            else -> null
        }
    }
}
