package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.network.lyrics.LrcLibApiService
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicApi
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicParsers
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicSession
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicTimedLyricsApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/** These hit LRCLIB and YouTube. They only run with `LYRICS_LIVE=1` in the environment. */
class LyricsSourcesLiveTest {

    private fun assumeLive() =
        assumeTrue(System.getenv("LYRICS_LIVE") == "1", "set LYRICS_LIVE=1 to hit LRCLIB and YouTube")

    private fun lrcLib(): LrcLibApiService {
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "LMusic/1.0 (Android; Music Player)")
                        .build()
                )
            }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://lrclib.net/")
            .client(http)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(LrcLibApiService::class.java)
    }

    @Test
    fun `live - LRCLIB finds timed lyrics for a noisy video title`() = runBlocking {
        assumeLive()

        val result = LrcLibLyricsSource(lrcLib()).find(
            LyricsQuery(
                title = "The Weeknd - Blinding Lights (Official Audio)",
                artist = "TheWeekndVEVO",
                durationMs = 201_000L,
            )
        )

        assertThat(result).isNotNull()
        assertThat(result!!.hasSynced).isTrue()
        assertThat(result.syncedLrc).contains("blinded by the lights")
    }

    @Test
    fun `live - LRCLIB finds a film song uploaded by its label from the title alone`() = runBlocking {
        assumeLive()

        val result = LrcLibLyricsSource(lrcLib()).find(
            LyricsQuery(
                title = "Kesariya - Brahmāstra | Ranbir Kapoor | Alia Bhatt | Pritam | Arijit Singh | Amitabh Bhattacharya",
                artist = "Sony Music India",
                durationMs = 268_000L,
            )
        )

        assertThat(result).isNotNull()
        assertThat(result!!.hasSynced).isTrue()
    }

    @Test
    fun `live - LRCLIB does not hand out lyrics for a song it cannot have`() = runBlocking {
        assumeLive()

        val result = LrcLibLyricsSource(lrcLib()).find(
            LyricsQuery(title = "Zzqx Vrrplk Nonexistent Song 918273", artist = "Nobody At All 5512", durationMs = 123_000L)
        )

        assertThat(result).isNull()
    }

    @Test
    fun `live - YouTube Music gives line times for a catalogue song when signed out`() = runBlocking {
        assumeLive()
        val http = OkHttpClient()
        val videoId = "J7p4bzqLvCw" // The Weeknd - Blinding Lights (catalogue audio)
        val source = YouTubeMusicLyricsSource(
            lyricsBrowseId = { id ->
                YouTubeMusicParsers.parseRadio(YouTubeMusicApi(http).next(YouTubeMusicSession(), id)).lyricsBrowseId
            },
            lyricsPage = { browseId -> YouTubeMusicTimedLyricsApi(http).lyricsPage(browseId) },
        )

        val result = source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 202_000L, youTubeVideoId = videoId))

        assertThat(result).isNotNull()
        assertThat(result!!.hasSynced).isTrue()
        assertThat(result.syncedLrc).contains("]Yeah")
        assertThat(result.plain).contains("I've been tryna call")
    }

    @Test
    fun `live - YouTube Music still gives the text when a video has no line times`() = runBlocking {
        assumeLive()
        val http = OkHttpClient()
        val videoId = "4NRXx6U8ABQ" // The Weeknd - Blinding Lights (official video)
        val source = YouTubeMusicLyricsSource(
            lyricsBrowseId = { id ->
                YouTubeMusicParsers.parseRadio(YouTubeMusicApi(http).next(YouTubeMusicSession(), id)).lyricsBrowseId
            },
            lyricsPage = { browseId -> YouTubeMusicTimedLyricsApi(http).lyricsPage(browseId) },
        )

        val result = source.find(LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 262_000L, youTubeVideoId = videoId))

        assertThat(result).isNotNull()
        assertThat(result!!.plain).contains("I've been tryna call")
    }
}
