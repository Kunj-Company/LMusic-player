package com.twilighty.lmusic.data.lyrics

import com.twilighty.lmusic.data.network.lyrics.LrcLibApiService
import com.twilighty.lmusic.data.network.lyrics.LrcLibResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException
import kotlin.math.roundToInt

/** One request to LRCLIB. */
sealed interface LrcLibStep {
    /**
     * `/api/get`: the exact record for a title, artist and length (LRCLIB allows ±2 s), and for
     * the [album] too when one is given.
     */
    data class Get(
        val title: String,
        val artist: String,
        val durationSeconds: Int,
        val album: String? = null,
    ) : LrcLibStep

    /** `/api/search` by track name, with the artist when one is known. */
    data class Search(val title: String, val artist: String?) : LrcLibStep
}

/**
 * LRCLIB for one song: the exact record first (with the album for a tagged file, then without),
 * then a search by title and artist, then by title alone. Requests run one at a time with a short pause, as LRCLIB asks, and stop as soon as
 * a result with timed lyrics is accepted by [LyricsCandidateRanker].
 */
class LrcLibLyricsSource(
    private val api: LrcLibApiService,
    private val pauseBetweenRequestsMs: Long = 200L,
) : SyncedLyricsSource {

    override val name: String = NAME

    override suspend fun find(query: LyricsQuery): LyricsSourceResult? {
        val names = StreamedSongNormalizer.normalize(query.title, query.artist)
        val wanted = LyricsWanted(names, query.durationMs / 1000.0)
        val pool = LinkedHashMap<Int, LrcLibResponse>()
        var answered = 0
        var lastError: Exception? = null

        for ((index, step) in plan(names, wanted.durationSeconds, query).withIndex()) {
            if (index > 0 && pauseBetweenRequestsMs > 0) delay(pauseBetweenRequestsMs)
            try {
                request(step).forEach { record -> pool.putIfAbsent(record.id, record) }
                answered++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: HttpException) {
                lastError = error
                // Told to slow down: stop asking instead of making it worse.
                if (error.code() == 429) break
            } catch (error: Exception) {
                lastError = error
            }
            if (best(wanted, pool.values.toList())?.offer?.hasSynced == true) break
        }

        val chosen = best(wanted, pool.values.toList())
        if (chosen == null) {
            // Not one request got through: report it, so "LRCLIB has nothing" is not remembered.
            if (answered == 0 && lastError != null) throw IOException("LRCLIB could not be reached", lastError)
            return null
        }
        return LyricsSourceResult(
            syncedLrc = chosen.item.syncedLyrics?.takeIf { it.isNotBlank() },
            plain = chosen.item.plainLyrics?.takeIf { it.isNotBlank() },
            source = NAME,
        )
    }

    private suspend fun request(step: LrcLibStep): List<LrcLibResponse> = when (step) {
        is LrcLibStep.Get -> try {
            listOfNotNull(
                if (step.album != null) {
                    api.getLyrics(step.title, step.artist, step.album, step.durationSeconds)
                } else {
                    api.getLyricsByTrack(step.title, step.artist, step.durationSeconds)
                }
            )
        } catch (error: HttpException) {
            // 404 is LRCLIB's "no such record".
            if (error.code() == 404) emptyList() else throw error
        }
        is LrcLibStep.Search ->
            api.searchLyrics(trackName = step.title, artistName = step.artist)?.toList().orEmpty()
    }

    companion object {
        const val NAME = "lrclib"
        private const val MAX_REQUESTS = 7

        /**
         * The requests to make for a song, in order. With a [tagged] query that has an album, the
         * file's own title, artist and album are asked for first, exactly as tagged.
         */
        fun plan(names: StreamedSongNames, durationSeconds: Double, tagged: LyricsQuery? = null): List<LrcLibStep> {
            val named = names.candidates.filter { it.artist.isNotBlank() }
            val steps = LinkedHashSet<LrcLibStep>()
            val album = tagged?.album?.trim()?.takeIf { isRealAlbum(it) }
            if (durationSeconds > 0.0 && tagged != null && album != null &&
                tagged.title.isNotBlank() && StreamedSongNormalizer.cleanArtist(tagged.artist).isNotBlank()
            ) {
                steps += LrcLibStep.Get(tagged.title.trim(), tagged.artist.trim(), durationSeconds.roundToInt(), album)
            }
            if (durationSeconds > 0.0) {
                named.take(2).forEach { steps += LrcLibStep.Get(it.title, it.artist, durationSeconds.roundToInt()) }
            }
            named.take(3).forEach { steps += LrcLibStep.Search(it.title, it.artist) }
            names.candidates.map { it.title }.distinct().take(2).forEach { steps += LrcLibStep.Search(it, null) }
            return steps.take(MAX_REQUESTS)
        }

        /** The record to use from everything LRCLIB returned, or null when none belongs to the song. */
        fun best(wanted: LyricsWanted, records: List<LrcLibResponse>): RankedOffer<LrcLibResponse>? =
            LyricsCandidateRanker.rank(wanted, records, ::offer).firstOrNull()

        // Gson fills these fields by reflection, so a record can carry nulls its Kotlin types deny.
        private fun offer(record: LrcLibResponse): LyricsOffer = LyricsOffer(
            title = text(record.name),
            artist = text(record.artistName),
            durationSeconds = record.duration,
            hasSynced = !record.syncedLyrics.isNullOrBlank(),
            hasPlain = !record.plainLyrics.isNullOrBlank(),
        )

        private fun text(value: String?): String = value ?: ""

        /** False for the placeholders players and MediaStore use when a file has no album tag. */
        private fun isRealAlbum(album: String): Boolean =
            StreamedSongNormalizer.matchKey(album) !in PLACEHOLDER_ALBUMS

        private val PLACEHOLDER_ALBUMS = setOf(
            "", "unknown", "unknown album", "music", "download", "downloads",
            "youtube music", "jiosaavn", "whatsapp audio", "telegram",
        )
    }
}
