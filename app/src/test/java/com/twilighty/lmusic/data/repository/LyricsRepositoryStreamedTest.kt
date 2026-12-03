package com.twilighty.lmusic.data.repository

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.database.LyricsDao
import com.twilighty.lmusic.data.database.LyricsEntity
import com.twilighty.lmusic.data.lyrics.LyricsQuery
import com.twilighty.lmusic.data.lyrics.LyricsSourceResult
import com.twilighty.lmusic.data.lyrics.SyncedLyricsSource
import com.twilighty.lmusic.data.model.LyricsSourcePreference
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.network.lyrics.LrcLibApiService
import com.twilighty.lmusic.data.network.lyrics.LrcLibResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** How a streamed YouTube song gets its lyrics: LRCLIB, then YouTube's own, then remembered. */
class LyricsRepositoryStreamedTest {

    private val videoId = "J7p4bzqLvCw"
    private val timedLrc = "[00:01.00]First line\n[00:05.00]Second line"

    private class FakeYouTubeSource(private val answer: suspend () -> LyricsSourceResult?) : SyncedLyricsSource {
        var calls = 0
        override val name: String = "ytmusic"
        override fun handles(query: LyricsQuery): Boolean = query.youTubeVideoId != null
        override suspend fun find(query: LyricsQuery): LyricsSourceResult? {
            calls++
            return answer()
        }
    }

    private fun testContext(filesDir: File = Files.createTempDirectory("lmusic-lyrics-test").toFile()): Context =
        mockk<Context>(relaxed = true) {
            every { this@mockk.filesDir } returns filesDir
        }

    private fun youTubeSong(id: String = "-15000000000042") = Song(
        id = id,
        title = "The Weeknd - Blinding Lights (Official Audio)",
        artist = "TheWeekndVEVO",
        artistId = 5L,
        album = "YouTube Music",
        albumId = 8L,
        path = "",
        contentUriString = "ytmusic://track/$videoId",
        albumArtUriString = null,
        duration = 200_000L,
        lyrics = null,
        mimeType = null,
        bitrate = null,
        sampleRate = null,
    )

    private fun lrcLibWithNothing(): LrcLibApiService = mockk {
        coEvery { getLyricsByTrack(any(), any(), any()) } throws
            HttpException(Response.error<Any>(404, "{}".toResponseBody(null)))
        coEvery { searchLyrics(any(), any(), any(), any()) } returns emptyArray()
    }

    private fun lrcLibWithTimedRecord(): LrcLibApiService = mockk {
        coEvery { getLyricsByTrack("Blinding Lights", "The Weeknd", 200) } returns LrcLibResponse(
            id = 1,
            name = "Blinding Lights",
            artistName = "The Weeknd",
            albumName = "After Hours",
            duration = 200.0,
            plainLyrics = "First line\nSecond line",
            syncedLyrics = timedLrc,
        )
    }

    private fun emptyDao(): LyricsDao = mockk(relaxed = true) {
        coEvery { getLyrics(any()) } returns null
    }

    private fun repository(
        api: LrcLibApiService,
        dao: LyricsDao,
        youTube: SyncedLyricsSource,
        youTubePlain: (suspend (String) -> String?)? = null,
        context: Context = testContext(),
    ) = LyricsRepositoryImpl(
        context = context,
        lrcLibApiService = api,
        lyricsDao = dao,
        okHttpClient = mockk<OkHttpClient>(relaxed = true),
        youTubeLyrics = youTubePlain,
        extraSyncedLyricsSources = listOf(youTube),
    )

