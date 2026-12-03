package com.twilighty.lmusic.data.backup.module

import com.google.gson.Gson
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.data.database.AlbumEntity
import com.twilighty.lmusic.data.database.ArtistEntity
import com.twilighty.lmusic.data.database.EngagementDao
import com.twilighty.lmusic.data.database.FavoritesDao
import com.twilighty.lmusic.data.database.LyricsDao
import com.twilighty.lmusic.data.database.MusicDao
import com.twilighty.lmusic.data.database.SongArtistCrossRef
import com.twilighty.lmusic.data.database.SongEntity
import com.twilighty.lmusic.data.database.SourceType
import com.twilighty.lmusic.data.stats.PlaybackStatsRepository
import com.twilighty.lmusic.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One streamed song row. Only YouTube Music and JioSaavn songs are kept: their ids come from the
 * track id, they play signed out, and the app creates the row only on first play, so a fresh
 * install would otherwise have stats and favorites pointing at songs that don't exist.
 * Other cloud sources (Telegram, Drive, Netease, QQ, Navidrome, Jellyfin) need their own sign-in
 * and service tables and come back when that service syncs again.
 */
data class StreamedSongBackupEntry(
    val id: Long = 0L,
    val title: String = "",
    val artistName: String = "",
    val artistId: Long = 0L,
    val albumArtist: String? = null,
    val albumName: String = "",
    val albumId: Long = 0L,
    val contentUriString: String = "",
    val albumArtUriString: String? = null,
    val duration: Long = 0L,
    val genre: String? = null,
    val parentDirectoryPath: String = "",
    val year: Int = 0,
    val dateAdded: Long = 0L,
    val mimeType: String? = null,
    val bitrate: Int? = null,
    val sampleRate: Int? = null,
    val sourceType: Int = SourceType.LOCAL
)

data class SongLibraryBackupPayload(
    val streamedSongs: List<StreamedSongBackupEntry>? = null,
    /** Local songs referenced by stats, history, skips, favorites or lyrics. Key = song id in the backup. */
    val localSongKeys: Map<String, BackupSongKey>? = null
)

private data class SongLibrarySnapshot(val streamedSongIds: List<Long>? = null)

