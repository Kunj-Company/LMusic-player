package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

class LyricsCandidateRankerTest {

    private fun wanted(title: String, uploader: String, seconds: Double) =
        LyricsWanted(StreamedSongNormalizer.normalize(title, uploader), seconds)

    private fun offer(
        title: String,
        artist: String,
        seconds: Double,
        synced: Boolean = true,
        plain: Boolean = true,
    ) = LyricsOffer(title, artist, seconds, hasSynced = synced, hasPlain = plain)

    private fun rank(wanted: LyricsWanted, vararg offers: LyricsOffer): List<LyricsOffer> =
        LyricsCandidateRanker.rank(wanted, offers.toList()) { it }.map { it.item }

    private data class Case(
        val name: String,
        val title: String,
        val uploader: String,
        val seconds: Double,
        val offer: LyricsOffer,
        val accepted: Boolean,
    )

    private val acceptanceCases = listOf(
        Case(
            "noisy video title against the album record",
            "The Weeknd - Blinding Lights (Official Audio)", "TheWeekndVEVO", 201.0,
            offer("Blinding Lights", "The Weeknd", 200.0), accepted = true,
        ),
        Case(
            "a result that itself carries upload noise",
            "Blinding Lights", "The Weeknd", 201.0,
            offer("Blinding Lights (Official Audio)", "The Weeknd", 203.0), accepted = true,
        ),
        Case(
            "the music video cut is a minute longer than the song",
            "Blinding Lights", "The Weeknd", 200.0,
            offer("Blinding Lights", "The Weeknd", 263.0), accepted = false,
        ),
        Case(
            "a different song by the same artist with the same length",
            "Blinding Lights", "The Weeknd", 200.0,
            offer("Save Your Tears", "The Weeknd", 200.0), accepted = false,
        ),
        Case(
            "one credited artist of several",
            "Kesariya (From \"Brahmastra\")", "Pritam, Arijit Singh & Amitabh Bhattacharya", 268.0,
            offer("Kesariya", "Pritam", 268.0), accepted = true,
        ),
        Case(
            "a credit written with slashes",
            "Kesariya", "Arijit Singh", 268.0,
            offer("Kesariya", "Pritam/Arijit Singh/Amitabh Bhattacharya", 268.0), accepted = true,
        ),
        Case(
            "a label upload: the singer is only named after the pipes",
            "Tum Hi Ho | Aashiqui 2 | Aditya Roy Kapur | Arijit Singh", "T-Series", 262.0,
            offer("Tum Hi Ho", "Arijit Singh", 262.0), accepted = true,
        ),
        Case(
            "no artist in common, but the same title and the same length",
            "Apna Bana Le - Full Audio", "Zee Music Company", 261.0,
            offer("Apna Bana Le", "Sachin-Jigar", 262.0), accepted = true,
        ),
        Case(
            "no artist in common and four seconds apart",
            "Stay", "Some Label", 141.0,
            offer("Stay", "Rihanna", 145.0), accepted = false,
        ),
        Case(
            "the original must not be used for a slowed upload",
            "Alan Walker - Faded (Slowed + Reverb)", "Chill Nation", 212.0,
            offer("Faded", "Alan Walker", 212.0), accepted = false,
        ),
        Case(
            "a remix result must not be used for the original",
            "Faded", "Alan Walker", 212.0,
            offer("Faded (Tiësto Remix)", "Alan Walker", 212.0), accepted = false,
        ),
        Case(
            "the same remix on both sides",
            "Faded (Tiësto Remix)", "Alan Walker", 300.0,
            offer("Faded - Tiësto Remix", "Alan Walker", 301.0), accepted = true,
        ),
        Case(
            "a live recording against the studio one",
            "Coldplay - Fix You (Live In São Paulo)", "Coldplay", 295.0,
            offer("Fix You", "Coldplay", 295.0), accepted = false,
        ),
        Case(
            "a release label in brackets does not make it another song",
            "Love Story (Taylor's Version)", "Taylor Swift", 236.0,
            offer("Love Story", "Taylor Swift", 235.0), accepted = true,
        ),
        Case(
            "a film name in brackets on one side only",
            "Tum Hi Ho (Aashiqui 2)", "Arijit Singh", 262.0,
            offer("Tum Hi Ho", "Arijit Singh", 261.0), accepted = true,
        ),
        Case(
            "one word of a longer title is not the same song",
            "Stay", "Sam Smith", 172.0,
            offer("Stay With Me", "Sam Smith", 172.0), accepted = false,
        ),
        Case(
            "instrumental record without any lyrics",
            "Blinding Lights", "The Weeknd", 200.0,
            offer("Blinding Lights", "The Weeknd", 200.0, synced = false, plain = false), accepted = false,
        ),
        Case(
            "length unknown: exact names are enough",
            "Blinding Lights", "The Weeknd", 0.0,
            offer("Blinding Lights", "The Weeknd", 200.0), accepted = true,
        ),
        Case(
            "length unknown and the artist differs",
            "Stay", "Some Label", 0.0,
            offer("Stay", "Rihanna", 240.0), accepted = false,
        ),
        Case(
            "plain lyrics get a wider length window than timed ones",
            "Blinding Lights", "The Weeknd", 200.0,
            offer("Blinding Lights", "The Weeknd", 207.0, synced = false), accepted = true,
        ),
        Case(
            "timed lyrics seven seconds off would drift",
            "Blinding Lights", "The Weeknd", 200.0,
            offer("Blinding Lights", "The Weeknd", 207.0), accepted = false,
        ),
    )

