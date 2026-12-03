package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class YouTubeMusicLyricsSourceTest {

    private val timedPage = """
        {"contents":{"elementRenderer":{"newElement":{"type":{"componentType":{"model":{"timedLyricsModel":{"lyricsData":{
          "timedLyricsData":[
            {"lyricLine":"♪","cueRange":{"startTimeMilliseconds":"0","endTimeMilliseconds":"13520","metadata":{"id":"0"}}},
            {"lyricLine":"Yeah","cueRange":{"startTimeMilliseconds":"13520","endTimeMilliseconds":"16240","metadata":{"id":"1"}}}
          ],"sourceMessage":"Source: Musixmatch"}}}}}}}}}
    """.trimIndent()

    private val query = LyricsQuery("Blinding Lights", "The Weeknd", durationMs = 202_000L, youTubeVideoId = "J7p4bzqLvCw")

    @Test
    fun `timed lines come back as LRC`() = runTest {
        val asked = mutableListOf<String>()
        val source = YouTubeMusicLyricsSource(
            lyricsBrowseId = { videoId -> asked += videoId; "MPLYt_abc" },
            lyricsPage = { browseId -> asked += browseId; timedPage },
        )

        val result = source.find(query)

        assertThat(asked).containsExactly("J7p4bzqLvCw", "MPLYt_abc").inOrder()
        assertThat(result!!.syncedLrc).isEqualTo("[00:00.00]♪\n[00:13.52]Yeah")
        assertThat(result.plain).isEqualTo("Yeah")
        assertThat(result.source).isEqualTo("ytmusic")
    }

    @Test
    fun `a song without a lyrics page asks for nothing more`() = runTest {
        var pages = 0
        val source = YouTubeMusicLyricsSource(lyricsBrowseId = { null }, lyricsPage = { pages++; timedPage })

        assertThat(source.find(query)).isNull()
        assertThat(pages).isEqualTo(0)
    }

    @Test
    fun `only YouTube songs are handled`() = runTest {
        val source = YouTubeMusicLyricsSource(lyricsBrowseId = { "MPLYt_abc" }, lyricsPage = { timedPage })
        val jioSaavnSong = LyricsQuery("Kesariya", "Pritam", durationMs = 268_000L, jioSaavnId = "abc123")

        assertThat(source.handles(query)).isTrue()
        assertThat(source.handles(jioSaavnSong)).isFalse()
        assertThat(source.find(jioSaavnSong)).isNull()
    }
}
