package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

class StreamedSongNormalizerTest {

    private data class Case(
        val title: String,
        val uploader: String,
        val expectedTitle: String,
        val expectedArtist: String,
    )

    /** Titles and uploaders as YouTube shows them, with the name a lyrics database files the song under. */
    private val firstCandidateCases = listOf(
        // A catalogue song: already clean.
        Case("Blinding Lights", "The Weeknd", "Blinding Lights", "The Weeknd"),
        Case("Heat Waves", "Glass Animals", "Heat Waves", "Glass Animals"),
        // Auto-generated "Topic" channels and VEVO channels.
        Case("Shape of You", "Ed Sheeran - Topic", "Shape of You", "Ed Sheeran"),
        Case("The Weeknd - Blinding Lights (Official Video)", "TheWeekndVEVO", "Blinding Lights", "The Weeknd"),
        // Upload noise in brackets, and more than one of them.
        Case("Ed Sheeran - Shape of You [Official Music Video] [4K]", "Ed Sheeran", "Shape of You", "Ed Sheeran"),
        Case("Bohemian Rhapsody (Remastered 2011)", "Queen", "Bohemian Rhapsody", "Queen"),
        Case("Queen – Bohemian Rhapsody (Official Video Remastered)", "Queen Official", "Bohemian Rhapsody", "Queen"),
        Case("Hotel California - 2013 Remaster", "Eagles", "Hotel California", "Eagles"),
        // Featured artists leave the title.
        Case("Levitating (feat. DaBaby)", "Dua Lipa", "Levitating", "Dua Lipa"),
        Case("Dua Lipa - Levitating Featuring DaBaby (Official Music Video)", "Dua Lipa", "Levitating", "Dua Lipa"),
        // Several artists: the whole credit is tried first.
        Case(
            "Kesariya (From \"Brahmastra\")",
            "Pritam, Arijit Singh & Amitabh Bhattacharya",
            "Kesariya",
            "Pritam, Arijit Singh & Amitabh Bhattacharya",
        ),
        // Film-music uploads: "Song | Film | Cast | Singer" on a label's channel.
        Case(
            "Lyrical: Tum Hi Ho | Aashiqui 2 | Aditya Roy Kapur, Shraddha Kapoor | Arijit Singh",
            "T-Series",
            "Tum Hi Ho",
            "T-Series",
        ),
        Case(
            "Apna Bana Le - Full Audio | Bhediya | Varun Dhawan, Kriti Sanon| Sachin-Jigar,Arijit Singh,Amitabh B",
            "Zee Music Company",
            "Apna Bana Le",
            "Zee Music Company",
        ),
        // The uploader is not the artist: the artist is on the left of the dash.
        Case("Taylor Swift - Clean", "Some Fan", "Clean", "Taylor Swift"),
        Case("Alan Walker - Faded (Slowed + Reverb)", "Chill Nation", "Faded (Slowed + Reverb)", "Alan Walker"),
        // A version bracket names a different recording, so it stays.
        Case("Coldplay - Fix You (Live In São Paulo)", "Coldplay", "Fix You (Live In São Paulo)", "Coldplay"),
        Case("Love Story (Taylor's Version)", "Taylor Swift", "Love Story (Taylor's Version)", "Taylor Swift"),
        // Words that are noise in a bracket can be a song's whole name.
        Case("Clean", "Taylor Swift", "Clean", "Taylor Swift"),
        Case("Live Forever (Official Video)", "Oasis", "Live Forever", "Oasis"),
        // Japanese uploads quote the song.
        Case("【MV】YOASOBI「アイドル」Official Music Video", "Ayase / YOASOBI", "アイドル", "Ayase / YOASOBI"),
    )

    @Test
    fun `the most likely name is the clean song title and artist`() {
        firstCandidateCases.forEach { case ->
            val first = StreamedSongNormalizer.normalize(case.title, case.uploader).candidates.first()
            assertWithMessage("title of '${case.title}' by '${case.uploader}'")
                .that(first.title).isEqualTo(case.expectedTitle)
            assertWithMessage("artist of '${case.title}' by '${case.uploader}'")
                .that(first.artist).isEqualTo(case.expectedArtist)
        }
    }

