package com.twilighty.lmusic.data.backup.module

import com.google.gson.GsonBuilder
import com.twilighty.lmusic.data.database.EngagementDao
import com.twilighty.lmusic.data.database.FavoritesDao
import com.twilighty.lmusic.data.database.FavoritesEntity
import com.twilighty.lmusic.data.database.LyricsDao
import com.twilighty.lmusic.data.database.MusicDao
import com.twilighty.lmusic.data.database.SongEngagementEntity
import com.twilighty.lmusic.data.database.SongEntity
import com.twilighty.lmusic.data.database.SourceType
import com.twilighty.lmusic.data.stats.PlaybackStatsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SongLibraryModuleHandlerTest {

    private val gson = GsonBuilder().serializeNulls().create()
    private val musicDao: MusicDao = mockk(relaxed = true)
    private val engagementDao: EngagementDao = mockk(relaxed = true)
    private val favoritesDao: FavoritesDao = mockk(relaxed = true)
    private val lyricsDao: LyricsDao = mockk(relaxed = true)
    private val stats: PlaybackStatsRepository = mockk(relaxed = true)
    private val remapper = RestoreSongIdRemapper()
    private val handler = SongLibraryModuleHandler(musicDao, engagementDao, favoritesDao, lyricsDao, stats, remapper, gson)

    private fun song(id: Long, title: String, uri: String, source: Int, path: String = "") = SongEntity(
        id = id, title = title, artistName = "Artist", artistId = -5L, albumName = "Album", albumId = -6L,
        contentUriString = uri, albumArtUriString = null, duration = 200_000, genre = null,
        filePath = path, parentDirectoryPath = "", sourceType = source
    )

    private val ytSong = song(-7_000_000_123L, "Streamed", "ytmusic://track/abc", SourceType.YTMUSIC)
    private val localPlayed = song(42L, "Local hit", "content://media/42", SourceType.LOCAL, "/Music/hit.mp3")
    private val localUnplayed = song(43L, "Never played", "content://media/43", SourceType.LOCAL)

    @Test
    fun `round trip re-creates streamed songs and remaps local stats ids`() = runTest {
        coEvery { musicDao.getAllSongsList() } returns listOf(ytSong, localPlayed, localUnplayed)
        coEvery { engagementDao.getAllEngagements() } returns listOf(SongEngagementEntity(songId = "42", playCount = 5))
        coEvery { stats.exportEventsForBackup() } returns emptyList()
        coEvery { stats.loadSkipEvents() } returns emptyList()

        val payload = handler.export()
        assertTrue(payload.contains("ytmusic://track/abc"))
        assertTrue(payload.contains("Local hit"))
        assertFalse(payload.contains("Never played"), "only songs referenced by user data are keyed")

        // New phone: the streamed row is missing and the local song has a different MediaStore id.
        val moved = localPlayed.copy(id = 900L)
        coEvery { musicDao.getAllSongsList() } returns listOf(moved)
        coEvery { favoritesDao.getAllFavoritesOnce() } returns listOf(FavoritesEntity(songId = ytSong.id))
        val inserted = slot<List<SongEntity>>()
        coEvery { musicDao.insertSongsIgnoreConflicts(capture(inserted)) } returns listOf(1L)

        handler.restore(payload)

        assertEquals(listOf(ytSong.id), inserted.captured.map { it.id })
        assertEquals(SourceType.YTMUSIC, inserted.captured.single().sourceType)
        assertTrue(inserted.captured.single().isFavorite)
        coVerify { musicDao.insertAlbumsIgnoreConflicts(any()) }
        coVerify { musicDao.insertArtistsIgnoreConflicts(any()) }
        assertEquals("900", remapper.resolve("42"))

        // Stats restored in the same run follow the song.
        val engagementHandler = EngagementStatsModuleHandler(engagementDao, gson, remapper)
        engagementHandler.restore("""[{"songId":"42","playCount":5},{"songId":"${ytSong.id}","playCount":2}]""")
        coVerify {
            engagementDao.replaceAll(match { list -> list.map { it.songId }.toSet() == setOf("900", ytSong.id.toString()) })
        }

        handler.onRestoreFinished()
        assertEquals("42", remapper.resolve("42"))
    }

    @Test
    fun `existing streamed rows are left alone`() = runTest {
        coEvery { musicDao.getAllSongsList() } returns listOf(ytSong)
        val payload = gson.toJson(SongLibraryBackupPayload(streamedSongs = listOf(ytSong.toBackupEntry())))

        handler.restore(payload)

        coVerify(exactly = 0) { musicDao.insertSongsIgnoreConflicts(any()) }
    }

    @Test
    fun `rollback removes only streamed rows the restore added`() = runTest {
        coEvery { musicDao.getAllSongsList() } returns listOf(ytSong)
        val snapshot = handler.snapshot()
        val added = ytSong.copy(id = -7_000_000_999L)
        coEvery { musicDao.getAllSongsList() } returns listOf(ytSong, added, localPlayed)
        remapper.set(mapOf("42" to "900"))

        handler.rollback(snapshot)

        coVerify { musicDao.deleteSongsByIds(listOf(added.id)) }
        assertEquals("42", remapper.resolve("42"))
    }

    @Test
    fun `rollback of stats keeps snapshot ids even while a mapping is active`() = runTest {
        remapper.set(mapOf("42" to "900"))
        val engagementHandler = EngagementStatsModuleHandler(engagementDao, gson, remapper)

        engagementHandler.rollback("""[{"songId":"42","playCount":1}]""")

        coVerify { engagementDao.replaceAll(match { it.single().songId == "42" }) }
    }
}
