package com.twilighty.lmusic.data.lyrics

import kotlinx.coroutines.CancellationException

/**
 * The song lyrics are wanted for. A streamed song has one of the service ids set; a library song
 * (a file on the phone or in a cloud library) has neither and usually a real [album] from its tags.
 */
data class LyricsQuery(
    val title: String,
    val artist: String,
    /** 0 when the length is not known. */
    val durationMs: Long,
    val youTubeVideoId: String? = null,
    val jioSaavnId: String? = null,
    /** The album from the file's tags, or null when there is none worth asking with. */
    val album: String? = null,
)

/**
 * What one source found.
 *
 * @property syncedLrc timed lyrics as LRC text (`[mm:ss.xx]line`), or null.
 * @property plain untimed lyrics, or null.
 */
data class LyricsSourceResult(
    val syncedLrc: String?,
    val plain: String?,
    val source: String,
) {
    val hasSynced: Boolean get() = !syncedLrc.isNullOrBlank()
    val hasPlain: Boolean get() = !plain.isNullOrBlank()
}

/**
 * One place timed lyrics can come from. Sources are tried in order and each one stands alone: a
 * source that throws is skipped and the next one still runs.
 */
interface SyncedLyricsSource {
    val name: String

    /** False when this source has nothing to offer for the song (a YouTube source and a JioSaavn song). */
    fun handles(query: LyricsQuery): Boolean = true

    /** The lyrics, or null when the source has none. Throws when it could not be reached. */
    suspend fun find(query: LyricsQuery): LyricsSourceResult?
}

/**
 * @property result the timed lyrics found first, else the first plain ones, else null.
 * @property failed sources that threw, so "nothing found" can be told from "could not ask".
 */
data class LyricsSearchOutcome(
    val result: LyricsSourceResult?,
    val failed: List<String>,
    val asked: List<String>,
)

/** Asks each source in turn and stops at the first one that has timed lyrics. */
class SyncedLyricsFinder(private val sources: List<SyncedLyricsSource>) {

    suspend fun find(query: LyricsQuery, onFailure: (source: String, error: Throwable) -> Unit = { _, _ -> }): LyricsSearchOutcome {
        var plain: LyricsSourceResult? = null
        val failed = mutableListOf<String>()
        val asked = mutableListOf<String>()
        for (source in sources) {
            if (!source.handles(query)) continue
            asked += source.name
            val found = try {
                source.find(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failed += source.name
                onFailure(source.name, error)
                null
            }
            if (found == null) continue
            if (found.hasSynced) return LyricsSearchOutcome(found, failed, asked)
            if (plain == null && found.hasPlain) plain = found
        }
        return LyricsSearchOutcome(plain, failed, asked)
    }
}
