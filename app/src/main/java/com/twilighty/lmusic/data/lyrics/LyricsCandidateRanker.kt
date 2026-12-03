package com.twilighty.lmusic.data.lyrics

import kotlin.math.abs
import kotlin.math.ceil

/** The song lyrics are wanted for. [durationSeconds] is 0 when the length is not known. */
data class LyricsWanted(
    val names: StreamedSongNames,
    val durationSeconds: Double,
)

/** One result a lyrics service offers. [durationSeconds] is 0 when the service gives none. */
data class LyricsOffer(
    val title: String,
    val artist: String,
    val durationSeconds: Double,
    val hasSynced: Boolean,
    val hasPlain: Boolean,
)

/**
 * An accepted result.
 *
 * @property similarity 0..1, how well title and artist agree with the wanted song.
 * @property durationDiff seconds between the two lengths, or null when one is unknown.
 */
data class RankedOffer<T>(
    val item: T,
    val offer: LyricsOffer,
    val similarity: Double,
    val durationDiff: Double?,
)

/**
 * Picks the lyrics result that belongs to a streamed song.
 *
 * Order: timed lyrics before plain ones, then the closest length, then the most similar title and
 * artist. A result is dropped when its length is far off (a different song or version), when it
 * is a different recording (remix, live, slowed…), or when the names do not agree.
 */
object LyricsCandidateRanker {

    /** Lengths this close count as the same recording, so similarity decides between them. */
    const val SAME_LENGTH_SECONDS = 2.0

    fun <T> rank(wanted: LyricsWanted, items: List<T>, describe: (T) -> LyricsOffer): List<RankedOffer<T>> =
        items.mapNotNull { item ->
            val offer = describe(item)
            val match = match(wanted, offer) ?: return@mapNotNull null
            RankedOffer(item, offer, match.similarity, match.durationDiff)
        }.sortedWith(
            compareByDescending<RankedOffer<T>> { it.offer.hasSynced }
                .thenBy { lengthBucket(it.durationDiff) }
                .thenByDescending { it.similarity }
                .thenBy { it.durationDiff ?: 0.0 },
        )

    /** The largest length difference accepted, in seconds. Timed lyrics need the tighter fit. */
    fun durationToleranceSeconds(wantedSeconds: Double, synced: Boolean): Double =
        if (synced) (wantedSeconds * 0.02).coerceIn(5.0, 8.0) else (wantedSeconds * 0.04).coerceIn(8.0, 15.0)

    internal class Match(val similarity: Double, val durationDiff: Double?)

    internal fun match(wanted: LyricsWanted, offer: LyricsOffer): Match? {
        if (!offer.hasSynced && !offer.hasPlain) return null

        val durationDiff = if (wanted.durationSeconds > 0.0 && offer.durationSeconds > 0.0) {
            abs(wanted.durationSeconds - offer.durationSeconds)
        } else {
            null
        }
        if (durationDiff != null &&
            durationDiff > durationToleranceSeconds(wanted.durationSeconds, offer.hasSynced)
        ) {
            return null
        }

        val offerTags = StreamedSongNormalizer.hardVersionTags(offer.title)
        val title = wanted.names.candidates
            .filter { StreamedSongNormalizer.hardVersionTags(it.title) == offerTags }
            .mapNotNull { titleSimilarity(it.title, offer.title) }
            .maxOrNull() ?: return null
        val artist = artistSimilarity(wanted.names.artists, offer.artist)

        val accepted = when {
            // No artist in common: only an exact title of the same length is trusted.
            artist == 0.0 -> title == 1.0 && durationDiff != null && durationDiff <= SAME_LENGTH_SECONDS
            // No length to check against: the names have to carry the match alone.
            durationDiff == null -> title >= 0.9 && artist >= 0.7
            else -> true
        }
        if (!accepted) return null
        return Match(similarity = title * 0.6 + artist * 0.4, durationDiff = durationDiff)
    }

    /** 1.0 same title, 0.9 same once brackets are ignored, lower for partial matches, null for none. */
    internal fun titleSimilarity(wantedTitle: String, offerTitle: String): Double? {
        val wanted = StreamedSongNormalizer.matchKey(StreamedSongNormalizer.baseTitle(wantedTitle))
        val offer = StreamedSongNormalizer.matchKey(StreamedSongNormalizer.baseTitle(offerTitle))
        if (wanted.isBlank() || offer.isBlank()) return null
        if (wanted == offer) return 1.0

        val wantedBare = StreamedSongNormalizer.matchKey(StreamedSongNormalizer.baseTitle(wantedTitle, dropAllBrackets = true))
        val offerBare = StreamedSongNormalizer.matchKey(StreamedSongNormalizer.baseTitle(offerTitle, dropAllBrackets = true))
        if (wantedBare.isNotBlank() && wantedBare == offerBare) return 0.9

        val wantedTokens = wanted.split(' ')
        val offerTokens = offer.split(' ')
        val shorter = if (wantedTokens.size <= offerTokens.size) wanted else offer
        val longer = if (shorter === wanted) offer else wanted
        // "Tum Hi Ho" inside "Tum Hi Ho Aashiqui 2". One word is too little: "Stay" is not "Stay With Me".
        if (shorter.contains(' ') && longer.startsWith("$shorter ")) return 0.75

        val shared = wantedTokens.toSet().intersect(offerTokens.toSet()).size.toDouble()
        val wantedCoverage = shared / wantedTokens.toSet().size
        val offerCoverage = shared / offerTokens.toSet().size
        return if (wantedTokens.size > 1 && wantedCoverage >= 0.85 && offerCoverage >= 0.7) 0.6 else null
    }

    /** 1.0 when a known artist is named exactly, lower for partial matches, 0.0 for none. */
    internal fun artistSimilarity(wantedArtists: List<String>, offerArtist: String): Double {
        val cleaned = StreamedSongNormalizer.cleanArtist(offerArtist)
        val offered = (listOf(cleaned) + StreamedSongNormalizer.splitArtists(cleaned))
            .map { StreamedSongNormalizer.matchKey(it) }
            .filter { it.isNotBlank() }
            .distinct()
        val known = wantedArtists.map { StreamedSongNormalizer.matchKey(it) }.filter { it.isNotBlank() }.distinct()
        var best = 0.0
        for (want in known) {
            for (offer in offered) {
                val score = when {
                    want == offer || want.replace(" ", "") == offer.replace(" ", "") -> 1.0
                    containsPhrase(offer, want) || containsPhrase(want, offer) -> 0.7
                    else -> {
                        val wantTokens = artistTokens(want)
                        val offerTokens = artistTokens(offer)
                        val smaller = minOf(wantTokens.size, offerTokens.size)
                        val shared = wantTokens.intersect(offerTokens).size
                        if (smaller > 0 && shared.toDouble() / smaller >= 0.5) 0.4 else 0.0
                    }
                }
                if (score > best) best = score
            }
        }
        return best
    }

    private fun lengthBucket(durationDiff: Double?): Int =
        if (durationDiff == null || durationDiff <= SAME_LENGTH_SECONDS) 0 else ceil(durationDiff).toInt()

    private fun containsPhrase(haystack: String, needle: String): Boolean =
        needle.isNotBlank() && " $haystack ".contains(" $needle ")

    private fun artistTokens(key: String): Set<String> =
        key.split(' ').filter { it.isNotBlank() && it !in ARTIST_CONNECTORS }.toSet()

    private val ARTIST_CONNECTORS = setOf("feat", "featuring", "ft", "and", "with", "x", "vs", "the")
}