    @Test
    fun `results are accepted or dropped`() {
        acceptanceCases.forEach { case ->
            val ranked = rank(wanted(case.title, case.uploader, case.seconds), case.offer)
            assertWithMessage(case.name).that(ranked.isNotEmpty()).isEqualTo(case.accepted)
        }
    }

    @Test
    fun `timed lyrics come before plain ones even when the plain record fits better`() {
        val plainExact = offer("Blinding Lights", "The Weeknd", 200.0, synced = false)
        val timedClose = offer("Blinding Lights", "The Weeknd", 203.0)

        val ranked = rank(wanted("Blinding Lights", "The Weeknd", 200.0), plainExact, timedClose)

        assertThat(ranked).containsExactly(timedClose, plainExact).inOrder()
    }

    @Test
    fun `among timed results the closest length wins`() {
        val fourOff = offer("Blinding Lights", "The Weeknd", 204.0)
        val exact = offer("Blinding Lights", "The Weeknd", 200.0)
        val threeOff = offer("Blinding Lights", "The Weeknd", 197.0)

        val ranked = rank(wanted("Blinding Lights", "The Weeknd", 200.0), fourOff, exact, threeOff)

        assertThat(ranked).containsExactly(exact, threeOff, fourOff).inOrder()
    }

    @Test
    fun `at the same length the better name match wins`() {
        val otherArtist = offer("Stay", "Rihanna", 141.0)
        val sameArtist = offer("Stay", "The Kid LAROI & Justin Bieber", 142.0)

        val ranked = rank(wanted("Stay", "The Kid LAROI, Justin Bieber", 141.0), otherArtist, sameArtist)

        assertThat(ranked.first()).isEqualTo(sameArtist)
    }

    @Test
    fun `the video-length record is dropped and the song-length one is used`() {
        val videoCut = offer("Blinding Lights", "The Weeknd", 263.0)
        val albumCut = offer("Blinding Lights", "The Weeknd", 200.0)

        val ranked = rank(wanted("The Weeknd - Blinding Lights (Official Audio)", "TheWeekndVEVO", 201.0), videoCut, albumCut)

        assertThat(ranked).containsExactly(albumCut)
    }

    @Test
    fun `duration tolerance stays within a few seconds`() {
        assertThat(LyricsCandidateRanker.durationToleranceSeconds(120.0, synced = true)).isEqualTo(5.0)
        assertThat(LyricsCandidateRanker.durationToleranceSeconds(300.0, synced = true)).isEqualTo(6.0)
        assertThat(LyricsCandidateRanker.durationToleranceSeconds(900.0, synced = true)).isEqualTo(8.0)
        assertThat(LyricsCandidateRanker.durationToleranceSeconds(200.0, synced = false)).isEqualTo(8.0)
        assertThat(LyricsCandidateRanker.durationToleranceSeconds(900.0, synced = false)).isEqualTo(15.0)
    }

    @Test
    fun `title similarity grades`() {
        assertThat(LyricsCandidateRanker.titleSimilarity("Blinding Lights", "Blinding Lights (Official Audio)")).isEqualTo(1.0)
        assertThat(LyricsCandidateRanker.titleSimilarity("Song (Part 2)", "Song")).isEqualTo(0.9)
        assertThat(LyricsCandidateRanker.titleSimilarity("Tum Hi Ho", "Tum Hi Ho Aashiqui 2")).isEqualTo(0.75)
        assertThat(LyricsCandidateRanker.titleSimilarity("Stay", "Stay With Me")).isNull()
        assertThat(LyricsCandidateRanker.titleSimilarity("Blinding Lights", "Save Your Tears")).isNull()
    }

    @Test
    fun `artist similarity grades`() {
        val known = listOf("The Kid LAROI, Justin Bieber", "The Kid LAROI", "Justin Bieber")
        assertThat(LyricsCandidateRanker.artistSimilarity(known, "Justin Bieber")).isEqualTo(1.0)
        assertThat(LyricsCandidateRanker.artistSimilarity(known, "The Kid LAROI feat. Justin Bieber")).isEqualTo(1.0)
        assertThat(LyricsCandidateRanker.artistSimilarity(listOf("TheWeeknd"), "The Weeknd")).isEqualTo(1.0)
        assertThat(LyricsCandidateRanker.artistSimilarity(listOf("Queen"), "Queen Official")).isEqualTo(1.0)
        assertThat(LyricsCandidateRanker.artistSimilarity(listOf("Arijit"), "Arijit Singh")).isEqualTo(0.7)
        assertThat(LyricsCandidateRanker.artistSimilarity(known, "Rihanna")).isEqualTo(0.0)
        assertThat(LyricsCandidateRanker.artistSimilarity(emptyList(), "Rihanna")).isEqualTo(0.0)
    }
}
