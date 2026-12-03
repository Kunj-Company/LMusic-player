package com.twilighty.lmusic.data.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OfflineSongFilterTest {

    private fun song(id: String, uri: String, path: String = "") =
        Song.emptySong().copy(id = id, title = "Song $id", contentUriString = uri, path = path)

    private val added = song("1", "content://media/external/audio/media/1", "/storage/emulated/0/Music/a.mp3")
    private val youTubeDownload = song(
        "2",
        "content://media/external/audio/media/2",
        "/storage/emulated/0/Music/LMusic/YouTube Music/b.opus"
    )
    private val jioSaavnDownload = song(
        "3",
        "content://media/external/audio/media/3",
        "/storage/emulated/0/Music/LMusic/JioSaavn/c.m4a"
    )
    private val fileUri = song("4", "file:///storage/emulated/0/Music/d.flac")
    private val plainPath = song("5", "/storage/emulated/0/Music/e.mp3")

    private val ytStream = song("-6", "ytmusic://track/dQw4w9WgXcQ")
    private val jioStream = song("-7", "jiosaavn://track/abc123")
    private val telegram = song("-8", "telegram://123/456").copy(telegramFileId = 456, telegramChatId = 123L)
    private val netease = song("-9", "netease://789")
    private val qq = song("-10", "qqmusic://m")
    private val navidrome = song("-11", "navidrome://x")
    private val jellyfin = song("-12", "jellyfin://y")
    private val gdrive = song("-13", "gdrive://z").copy(gdriveFileId = "z")
    private val proxy = song("-14", "http://127.0.0.1:41234/ytmusic/dQw4w9WgXcQ")
    private val web = song("-15", "https://example.com/song.mp3")
    private val jellyfinById = song("-16", "content://media/external/audio/media/16").copy(jellyfinId = "j")
    private val empty = song("-17", "")

    private val local = listOf(added, youTubeDownload, jioSaavnDownload, fileUri, plainPath)
    private val cloud = listOf(
        ytStream, jioStream, telegram, netease, qq, navidrome, jellyfin, gdrive, proxy, web, jellyfinById, empty
    )

    @Test
    fun `added files and downloads are playable offline`() {
        local.forEach { assertTrue(it.isPlayableOffline, it.id) }
    }

    @Test
    fun `streams, cloud ids and web urls are not playable offline`() {
        cloud.forEach { assertFalse(it.isPlayableOffline, it.id) }
    }

    @Test
    fun `filter keeps only local songs in their order`() {
        val mixed = listOf(ytStream, added, jioStream, youTubeDownload, telegram, jioSaavnDownload, proxy)
        assertEquals(listOf(added, youTubeDownload, jioSaavnDownload), OfflineSongFilter.filter(mixed))
    }

    @Test
    fun `an all-cloud list gives an empty mix instead of falling back`() {
        assertEquals(emptyList<Song>(), OfflineSongFilter.filter(cloud))
    }
}