@Singleton
class SongLibraryModuleHandler @Inject constructor(
    private val musicDao: MusicDao,
    private val engagementDao: EngagementDao,
    private val favoritesDao: FavoritesDao,
    private val lyricsDao: LyricsDao,
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val remapper: RestoreSongIdRemapper,
    @BackupGson private val gson: Gson
) : BackupModuleHandler {

    override val section = BackupSection.SONG_LIBRARY

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(buildPayload())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        buildPayload().let { it.streamedSongs.orEmpty().size + it.localSongKeys.orEmpty().size }
    }

    override suspend fun snapshot(): String = withContext(Dispatchers.IO) {
        val ids = musicDao.getAllSongsList().filter { it.sourceType in STREAMED_SOURCES }.map { it.id }
        gson.toJson(SongLibrarySnapshot(ids))
    }

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val parsed = gson.fromJson(payload, SongLibraryBackupPayload::class.java) ?: SongLibraryBackupPayload()
        val allSongs = musicDao.getAllSongsList()
        insertStreamedSongs(parsed.streamedSongs.orEmpty(), existingIds = allSongs.mapTo(HashSet()) { it.id })

        val library = allSongs.filter { it.sourceType == SourceType.LOCAL }.map { song ->
            CurrentSongKey(song.id.toString(), song.toKey())
        }
        remapper.set(SongKeyMatcher.buildRemap(parsed.localSongKeys.orEmpty(), library))
    }

    override suspend fun rollback(snapshot: String) = withContext(Dispatchers.IO) {
        remapper.clear()
        val keep = runCatching { gson.fromJson(snapshot, SongLibrarySnapshot::class.java) }
            .getOrNull()?.streamedSongIds.orEmpty().toHashSet()
        val added = musicDao.getAllSongsList()
            .filter { it.sourceType in STREAMED_SOURCES && it.id !in keep }
            .map { it.id }
        added.chunked(500).forEach { chunk ->
            musicDao.deleteCrossRefsBySongIds(chunk)
            musicDao.deleteSongsByIds(chunk)
        }
    }

    override suspend fun onRestoreFinished() {
        remapper.clear()
    }

    private suspend fun buildPayload(): SongLibraryBackupPayload {
        val allSongs = musicDao.getAllSongsList()
        val streamed = allSongs.filter { it.sourceType in STREAMED_SOURCES }.map { it.toBackupEntry() }

        val referenced = HashSet<String>()
        engagementDao.getAllEngagements().mapTo(referenced) { it.songId }
        favoritesDao.getAllFavoritesOnce().mapTo(referenced) { it.songId.toString() }
        lyricsDao.getAll().mapTo(referenced) { it.songId.toString() }
        playbackStatsRepository.exportEventsForBackup().mapTo(referenced) { it.songId }
        playbackStatsRepository.loadSkipEvents().mapTo(referenced) { it.songId }

        val localKeys = allSongs.asSequence()
            .filter { it.sourceType == SourceType.LOCAL && it.id.toString() in referenced }
            .associate { it.id.toString() to it.toKey() }

        return SongLibraryBackupPayload(streamedSongs = streamed, localSongKeys = localKeys)
    }

    private suspend fun insertStreamedSongs(entries: List<StreamedSongBackupEntry>, existingIds: Set<Long>) {
        val favoriteIds = favoritesDao.getAllFavoritesOnce().filter { it.isFavorite }.mapTo(HashSet()) { it.songId }
        val songs = entries.asSequence()
            .filter { it.sourceType in STREAMED_SOURCES && it.id != 0L && it.contentUriString.isNotBlank() }
            .filter { it.id !in existingIds } // rows already here keep their current data
            .distinctBy { it.id }
            .map { it.toEntity(isFavorite = it.id in favoriteIds) }
            .toList()
        if (songs.isEmpty()) return

        musicDao.insertArtistsIgnoreConflicts(
            songs.distinctBy { it.artistId }.map { ArtistEntity(id = it.artistId, name = it.artistName, trackCount = 0) }
        )
        musicDao.insertAlbumsIgnoreConflicts(
            songs.distinctBy { it.albumId }.map { song ->
                AlbumEntity(
                    id = song.albumId,
                    title = song.albumName,
                    artistName = song.albumArtist ?: song.artistName,
                    artistId = song.artistId,
                    albumArtUriString = song.albumArtUriString,
                    songCount = 0,
                    dateAdded = song.dateAdded,
                    year = song.year
                )
            }
        )
        songs.chunked(500).forEach { musicDao.insertSongsIgnoreConflicts(it) }
        musicDao.insertSongArtistCrossRefs(
            songs.map { SongArtistCrossRef(songId = it.id, artistId = it.artistId, isPrimary = true) }
        )
    }

    companion object {
        val STREAMED_SOURCES = setOf(SourceType.YTMUSIC, SourceType.JIOSAAVN)
    }
}

internal fun SongEntity.toKey() = BackupSongKey(
    title = title,
    artist = artistName,
    album = albumName,
    durationMs = duration,
    path = filePath
)

internal fun SongEntity.toBackupEntry() = StreamedSongBackupEntry(
    id = id,
    title = title,
    artistName = artistName,
    artistId = artistId,
    albumArtist = albumArtist,
    albumName = albumName,
    albumId = albumId,
    contentUriString = contentUriString,
    albumArtUriString = albumArtUriString,
    duration = duration,
    genre = genre,
    parentDirectoryPath = parentDirectoryPath,
    year = year,
    dateAdded = dateAdded,
    mimeType = mimeType,
    bitrate = bitrate,
    sampleRate = sampleRate,
    sourceType = sourceType
)

internal fun StreamedSongBackupEntry.toEntity(isFavorite: Boolean) = SongEntity(
    id = id,
    title = title,
    artistName = artistName,
    artistId = artistId,
    albumArtist = albumArtist,
    albumName = albumName,
    albumId = albumId,
    contentUriString = contentUriString,
    albumArtUriString = albumArtUriString,
    duration = duration,
    genre = genre,
    filePath = "",
    parentDirectoryPath = parentDirectoryPath,
    isFavorite = isFavorite,
    year = year,
    dateAdded = dateAdded,
    mimeType = mimeType,
    bitrate = bitrate,
    sampleRate = sampleRate,
    sourceType = SourceType.fromContentUri(contentUriString).takeIf { it != SourceType.LOCAL } ?: sourceType
)
