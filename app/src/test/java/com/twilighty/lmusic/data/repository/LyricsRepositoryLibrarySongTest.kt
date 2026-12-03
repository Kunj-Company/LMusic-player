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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * How a song in the library (a file on the phone) gets timed lyrics: the file's own first, then
 * LRCLIB, saved so the next play is offline.
 */
class LyricsRepositoryLibrarySongTest {

    private val timedLrc = "[00:01.00]First line\n[00:05.00]Second line"
    private val musicDir: File = Files.createTempDirectory("lmusic-library-song").toFile()

    private class FakeYouTubeSource : SyncedLyricsSource {
        var calls = 0
        override val name: String = "ytmusic"
        override fun handles(query: LyricsQuery): Boolean = query.youTubeVideoId != null
        override suspend fun find(query: LyricsQuery): LyricsSourceResult? {
            calls++
            return LyricsSourceResult("[00:01.00]From YouTube", null, "ytmusic")
        }
    }

    private fun testContext(): Context = mockk<Context>(relaxed = true) {
        every { filesDir } returns Files.createTempDirectory("lmusic-lyrics-test").toFile()
    }

    /**
     * A tagged file in [musicDir]. The content URI is left empty so the embedded-tag reader, which
     * needs a real ContentResolver, is skipped; a `.lrc` next to the file stands for the file's own lyrics.
     */
    private fun librarySong(id: String = "501", sidecarLyrics: String? = null): Song {
        val file = File(musicDir, "track-$id.mp3")
        if (sidecarLyrics != null) File(musicDir, "track-$id.lrc").writeText(sidecarLyrics)
        return Song(
            id = id,
            title = "Track",
            artist = "Artist",
            artistId = 5L,
            album = "Album",
            albumId = 8L,
            path = file.absolutePath,
            contentUriString = "",
            albumArtUriString = null,
            duration = 180_000L,
            lyrics = null,
            mimeType = "audio/mpeg",
            bitrate = 320_000,
            sampleRate = 44_100,
        )
    }

    private fun record(seconds: Double = 180.0, synced: String? = timedLrc, plain: String? = "First line\nSecond line") =
        LrcLibResponse(
            id = 9,
            name = "Track",
            artistName = "Artist",
            albumName = "Album",
            duration = seconds,
            plainLyrics = plain,
            syncedLyrics = synced,
        )

    private fun notFound() = HttpException(Response.error<Any>(404, "{}".toResponseBody(null)))

    /** LRCLIB that knows nothing, to be given answers per test. */
    private fun lrcLib(): LrcLibApiService = mockk {
        coEvery { getLyrics(any(), any(), any(), any()) } throws notFound()
        coEvery { getLyricsByTrack(any(), any(), any()) } throws notFound()
        coEvery { searchLyrics(any(), any(), any(), any()) } returns emptyArray()
    }

    private fun emptyDao(): LyricsDao = mockk(relaxed = true) {
        coEvery { getLyrics(any()) } returns null
    }

    private fun storedDao(content: String, source: String): LyricsDao = mockk(relaxed = true) {
        coEvery { getLyrics(any()) } returns LyricsEntity(songId = 501L, content = content, isSynced = false, source = source)
    }

    private fun repository(
        api: LrcLibApiService,
        dao: LyricsDao = emptyDao(),
        youTube: SyncedLyricsSource = FakeYouTubeSource(),
        settingOn: Boolean = true,
        online: () -> Boolean = { true },
    ) = LyricsRepositoryImpl(
        context = testContext(),
        lrcLibApiService = api,
        lyricsDao = dao,
        okHttpClient = mockk<OkHttpClient>(relaxed = true),
        extraSyncedLyricsSources = listOf(youTube),
        findSyncedLyricsOnline = { settingOn },
        isNetworkAvailable = online,
    )