    @Test
    fun getLyrics_youTubeSong_usesLrcLibWithTheCleanedNamesAndStopsThere() = runTest {
        val dao = emptyDao()
        val youTube = FakeYouTubeSource { LyricsSourceResult(timedLrc, null, "ytmusic") }
        val repository = repository(lrcLibWithTimedRecord(), dao, youTube)

        val lyrics = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).isNotEmpty()
        assertThat(lyrics.areFromRemote).isTrue()
        assertThat(youTube.calls).isEqualTo(0)
        coVerify(exactly = 1) { dao.insert(match { it.isSynced && it.source == "remote" }) }
    }

    @Test
    fun getLyrics_youTubeSong_fallsBackToYouTubeTimedLyrics() = runTest {
        val dao = emptyDao()
        val youTube = FakeYouTubeSource { LyricsSourceResult(timedLrc, "First line\nSecond line", "ytmusic") }
        val repository = repository(lrcLibWithNothing(), dao, youTube)

        val lyrics = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        assertThat(youTube.calls).isEqualTo(1)
        coVerify(exactly = 1) { dao.insert(match { it.isSynced }) }
    }

    @Test
    fun getLyrics_youTubeSong_keepsYouTubePlainTextWhenNothingIsTimed() = runTest {
        val dao = emptyDao()
        val youTube = FakeYouTubeSource { LyricsSourceResult(null, "First line\nSecond line", "ytmusic") }
        val repository = repository(lrcLibWithNothing(), dao, youTube)

        val lyrics = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced.isNullOrEmpty()).isTrue()
        assertThat(lyrics.plain).containsExactly("First line", "Second line").inOrder()
    }

    @Test
    fun getLyrics_youTubeSong_remembersThatNothingWasFound() = runTest {
        val api = lrcLibWithNothing()
        val youTube = FakeYouTubeSource { null }
        var plainCalls = 0
        val repository = repository(api, emptyDao(), youTube, youTubePlain = { plainCalls++; null })

        val first = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)
        val second = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(first).isNull()
        assertThat(second).isNull()
        // The second play asked nobody; and YouTube's lyrics page was read once, by its own source.
        assertThat(youTube.calls).isEqualTo(1)
        assertThat(plainCalls).isEqualTo(0)
        coVerify(exactly = 1) { api.getLyricsByTrack(any(), any(), any()) }
    }

    @Test
    fun getLyrics_youTubeSong_forceRefreshAsksAgain() = runTest {
        val youTube = FakeYouTubeSource { null }
        val repository = repository(lrcLibWithNothing(), emptyDao(), youTube)

        repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)
        repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST, forceRefresh = true)

        assertThat(youTube.calls).isEqualTo(2)
    }

    @Test
    fun getLyrics_youTubeSong_aFailedLookupIsNotRemembered() = runTest {
        val api = mockk<LrcLibApiService> {
            coEvery { getLyricsByTrack(any(), any(), any()) } throws IOException("offline")
            coEvery { searchLyrics(any(), any(), any(), any()) } throws IOException("offline")
        }
        val youTube = FakeYouTubeSource { throw IOException("offline") }
        var plainCalls = 0
        val repository = repository(api, emptyDao(), youTube, youTubePlain = { plainCalls++; throw IOException("offline") })

        repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)
        repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(youTube.calls).isEqualTo(2)
        assertThat(plainCalls).isEqualTo(2)
    }

    @Test
    fun getLyrics_youTubeSong_oneBrokenSourceDoesNotHideTheOther() = runTest {
        val api = mockk<LrcLibApiService> {
            coEvery { getLyricsByTrack(any(), any(), any()) } throws IllegalStateException("bad reply")
            coEvery { searchLyrics(any(), any(), any(), any()) } throws IllegalStateException("bad reply")
        }
        val youTube = FakeYouTubeSource { LyricsSourceResult(timedLrc, null, "ytmusic") }
        val repository = repository(api, emptyDao(), youTube)

        val lyrics = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).isNotEmpty()
    }

    @Test
    fun getLyrics_youTubeSong_replacesPlainLyricsALookupSavedOnceTimedOnesExist() = runTest {
        val dao = mockk<LyricsDao>(relaxed = true) {
            coEvery { getLyrics(any()) } returns LyricsEntity(
                songId = -15000000000042L,
                content = "First line\nSecond line",
                isSynced = false,
                source = "remote",
            )
        }
        val youTube = FakeYouTubeSource { null }
        val repository = repository(lrcLibWithTimedRecord(), dao, youTube)

        val lyrics = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        coVerify(exactly = 1) { dao.insert(match { it.isSynced && it.source == "remote" }) }
    }

    @Test
    fun getLyrics_youTubeSong_neverReplacesLyricsTheUserEntered() = runTest {
        val api = lrcLibWithTimedRecord()
        val dao = mockk<LyricsDao>(relaxed = true) {
            coEvery { getLyrics(any()) } returns LyricsEntity(
                songId = -15000000000042L,
                content = "My own words",
                isSynced = false,
                source = "manual",
            )
        }
        val youTube = FakeYouTubeSource { LyricsSourceResult(timedLrc, null, "ytmusic") }
        val repository = repository(api, dao, youTube)

        val lyrics = repository.getLyrics(youTubeSong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.plain).containsExactly("My own words")
        assertThat(youTube.calls).isEqualTo(0)
        coVerify(exactly = 0) { api.getLyricsByTrack(any(), any(), any()) }
        coVerify(exactly = 0) { dao.insert(any()) }
    }

    @Test
    fun getLyrics_phoneSongWithStoredLyrics_neverAsksTheStreamedSources() = runTest {
        val api = mockk<LrcLibApiService>(relaxed = true)
        val youTube = FakeYouTubeSource { LyricsSourceResult(timedLrc, null, "ytmusic") }
        val repository = repository(api, emptyDao(), youTube)
        val phoneSong = youTubeSong(id = "12").copy(
            contentUriString = "content://media/external/audio/media/12",
            lyrics = "Plain words stored with the song",
        )

        val lyrics = repository.getLyrics(phoneSong, LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.plain).containsExactly("Plain words stored with the song")
        assertThat(youTube.calls).isEqualTo(0)
        coVerify(exactly = 0) { api.getLyricsByTrack(any(), any(), any()) }
        coVerify(exactly = 0) { api.searchLyrics(any(), any(), any(), any()) }
    }
}
