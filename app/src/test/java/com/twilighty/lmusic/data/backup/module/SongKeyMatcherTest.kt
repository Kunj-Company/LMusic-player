package com.twilighty.lmusic.data.backup.module

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SongKeyMatcherTest {

    private fun key(title: String, artist: String = "Artist", album: String = "Album", duration: Long = 200_000, path: String = "") =
        BackupSongKey(title, artist, album, duration, path)

    @Test
    fun `empty library keeps backup ids`() {
        val remap = SongKeyMatcher.buildRemap(mapOf("10" to key("Song")), emptyList())
        assertTrue(remap.isEmpty())
    }

    @Test
    fun `same id and same song needs no change`() {
        val remap = SongKeyMatcher.buildRemap(
            mapOf("10" to key("Song")),
            listOf(CurrentSongKey("10", key("song ")))
        )
        assertTrue(remap.isEmpty())
    }

    @Test
    fun `song found under a new id by path`() {
        val remap = SongKeyMatcher.buildRemap(
            mapOf("10" to key("Song", path = "/music/a.mp3")),
            listOf(CurrentSongKey("99", key("Song", artist = "Other tag", path = "/music/a.mp3")))
        )
        assertEquals(mapOf("10" to "99"), remap)
    }

    @Test
    fun `song found under a new id by title and artist, disambiguated by duration`() {
        val remap = SongKeyMatcher.buildRemap(
            mapOf("10" to key("Song", album = "Live", duration = 180_000)),
            listOf(
                CurrentSongKey("20", key("Song", album = "Studio", duration = 240_000)),
                CurrentSongKey("21", key("Song", album = "Studio 2", duration = 181_000))
            )
        )
        assertEquals("21", remap["10"])
    }

    @Test
    fun `id now used by a different song is dropped`() {
        val remap = SongKeyMatcher.buildRemap(
            mapOf("10" to key("Old song")),
            listOf(CurrentSongKey("10", key("Something else")))
        )
        assertTrue(remap.containsKey("10"))
        assertNull(remap["10"])
    }

    @Test
    fun `song missing from this library keeps its id`() {
        val remap = SongKeyMatcher.buildRemap(
            mapOf("10" to key("Not scanned yet")),
            listOf(CurrentSongKey("11", key("Another")))
        )
        assertFalse(remap.containsKey("10"))
    }

    @Test
    fun `remapper resolves through the mapping and passes unknown ids through`() {
        val remapper = RestoreSongIdRemapper()
        remapper.set(mapOf("1" to "2", "3" to null))
        assertEquals("2", remapper.resolve("1"))
        assertNull(remapper.resolve("3"))
        assertEquals("-7000000001", remapper.resolve("-7000000001"))
        remapper.clear()
        assertEquals("1", remapper.resolve("1"))
    }
}
