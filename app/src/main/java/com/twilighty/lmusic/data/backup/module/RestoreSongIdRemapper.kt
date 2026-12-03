package com.twilighty.lmusic.data.backup.module

import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a backup knows about a local song, so stats and favorites can follow the song when its
 * MediaStore id differs on the restoring device (new phone, wiped MediaStore, rescanned library).
 */
data class BackupSongKey(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val path: String = ""
)

/** A local song in the current library, reduced to what matching needs. */
data class CurrentSongKey(val id: String, val key: BackupSongKey)

/**
 * Song id translation for one restore run. The SONG_LIBRARY section sets it before the other
 * sections are restored (see RestoreExecutor's order); it is cleared when the run ends.
 *
 * [resolve] returns the id to use on this device: the backup id itself when nothing is known
 * about it (old backups, songs not in the library yet), another id when the song was found under a
 * different id, or null when the backup id now belongs to a different song (the entry is dropped
 * rather than credited to the wrong song).
 */
@Singleton
class RestoreSongIdRemapper @Inject constructor() {
    @Volatile
    private var mapping: Map<String, String?> = emptyMap()

    fun set(mapping: Map<String, String?>) {
        this.mapping = mapping
    }

    fun clear() {
        mapping = emptyMap()
    }

    fun resolve(songId: String): String? {
        val current = mapping
        return if (songId in current) current[songId] else songId
    }
}

/** Pure matching of backup song keys against the current local library. */
object SongKeyMatcher {
    private const val DURATION_TOLERANCE_MS = 2_000L

    /**
     * Returns only the ids that need changing (backup id → current id, or null to drop).
     * An empty library gives an empty map, so a restore made before the first scan keeps the
     * backup ids (right for a reinstall on the same phone, where MediaStore ids are unchanged).
     */
    fun buildRemap(backupKeys: Map<String, BackupSongKey>, library: List<CurrentSongKey>): Map<String, String?> {
        if (backupKeys.isEmpty() || library.isEmpty()) return emptyMap()

        val byId = library.associateBy { it.id }
        val byPath = library.filter { it.key.path.isNotBlank() }.groupBy { it.key.path }
        val byTitleArtist = library.groupBy { matchKey(it.key) }

        val result = HashMap<String, String?>()
        backupKeys.forEach { (backupId, key) ->
            val direct = byId[backupId]
            if (direct != null && sameSong(key, direct.key)) return@forEach

            val match = findMatch(key, byPath, byTitleArtist)
            when {
                match != null && match != backupId -> result[backupId] = match
                match == null && direct != null -> result[backupId] = null // id taken by another song
                // Not in this library (yet): keep the backup id.
            }
        }
        return result
    }

    private fun findMatch(
        key: BackupSongKey,
        byPath: Map<String, List<CurrentSongKey>>,
        byTitleArtist: Map<String, List<CurrentSongKey>>
    ): String? {
        if (key.path.isNotBlank()) {
            byPath[key.path]?.singleOrNull()?.let { candidate ->
                if (normalize(candidate.key.title) == normalize(key.title)) return candidate.id
            }
        }
        if (key.title.isBlank()) return null
        val candidates = byTitleArtist[matchKey(key)] ?: return null
        candidates.singleOrNull()?.let { return it.id }

        val sameAlbum = candidates.filter { normalize(it.key.album) == normalize(key.album) }
        sameAlbum.singleOrNull()?.let { return it.id }

        val pool = sameAlbum.ifEmpty { candidates }
        return pool.filter { kotlin.math.abs(it.key.durationMs - key.durationMs) <= DURATION_TOLERANCE_MS }
            .singleOrNull()?.id
    }

    private fun sameSong(a: BackupSongKey, b: BackupSongKey): Boolean =
        normalize(a.title) == normalize(b.title) && normalize(a.artist) == normalize(b.artist)

    private fun matchKey(key: BackupSongKey): String = "${normalize(key.title)}|${normalize(key.artist)}"

    private fun normalize(text: String?): String = text.orEmpty().trim().lowercase()
}