    private fun verifyNeverAsked(api: LrcLibApiService) {
        coVerify(exactly = 0) { api.getLyrics(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getLyricsByTrack(any(), any(), any()) }
        coVerify(exactly = 0) { api.searchLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun timedLyricsInTheFile_areUsedWithoutGoingOnline() = runTest {
        val api = lrcLib()
        val repository = repository(api)

        val lyrics = repository.getLyrics(librarySong(sidecarLyrics = "[00:02.00]From the file"), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced!!.single().line).isEqualTo("From the file")
        verifyNeverAsked(api)
    }

    @Test
    fun noLyrics_asksForTheTaggedAlbumRecordFirst_andSavesTimedLyrics() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val dao = emptyDao()
        val youTube = FakeYouTubeSource()
        val repository = repository(api, dao, youTube)

        val lyrics = repository.getLyrics(librarySong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        assertThat(lyrics.areFromRemote).isTrue()
        coVerify(exactly = 1) { api.getLyrics("Track", "Artist", "Album", 180) }
        coVerify(exactly = 0) { api.getLyricsByTrack(any(), any(), any()) }
        coVerify(exactly = 1) { dao.insert(match { it.songId == 501L && it.isSynced && it.source == "remote" }) }
        // A song on the phone never goes to YouTube.
        assertThat(youTube.calls).isEqualTo(0)
    }

    @Test
    fun noLyrics_fallsBackToTheRecordWithoutAlbum_thenToSearch() = runTest {
        val api = lrcLib()
        coEvery { api.searchLyrics(null, "Track", "Artist", null) } returns arrayOf(record(seconds = 181.0))
        val repository = repository(api)

        val lyrics = repository.getLyrics(librarySong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        coVerify(exactly = 1) { api.getLyrics("Track", "Artist", "Album", 180) }
        coVerify(exactly = 1) { api.getLyricsByTrack("Track", "Artist", 180) }
    }

    @Test
    fun plainLyricsInTheFile_areReplacedByTimedOnesFoundOnline() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val dao = emptyDao()
        val repository = repository(api, dao)

        val lyrics = repository.getLyrics(librarySong(sidecarLyrics = "Plain one\nPlain two"), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        coVerify(exactly = 1) { dao.insert(match { it.isSynced && it.source == "remote" }) }
    }

    @Test
    fun plainLyricsInTheFile_stayWhenOnlineOnlyHasPlainOnes() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record(synced = null, plain = "Online plain")
        val dao = emptyDao()
        val repository = repository(api, dao)
        val song = librarySong(sidecarLyrics = "Plain one\nPlain two")

        val first = repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)
        val second = repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(first!!.plain).containsExactly("Plain one", "Plain two").inOrder()
        assertThat(second!!.plain).containsExactly("Plain one", "Plain two").inOrder()
        coVerify(exactly = 0) { dao.insert(any()) }
        // "Only plain text online" is remembered: the second play asked nobody.
        coVerify(exactly = 1) { api.getLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun noLyrics_acceptsPlainOnlineLyricsAndSavesThem() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record(synced = null, plain = "Online one\nOnline two")
        val dao = emptyDao()
        val repository = repository(api, dao)

        val lyrics = repository.getLyrics(librarySong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.plain).containsExactly("Online one", "Online two").inOrder()
        coVerify(exactly = 1) { dao.insert(match { !it.isSynced && it.source == "remote" }) }
    }

    @Test
    fun lyricsTheUserEntered_areNeverReplacedAndNothingIsAsked() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val dao = storedDao(content = "My own words", source = "manual")
        val repository = repository(api, dao)

        val lyrics = repository.getLyrics(librarySong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.plain).containsExactly("My own words")
        verifyNeverAsked(api)
        coVerify(exactly = 0) { dao.insert(any()) }
    }

    @Test
    fun lyricsStoredWithTheSongRow_areNeverReplaced() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val repository = repository(api)

        val lyrics = repository.getLyrics(librarySong().copy(lyrics = "Words kept with the song"), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.plain).containsExactly("Words kept with the song")
        verifyNeverAsked(api)
    }

    @Test
    fun plainLyricsAnEarlierLookupSaved_areUpgradedToTimedOnes() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val dao = storedDao(content = "Online one\nOnline two", source = "remote")
        val repository = repository(api, dao)

        val lyrics = repository.getLyrics(librarySong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        coVerify(exactly = 1) { dao.insert(match { it.isSynced && it.source == "remote" }) }
    }

    @Test
    fun aRecordOfTheWrongLength_isRejected() = runTest {
        val api = lrcLib()
        coEvery { api.searchLyrics(any(), any(), any(), any()) } returns arrayOf(record(seconds = 245.0))
        val dao = emptyDao()
        val repository = repository(api, dao)

        val lyrics = repository.getLyrics(librarySong(), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics).isNull()
        coVerify(exactly = 0) { dao.insert(any()) }
    }

    @Test
    fun offline_nothingIsAskedAndNothingIsRemembered() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        var connected = false
        val repository = repository(api, online = { connected })
        val song = librarySong()

        val offline = repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)
        assertThat(offline).isNull()
        verifyNeverAsked(api)