    @Test
    fun `several artists also give the first one alone`() {
        val names = StreamedSongNormalizer.normalize("Stay", "The Kid LAROI, Justin Bieber")

        assertThat(names.candidates).containsExactly(
            SongNameCandidate("Stay", "The Kid LAROI, Justin Bieber"),
            SongNameCandidate("Stay", "The Kid LAROI"),
        ).inOrder()
        assertThat(names.artists).containsAtLeast("The Kid LAROI", "Justin Bieber")
    }

    @Test
    fun `a label upload with a dash tries both readings and the whole title`() {
        val names = StreamedSongNormalizer.normalize(
            "Kesariya - Brahmāstra | Ranbir Kapoor | Alia Bhatt | Pritam | Arijit Singh | Amitabh Bhattacharya",
            "Sony Music India",
        )

        assertThat(names.candidates).containsExactly(
            SongNameCandidate("Brahmāstra", "Kesariya"),
            SongNameCandidate("Kesariya", "Sony Music India"),
            SongNameCandidate("Kesariya", "Brahmāstra"),
            SongNameCandidate("Kesariya - Brahmāstra", "Sony Music India"),
        ).inOrder()
        // The singers are only named after the pipes; they are known for matching, not searched for.
        assertThat(names.artists).containsAtLeast("Pritam", "Arijit Singh", "Amitabh Bhattacharya")
    }

    @Test
    fun `a colon keeps the whole title first and offers the artist reading second`() {
        val names = StreamedSongNormalizer.normalize("Arijit Singh: Tum Kya Mile (Lyrics) | Pritam", "LyricsStore")

        assertThat(names.candidates.take(2)).containsExactly(
            SongNameCandidate("Arijit Singh: Tum Kya Mile", "LyricsStore"),
            SongNameCandidate("Tum Kya Mile", "Arijit Singh"),
        ).inOrder()
    }

    @Test
    fun `featured artists are known for matching`() {
        assertThat(StreamedSongNormalizer.normalize("Levitating (feat. DaBaby)", "Dua Lipa").artists)
            .containsExactly("Dua Lipa", "DaBaby").inOrder()
        assertThat(StreamedSongNormalizer.featuredArtists("Sicko Mode ft. Drake & Swae Lee"))
            .containsExactly("Drake", "Swae Lee").inOrder()
    }

    @Test
    fun `cleanTitle removes upload noise and keeps the song`() {
        val cases = mapOf(
            "Song (Official Video)" to "Song",
            "Song (Official Music Video) [HD]" to "Song",
            "Song [Official Audio]" to "Song",
            "Song (Lyrics)" to "Song",
            "Song - Official Lyric Video" to "Song",
            "Song | Lyrical | Film Name | Singer" to "Song",
            "Full Video: Song | Film" to "Song",
            "Song Full Video Song" to "Song",
            "Song (Visualizer)" to "Song",
            "Song #shorts #viral" to "Song",
            "Song (From \"Film\")" to "Song",
            "Song (with Another Artist)" to "Song",
            "Song 4K" to "Song",
            "\"Song\"" to "Song",
            "Song (Acoustic)" to "Song (Acoustic)",
            "Song (Official Live Video)" to "Song (Live)",
            "Song (DJ Name Remix) [Official Video]" to "Song (DJ Name Remix)",
            "Song (Part 2)" to "Song (Part 2)",
            // Nothing is left to strip a title down to nothing.
            "Lyrics" to "Lyrics",
            "Audio" to "Audio",
        )
        cases.forEach { (raw, expected) ->
            assertWithMessage("cleanTitle('$raw')").that(StreamedSongNormalizer.cleanTitle(raw)).isEqualTo(expected)
        }
    }

