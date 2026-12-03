package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.network.lyrics.LrcLibApiService
import com.twilighty.lmusic.data.network.lyrics.LrcLibResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class LrcLibLyricsSourceTest {

    private val api = mockk<LrcLibApiService>()
    private val source = LrcLibLyricsSource(api, pauseBetweenRequestsMs = 0)

    private fun record(
        id: Int,
        title: String,
        artist: String,
        seconds: Double,
        synced: String? = "[00:01.00]First line\n[00:05.00]Second line",
        plain: String? = "First line\nSecond line",
    ) = LrcLibResponse(
        id = id,
        name = title,
        artistName = artist,
        albumName = "Album",
        duration = seconds,
        plainLyrics = plain,
        syncedLyrics = synced,
    )

    private fun httpError(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody(null)))

    private fun nothingFound() {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws httpError(404)
        coEvery { api.searchLyrics(any(), any(), any(), any()) } returns emptyArray()
    }

    @Test
    fun `plan asks for the exact record, then title and artist, then the title alone`() {
        val names = StreamedSongNormalizer.normalize("Kesariya (From \"Brahmastra\")", "Pritam, Arijit Singh")

        val plan = LrcLibLyricsSource.plan(names, durationSeconds = 268.4)

        assertThat(plan).containsExactly(
            LrcLibStep.Get("Kesariya", "Pritam, Arijit Singh", 268),
            LrcLibStep.Get("Kesariya", "Pritam", 268),
            LrcLibStep.Search("Kesariya", "Pritam, Arijit Singh"),
            LrcLibStep.Search("Kesariya", "Pritam"),
            LrcLibStep.Search("Kesariya", null),
        ).inOrder()
    }

    @Test
    fun `plan skips the exact record when the length is unknown`() {
        val names = StreamedSongNormalizer.normalize("Blinding Lights", "The Weeknd")

        val plan = LrcLibLyricsSource.plan(names, durationSeconds = 0.0)

        assertThat(plan).containsExactly(
            LrcLibStep.Search("Blinding Lights", "The Weeknd"),
            LrcLibStep.Search("Blinding Lights", null),
        ).inOrder()
    }

    @Test
    fun `plan for a tagged file asks for the album record first, exactly as tagged`() {
        val query = LyricsQuery("Track (Remastered 2011)", "Artist", durationMs = 180_000L, album = "Album")
        val names = StreamedSongNormalizer.normalize(query.title, query.artist)

        val plan = LrcLibLyricsSource.plan(names, durationSeconds = 180.0, tagged = query)

        assertThat(plan).containsExactly(
            LrcLibStep.Get("Track (Remastered 2011)", "Artist", 180, album = "Album"),
            LrcLibStep.Get("Track", "Artist", 180),
            LrcLibStep.Search("Track", "Artist"),
            LrcLibStep.Search("Track", null),
        ).inOrder()
    }

    @Test
    fun `plan leaves out the album when the file has no real one`() {
        listOf("<unknown>", "Unknown Album", "Download", "Music", "", "  ").forEach { album ->
            val query = LyricsQuery("Track", "Artist", durationMs = 180_000L, album = album)
            val names = StreamedSongNormalizer.normalize(query.title, query.artist)

            val plan = LrcLibLyricsSource.plan(names, durationSeconds = 180.0, tagged = query)

            assertThat(plan.first()).isEqualTo(LrcLibStep.Get("Track", "Artist", 180))
        }
    }

    @Test
    fun `a tagged file is found by its album record in one request`() = runTest {
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record(4, "Track", "Artist", 180.0)

        val result = source.find(LyricsQuery("Track", "Artist", durationMs = 180_000L, album = "Album"))

        assertThat(result!!.hasSynced).isTrue()
        coVerify(exactly = 1) { api.getLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getLyricsByTrack(any(), any(), any()) }
    }

    @Test
    fun `plan never makes more than seven requests`() {
        val names = StreamedSongNormalizer.normalize("Kesariya - Brahmāstra | Pritam | Arijit Singh", "Sony Music India")

        assertThat(LrcLibLyricsSource.plan(names, durationSeconds = 268.0).size).isAtMost(7)
    }

    @Test
    fun `the exact record ends the lookup after one request`() = runTest {
        coEvery { api.getLyricsByTrack("Blinding Lights", "The Weeknd", 200) } returns
            record(1, "Blinding Lights", "The Weeknd", 200.0)

        val result = source.find(
            LyricsQuery("The Weeknd - Blinding Lights (Official Audio)", "TheWeekndVEVO", durationMs = 200_400L, youTubeVideoId = "abc")
        )

        assertThat(result!!.hasSynced).isTrue()
        assertThat(result.source).isEqualTo("lrclib")
        coVerify(exactly = 1) { api.getLyricsByTrack(any(), any(), any()) }
        coVerify(exactly = 0) { api.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun `a missing exact record falls back to the search`() = runTest {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws httpError(404)
        coEvery { api.searchLyrics(null, "Blinding Lights", "The Weeknd", null) } returns arrayOf(
            record(7, "Blinding Lights", "The Weeknd", 263.0),
            record(8, "Blinding Lights", "The Weeknd", 201.0),
        )

        val result = source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 200_000L))

        assertThat(result!!.hasSynced).isTrue()
        coVerify(exactly = 1) { api.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun `a label upload is found by its title alone`() = runTest {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws httpError(404)
        coEvery { api.searchLyrics(any(), any(), any(), any()) } returns emptyArray()
        coEvery { api.searchLyrics(null, "Tum Hi Ho", null, null) } returns arrayOf(
            record(3, "Tum Hi Ho", "Arijit Singh", 262.0),
        )

        val result = source.find(
            LyricsQuery("Lyrical: Tum Hi Ho | Aashiqui 2 | Arijit Singh", "T-Series", durationMs = 262_000L)
        )

        assertThat(result!!.syncedLrc).contains("First line")
    }

    @Test
    fun `plain lyrics are kept while the lookup goes on for timed ones`() = runTest {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } returns
            record(1, "Blinding Lights", "The Weeknd", 200.0, synced = null)
        coEvery { api.searchLyrics(any(), any(), any(), any()) } returns emptyArray()

        val result = source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 200_000L))

        assertThat(result!!.hasSynced).isFalse()
        assertThat(result.plain).contains("Second line")
        coVerify(atLeast = 1) { api.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun `a record of the wrong length is not used`() = runTest {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws httpError(404)
        coEvery { api.searchLyrics(any(), any(), any(), any()) } returns arrayOf(
            record(7, "Blinding Lights", "The Weeknd", 263.0),
        )

        assertThat(source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 200_000L))).isNull()
    }

    @Test
    fun `nothing found is a plain null`() = runTest {
        nothingFound()

        assertThat(source.find(LyricsQuery("Unknown Song", "Nobody", durationMs = 100_000L))).isNull()
    }

    @Test
    fun `no network is an error, not nothing found`() {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws IOException("offline")
        coEvery { api.searchLyrics(any(), any(), any(), any()) } throws IOException("offline")

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking {
                source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 200_000L))
            }
        }
    }

    @Test
    fun `being rate limited stops the lookup at once`() {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws httpError(429)

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking {
                source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 200_000L))
            }
        }
        coVerify(exactly = 1) { api.getLyricsByTrack(any(), any(), any()) }
        coVerify(exactly = 0) { api.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun `one failed request does not hide what the others found`() = runTest {
        coEvery { api.getLyricsByTrack(any(), any(), any()) } throws IOException("timeout")
        coEvery { api.searchLyrics(any(), any(), any(), any()) } returns arrayOf(
            record(8, "Blinding Lights", "The Weeknd", 200.0),
        )

        assertThat(source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 200_000L))!!.hasSynced).isTrue()
    }
}
