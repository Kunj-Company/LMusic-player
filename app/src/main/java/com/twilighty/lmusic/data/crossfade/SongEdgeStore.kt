package com.twilighty.lmusic.data.crossfade

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/** Identifies one version of a song's file: an edited file gets a new key and is analysed again. */
data class EdgeKey(val songId: String, val fileSize: Long, val lastModified: Long)

/**
 * What the app has learned about one song. [intro] and [outro] are both null when the file
 * could not be analysed ("unknown"): such a song keeps the fixed crossfade.
 */
@Serializable
data class SongEdgeRecord(
    val id: String,
    val size: Long,
    val modified: Long,
    val intro: IntroEdge? = null,
    val outro: OutroEdge? = null,
    /** Times the listener went straight back to this song after a smart transition out of it. */
    val goBacks: Int = 0,
    /** Shortens this song's overlap ([CrossfadePlanner.Input.overlapScale]). */
    val overlapScale: Float = 1f,
    val version: Int = ANALYSIS_VERSION,
) {
    val key: EdgeKey get() = EdgeKey(id, size, modified)

    fun matches(key: EdgeKey): Boolean =
        id == key.songId && size == key.fileSize && modified == key.lastModified && version == ANALYSIS_VERSION

    companion object {
        /** Raise when [EdgeAnalyzer] changes what it measures: older records are then redone. */
        const val ANALYSIS_VERSION = 1
    }
}

/** The small feedback loop: going back after a transition makes that song's overlap shorter. */
object EdgeFeedback {
    /** Every this many times, the overlap shrinks one step. */
    const val GO_BACKS_PER_STEP = 2
    const val STEP = 0.7f

    fun afterGoingBack(record: SongEdgeRecord): SongEdgeRecord {
        val goBacks = record.goBacks + 1
        val scale = if (goBacks % GO_BACKS_PER_STEP == 0) {
            (record.overlapScale * STEP).coerceAtLeast(CrossfadePlanner.MIN_OVERLAP_SCALE)
        } else {
            record.overlapScale
        }
        return record.copy(goBacks = goBacks, overlapScale = scale)
    }
}

/**
 * Remembers [SongEdgeRecord]s in one small file: a JSON object per line, appended as songs are
 * learned (a later line for the same song wins), rewritten compactly when it has grown stale.
 * Blocking file access: call off the main thread.
 */
class SongEdgeStore(
    private val file: File,
    private val maxEntries: Int = 20_000,
) {
    private val lock = Any()
    private val records = LinkedHashMap<String, SongEdgeRecord>()
    private var loaded = false
    private var linesOnDisk = 0

    /** The record for exactly this version of the file, or null. */
    fun get(key: EdgeKey): SongEdgeRecord? = synchronized(lock) {
        load()
        records[key.songId]?.takeIf { it.matches(key) }
    }

    fun put(record: SongEdgeRecord) = synchronized(lock) {
        load()
        store(record)
    }

    /** Changes the stored record for [key], if there is one. */
    fun update(key: EdgeKey, change: (SongEdgeRecord) -> SongEdgeRecord): SongEdgeRecord? = synchronized(lock) {
        load()
        val current = records[key.songId]?.takeIf { it.matches(key) } ?: return@synchronized null
        change(current).also { store(it) }
    }

    fun size(): Int = synchronized(lock) {
        load()
        records.size
    }

    private fun store(record: SongEdgeRecord) {
        // Re-insert so the map stays ordered oldest-first.
        records.remove(record.id)
        records[record.id] = record
        if (records.size > maxEntries || linesOnDisk >= records.size * 2 + 64) {
            compact()
        } else {
            runCatching {
                file.parentFile?.mkdirs()
                FileOutputStream(file, true).use { it.write((json.encodeToString(SongEdgeRecord.serializer(), record) + "\n").toByteArray()) }
                linesOnDisk++
            }
        }
    }

    private fun load() {
        if (loaded) return
        loaded = true
        if (!file.exists()) return
        runCatching {
            file.forEachLine { line ->
                if (line.isBlank()) return@forEachLine
                linesOnDisk++
                // A torn or foreign line is skipped; the song is simply analysed again.
                val record = runCatching { json.decodeFromString(SongEdgeRecord.serializer(), line) }.getOrNull()
                    ?: return@forEachLine
                records.remove(record.id)
                records[record.id] = record
            }
        }
    }

    private fun compact() {
        while (records.size > maxEntries) {
            val oldest = records.keys.iterator()
            oldest.next()
            oldest.remove()
        }
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.bufferedWriter().use { out ->
                for (record in records.values) {
                    out.write(json.encodeToString(SongEdgeRecord.serializer(), record))
                    out.write("\n")
                }
            }
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
            linesOnDisk = records.size
        }
    }

    private companion object {
        // Defaults are written out: a record must keep the analysis version it was made with.
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