        // Back online, the same song is looked up at once: the offline play left no "nothing found" mark.
        connected = true
        val online = repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)
        assertThat(online!!.synced).hasSize(2)
    }

    @Test
    fun aLookupThatFailed_isTriedAgainOnTheNextPlay() = runTest {
        val api = mockk<LrcLibApiService> {
            coEvery { getLyrics(any(), any(), any(), any()) } throws IOException("timeout")
            coEvery { getLyricsByTrack(any(), any(), any()) } throws IOException("timeout")
            coEvery { searchLyrics(any(), any(), any(), any()) } throws IOException("timeout")
        }
        val repository = repository(api)
        val song = librarySong()

        repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)
        repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)

        coVerify(exactly = 2) { api.getLyrics("Track", "Artist", "Album", 180) }
    }

    @Test
    fun nothingFound_isRememberedSoTheNextPlayStaysOffline() = runTest {
        val api = lrcLib()
        val repository = repository(api)
        val song = librarySong()

        assertThat(repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)).isNull()
        assertThat(repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST)).isNull()

        coVerify(exactly = 1) { api.getLyrics(any(), any(), any(), any()) }
    }

    @Test
    fun settingOff_libraryStaysOffline() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val repository = repository(api, settingOn = false)

        val lyrics = repository.getLyrics(librarySong(sidecarLyrics = "Plain one"), LyricsSourcePreference.EMBEDDED_FIRST)

        assertThat(lyrics!!.plain).containsExactly("Plain one")
        verifyNeverAsked(api)
    }

    @Test
    fun onlineFirst_stillAsksOnlineBeforeReadingTheFile() = runTest {
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } returns record()
        val repository = repository(api)

        val lyrics = repository.getLyrics(librarySong(sidecarLyrics = "[00:02.00]From the file"), LyricsSourcePreference.API_FIRST)

        assertThat(lyrics!!.synced).hasSize(2)
        coVerify(exactly = 1) { api.getLyrics("Track", "Artist", "Album", 180) }
    }

    @Test
    fun twoRequestsForTheSameSong_shareOneLookup() = runTest {
        val gate = CompletableDeferred<Unit>()
        val api = lrcLib()
        coEvery { api.getLyrics("Track", "Artist", "Album", 180) } coAnswers {
            gate.await()
            record()
        }
        val repository = repository(api)
        val song = librarySong()

        val first = async { repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST) }
        val second = async { repository.getLyrics(song, LyricsSourcePreference.EMBEDDED_FIRST) }
        withContext(Dispatchers.Default) { delay(500) } // both are now waiting on the same lookup
        gate.complete(Unit)

        assertThat(first.await()!!.synced).hasSize(2)
        assertThat(second.await()!!.synced).hasSize(2)
        coVerify(exactly = 1) { api.getLyrics(any(), any(), any(), any()) }
    }
}