    @Test
    fun `cleanArtist turns a channel name into an artist`() {
        val cases = mapOf(
            "Ed Sheeran - Topic" to "Ed Sheeran",
            "TheWeekndVEVO" to "The Weeknd",
            "TaylorSwiftVEVO" to "Taylor Swift",
            "Queen Official" to "Queen",
            "Arijit Singh" to "Arijit Singh",
            "YouTube Music" to "",
            "Various Artists" to "",
            "" to "",
        )
        cases.forEach { (raw, expected) ->
            assertWithMessage("cleanArtist('$raw')").that(StreamedSongNormalizer.cleanArtist(raw)).isEqualTo(expected)
        }
    }

    @Test
    fun `splitArtists separates credits but not names that hold a capital X`() {
        assertThat(StreamedSongNormalizer.splitArtists("Pritam, Arijit Singh & Amitabh Bhattacharya"))
            .containsExactly("Pritam", "Arijit Singh", "Amitabh Bhattacharya").inOrder()
        assertThat(StreamedSongNormalizer.splitArtists("Lil Nas X, Jack Harlow"))
            .containsExactly("Lil Nas X", "Jack Harlow").inOrder()
        assertThat(StreamedSongNormalizer.splitArtists("Marshmello x Anne-Marie"))
            .containsExactly("Marshmello", "Anne-Marie").inOrder()
        assertThat(StreamedSongNormalizer.splitArtists("AC/DC")).containsExactly("AC", "DC").inOrder()
    }

    @Test
    fun `hardVersionTags finds recordings with different timing`() {
        assertThat(StreamedSongNormalizer.hardVersionTags("Faded (Slowed + Reverb)")).containsExactly("slowed")
        assertThat(StreamedSongNormalizer.hardVersionTags("Song (DJ Name Remix)")).containsExactly("remix")
        assertThat(StreamedSongNormalizer.hardVersionTags("Song (Sped Up)")).containsExactly("sped")
        assertThat(StreamedSongNormalizer.hardVersionTags("Song (Live at Wembley)")).containsExactly("live")
        assertThat(StreamedSongNormalizer.hardVersionTags("Song (Radio Edit)")).isEmpty()
        assertThat(StreamedSongNormalizer.hardVersionTags("Song (Taylor's Version)")).isEmpty()
        assertThat(StreamedSongNormalizer.hardVersionTags("Song")).isEmpty()
    }

    @Test
    fun `baseTitle drops version and film brackets but keeps ones that name the song`() {
        assertThat(StreamedSongNormalizer.baseTitle("Kesariya (From \"Brahmastra\")")).isEqualTo("Kesariya")
        assertThat(StreamedSongNormalizer.baseTitle("Song (Acoustic)")).isEqualTo("Song")
        assertThat(StreamedSongNormalizer.baseTitle("Song - Radio Edit")).isEqualTo("Song")
        assertThat(StreamedSongNormalizer.baseTitle("Song - Remastered 2009")).isEqualTo("Song")
        assertThat(StreamedSongNormalizer.baseTitle("Song (Part 2)")).isEqualTo("Song Part 2")
        assertThat(StreamedSongNormalizer.baseTitle("Song (Part 2)", dropAllBrackets = true)).isEqualTo("Song")
    }

    @Test
    fun `matchKey ignores case, accents and punctuation`() {
        assertThat(StreamedSongNormalizer.matchKey("Brahmāstra")).isEqualTo("brahmastra")
        assertThat(StreamedSongNormalizer.matchKey("Beyoncé")).isEqualTo("beyonce")
        assertThat(StreamedSongNormalizer.matchKey("Don't Stop Me Now!")).isEqualTo("dont stop me now")
        assertThat(StreamedSongNormalizer.matchKey("Simon & Garfunkel")).isEqualTo("simon and garfunkel")
        // Marks that belong to the letter stay: voiced kana and Devanagari vowel signs.
        assertThat(StreamedSongNormalizer.matchKey("アイドル")).isEqualTo("アイドル")
        assertThat(StreamedSongNormalizer.matchKey("केसरिया")).isEqualTo("केसरिया")
    }
}
