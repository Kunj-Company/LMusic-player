package com.twilighty.lmusic.data.ytmusic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Canned replies shaped like the mobile client's lyrics page (browse id MPLY…), cut down to what is read. */
class YouTubeMusicTimedLyricsParserTest {

    private fun page(lyricsData: String) = """
        {"responseContext":{"visitorData":"x"},
         "contents":{"elementRenderer":{"newElement":{"type":{"componentType":{"model":{
           "timedLyricsModel":{"lyricsData":$lyricsData,"context":{},"loggingDirectives":{}}}}}}}},
         "trackingParams":"abc"}
    """.trimIndent()

    private val timed = page(
        """
        {"timedLyricsData":[
          {"lyricLine":"♪","cueRange":{"startTimeMilliseconds":"0","endTimeMilliseconds":"13520","metadata":{"id":"0"}}},
          {"lyricLine":"Yeah","cueRange":{"startTimeMilliseconds":"13520","endTimeMilliseconds":"16240","metadata":{"id":"1"}}},
          {"lyricLine":"I've been tryna call","cueRange":{"startTimeMilliseconds":"27330","endTimeMilliseconds":"30100","metadata":{"id":"2"}}},
          {"lyricLine":"No, I can't sleep until I feel your touch\"","cueRange":{"startTimeMilliseconds":"190380","endTimeMilliseconds":"194670","metadata":{"id":"3"}}}
         ],
         "sourceMessage":"Source: Musixmatch","trackingParams":"t","timedLyricsCommand":{},"collectionKey":"lyrics_collection1"}
        """.trimIndent()
    )

    private val untimed = page(
        """
        {"timedLyricsData":[
          {"lyricLine":"Yeah"},
          {"lyricLine":"I've been tryna call"}
         ],
         "sourceMessage":"Source: LyricFind","staticLayout":true}
        """.trimIndent()
    )

    @Test
    fun `lines with cue ranges are timed lyrics`() {
        val lyrics = YouTubeMusicTimedLyricsParser.parse(timed)!!

        assertTrue(lyrics.isTimed)
        assertEquals(4, lyrics.timedLines.size)
        assertEquals(YouTubeMusicTimedLine(13_520L, "Yeah"), lyrics.timedLines[1])
        assertEquals(190_380L, lyrics.timedLines.last().startMs)
        assertEquals("Source: Musixmatch", lyrics.source)
    }

    @Test
    fun `timed lyrics convert to LRC with hundredths`() {
        val lrc = YouTubeMusicTimedLyricsParser.parse(timed)!!.toLrc()

        assertEquals(
            "[00:00.00]♪\n" +
                "[00:13.52]Yeah\n" +
                "[00:27.33]I've been tryna call\n" +
                "[03:10.38]No, I can't sleep until I feel your touch\"",
            lrc,
        )
    }

    @Test
    fun `the plain text leaves out the instrumental marker`() {
        val lyrics = YouTubeMusicTimedLyricsParser.parse(timed)!!

        assertEquals(listOf("Yeah", "I've been tryna call", "No, I can't sleep until I feel your touch\""), lyrics.plainLines)
    }

    @Test
    fun `a static page gives plain lines and no LRC`() {
        val lyrics = YouTubeMusicTimedLyricsParser.parse(untimed)!!

        assertFalse(lyrics.isTimed)
        assertNull(lyrics.toLrc())
        assertEquals(listOf("Yeah", "I've been tryna call"), lyrics.plainLines)
        assertEquals("Source: LyricFind", lyrics.source)
    }

    @Test
    fun `a page where one line lacks a time is treated as plain`() {
        val mixed = page(
            """
            {"timedLyricsData":[
              {"lyricLine":"One","cueRange":{"startTimeMilliseconds":"1000","endTimeMilliseconds":"2000"}},
              {"lyricLine":"Two"}
             ]}
            """.trimIndent()
        )

        val lyrics = YouTubeMusicTimedLyricsParser.parse(mixed)!!

        assertFalse(lyrics.isTimed)
        assertEquals(listOf("One", "Two"), lyrics.plainLines)
    }

    @Test
    fun `pages without lyrics give null`() {
        assertNull(YouTubeMusicTimedLyricsParser.parse("""{"contents":{"messageRenderer":{"text":{"runs":[{"text":"Lyrics not available"}]}}}}"""))
        assertNull(YouTubeMusicTimedLyricsParser.parse(page("""{"timedLyricsData":[]}""")))
        assertNull(YouTubeMusicTimedLyricsParser.parse(page("""{"timedLyricsData":[{"lyricLine":"♪"}]}""")))
        assertNull(YouTubeMusicTimedLyricsParser.parse("not json"))
        assertNull(YouTubeMusicTimedLyricsParser.parse(""))
    }

    @Test
    fun `a song longer than an hour keeps counting minutes`() {
        val lyrics = YouTubeMusicTimedLyrics(
            timedLines = listOf(YouTubeMusicTimedLine(3_725_990L, "Late line")),
            plainLines = listOf("Late line"),
        )

        assertEquals("[62:05.99]Late line", lyrics.toLrc())
    }
}
