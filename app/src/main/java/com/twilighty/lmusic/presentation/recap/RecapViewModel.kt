package com.twilighty.lmusic.presentation.recap

import android.content.Context
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.twilighty.lmusic.data.model.Artist
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.repository.MusicRepository
import com.twilighty.lmusic.data.smart.SmartRepository
import com.twilighty.lmusic.data.stats.PlaybackStatsRepository
import com.twilighty.lmusic.data.stats.StatsTimeRange
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

data class RecapSongItem(
    val id: String,
    val title: String,
    val artist: String,
    val artUri: String?,
    val durationMs: Long,
    val plays: Int,
    /** The library song, when it is still there, so it can be played. */
    val song: Song?,
)

data class RecapArtistItem(val name: String, val imageUri: String?, val durationMs: Long, val plays: Int, val uniqueSongs: Int)

data class RecapAlbumItem(val name: String, val artist: String?, val artUri: String?, val durationMs: Long, val plays: Int, val uniqueSongs: Int)

data class RecapGenreItem(val name: String, val durationMs: Long, val share: Float)

data class RecapSkipItem(val song: RecapSongItem, val skips: Int)

/** Two colours taken from a cover, used for the story backgrounds. ARGB ints. */
data class RecapArtColors(val primary: Int, val secondary: Int)

/** Everything a recap shows. Built only when the user opens one, off the main thread. */
data class RecapData(
    val selection: RecapSelection,
    val startMillis: Long,
    val endMillis: Long,
    val startDate: LocalDate,
    val dayCount: Int,
    val totalDurationMs: Long,
    /** Listening in the period before; null for "All time". */
    val previousDurationMs: Long?,
    val plays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val topSongs: List<RecapSongItem>,
    val topArtists: List<RecapArtistItem>,
    val topAlbum: RecapAlbumItem?,
    val genres: List<RecapGenreItem>,
    val moods: Map<String, Float>?,
    val dayParts: Map<DayPart, Long>,
    val hourly: List<Long>,
    val peakHour: Int?,
    val personality: RecapPersonality?,
    val activeDays: Int,
    val activeDates: Set<LocalDate>,
    val longestStreak: RecapStreak?,
    val currentStreakDays: Int,
    val newSongCount: Int,
    val newArtistCount: Int,
    val discoveries: List<RecapSongItem>,
    val skipCount: Int,
    val startedCount: Int,
    val mostSkipped: List<RecapSkipItem>,
    val sources: List<RecapSourceShare>,
    val canGoEarlier: Boolean,
    val canGoLater: Boolean,
) {
    val changePercent: Int? get() = RecapAggregation.changePercent(totalDurationMs, previousDurationMs)
    val totalMinutes: Long get() = totalDurationMs / 60_000L
    val hasListening: Boolean get() = totalDurationMs > 0L && plays > 0
    /** Some listening, but not enough for most pages. */
    val isLowData: Boolean get() = plays < 5 || totalDurationMs < 10 * 60_000L
    val skipRate: Float get() = if (startedCount > 0) skipCount.toFloat() / startedCount else 0f

    /** Songs to queue for "Play top songs": the top songs that are still in the library. */
    val playableTopSongs: List<Song> get() = topSongs.mapNotNull { it.song }
}

sealed interface RecapUiState {
    data object Loading : RecapUiState
    data class Ready(val data: RecapData) : RecapUiState
    data object Failed : RecapUiState
}

@HiltViewModel
class RecapViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val musicRepository: MusicRepository,
    private val smartRepository: SmartRepository,
) : ViewModel() {

    private val _selection = MutableStateFlow(
        RecapSelection(RecapPeriod.fromRoute(savedStateHandle.get<String>("period")))
    )
    val selection: StateFlow<RecapSelection> = _selection.asStateFlow()

    private val _state = MutableStateFlow<RecapUiState>(RecapUiState.Loading)
    val state: StateFlow<RecapUiState> = _state.asStateFlow()

    /** Cover colours by art URI, filled in after the recap is shown. */
    private val _artColors = MutableStateFlow<Map<String, RecapArtColors>>(emptyMap())
    val artColors: StateFlow<Map<String, RecapArtColors>> = _artColors.asStateFlow()

    /** History, skips and library are read once; switching periods only re-aggregates. */
    private class Inputs(
        val events: List<PlaybackStatsRepository.PlaybackEvent>,
        val spans: List<Pair<String, RecapSpan>>,
        val skips: List<PlaybackStatsRepository.SkipEvent>,
        val songs: List<Song>,
        val songsById: Map<String, Song>,
        val artists: List<Artist>,
        val earliestMillis: Long?,
    )

    private val inputsMutex = Mutex()
    private var inputs: Inputs? = null
    private var loadJob: Job? = null
    private var colorJob: Job? = null

    init {
        load()
    }

    fun select(period: RecapPeriod) {
        if (period == _selection.value.period) return
        _selection.value = RecapSelection(period, 0)
        load()
    }

    fun earlier() {
        val current = _selection.value
        if (current.period == RecapPeriod.ALL) return
        _selection.value = current.copy(offset = current.offset + 1)
        load()
    }

    fun later() {
        val current = _selection.value
        if (current.offset <= 0) return
        _selection.value = current.copy(offset = current.offset - 1)
        load()
    }

    fun load() {
        val selection = _selection.value
        loadJob?.cancel()
        _state.value = RecapUiState.Loading
        loadJob = viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.Default) { build(selection, loadInputs()) } }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it else Timber.w(it, "Recap: failed to build") }
            _state.value = result.map { RecapUiState.Ready(it) as RecapUiState }.getOrDefault(RecapUiState.Failed)
            result.getOrNull()?.let { extractColors(it) }
        }
    }

    private suspend fun loadInputs(): Inputs = inputsMutex.withLock {
        inputs ?: withContext(Dispatchers.IO) {
            val events = playbackStatsRepository.exportEventsForBackup()
            val skips = playbackStatsRepository.loadSkipEvents()
            val songs = musicRepository.getAllSongsOnce()
            val artists = runCatching { musicRepository.getAllArtistsOnce() }.getOrDefault(emptyList())
            val spans = events.map { event ->
                val end = (event.endTimestamp ?: event.timestamp).coerceAtLeast(0L)
                val start = (event.startTimestamp ?: (end - event.durationMs)).coerceIn(0L, end)
                event.songId to RecapSpan(start, end)
            }
            Inputs(
                events = events,
                spans = spans,
                skips = skips,
                songs = songs,
                songsById = songs.associateBy { it.id },
                artists = artists,
                earliestMillis = spans.minOfOrNull { it.second.start },
            )
        }.also { inputs = it }
    }

    private suspend fun build(selection: RecapSelection, inputs: Inputs): RecapData {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val bounds = RecapAggregation.bounds(selection, now, zone, inputs.earliestMillis)

        val summary = playbackStatsRepository.buildSummaryFromEvents(
            range = StatsTimeRange.CUSTOM,
            songs = inputs.songs,
            nowMillis = now,
            allEvents = inputs.events,
            zoneId = zone,
            customStartMillis = bounds.start,
            customEndMillis = bounds.end,
            skipEvents = inputs.skips,
        )

        val allSpans = inputs.spans.map { it.second }
        val merged = RecapAggregation.clipAndMerge(allSpans, bounds.start, bounds.end)
        val previousDuration = if (bounds.previousStart != null && bounds.previousEnd != null) {
            RecapAggregation.totalDuration(RecapAggregation.clipAndMerge(allSpans, bounds.previousStart, bounds.previousEnd))
        } else null
        val hourly = RecapAggregation.hourlyTotals(merged, zone)
        val dayParts = RecapAggregation.dayPartTotals(hourly)
        val dates = RecapAggregation.activeDates(merged, zone)
        val today = LocalDate.now(zone)

        fun songItem(summarySong: PlaybackStatsRepository.SongPlaybackSummary) = RecapSongItem(
            id = summarySong.songId,
            title = summarySong.title,
            artist = summarySong.artist,
            artUri = summarySong.albumArtUri,
            durationMs = summarySong.totalDurationMs,
            plays = summarySong.playCount,
            song = inputs.songsById[summarySong.songId],
        )

        fun songItemById(id: String): RecapSongItem? {
            val song = inputs.songsById[id] ?: return null
            return RecapSongItem(
                id = id,
                title = song.title.ifBlank { song.path.substringAfterLast('/') },
                artist = song.displayArtist.ifBlank { song.artist },
                artUri = song.albumArtUriString,
                durationMs = 0L,
                plays = 0,
                song = song,
            )
        }

        val artistsByName = inputs.artists.associateBy { it.name.lowercase() }
        val topArtists = summary.topArtists
            .filter { it.artist.isNotBlank() && it.artist != UNKNOWN_ARTIST }
            .map { artist ->
                val library = artistsByName[artist.artist.lowercase()]
                val image = library?.customImageUri?.takeIf { it.isNotBlank() }
                    ?: library?.imageUrl?.takeIf { it.isNotBlank() }
                    ?: summary.songs.firstOrNull { it.artist.contains(artist.artist, ignoreCase = true) && !it.albumArtUri.isNullOrBlank() }?.albumArtUri
                RecapArtistItem(artist.artist, image, artist.totalDurationMs, artist.playCount, artist.uniqueSongs)
            }

        val topAlbum = summary.topAlbums.firstOrNull { it.album.isNotBlank() && it.album != UNKNOWN_ALBUM }?.let { album ->
            val albumArtist = inputs.songs.firstOrNull { it.album == album.album }?.let { it.albumArtist ?: it.displayArtist }
            RecapAlbumItem(album.album, albumArtist?.takeIf { it.isNotBlank() }, album.albumArtUri, album.totalDurationMs, album.playCount, album.uniqueSongs)
        }

        val total = summary.totalDurationMs.coerceAtLeast(1L)
        var genres = summary.topGenres
            .filter { it.genre.isNotBlank() && it.genre != UNKNOWN_GENRE }
            .map { RecapGenreItem(it.genre, it.totalDurationMs, it.totalDurationMs.toFloat() / total) }

        val smartOn = runCatching { smartRepository.isEnabled.first() }.getOrDefault(false)
        val moods = if (smartOn) runCatching {
            smartRepository.moodBreakdown(summary.songs.associate { it.songId to it.playCount })
        }.getOrNull()?.takeIf { it.isNotEmpty() } else null
        if (genres.isEmpty() && smartOn) {
            // No genre tags in the files: fall back to the on-device smart layer's guesses (names only).
            val smartGenres = runCatching { smartRepository.insights(StatsTimeRange.CUSTOM).topGenres.map { it.first } }
                .getOrNull().orEmpty()
            genres = smartGenres.take(5).map { RecapGenreItem(it, 0L, 0f) }
        }

        val durationBySong = HashMap<String, Long>()
        summary.songs.forEach { durationBySong[it.songId] = it.totalDurationMs }
        val sources = RecapAggregation.sourceShares(
            durationBySong.map { (id, ms) -> RecapAggregation.sourceOf(inputs.songsById[id]?.contentUriString) to ms }
        )

        val mostSkipped = RecapAggregation.mostSkipped(
            inputs.skips.map { it.songId to it.timestamp }, bounds.start, bounds.end
        ).mapNotNull { (id, count) -> songItemById(id)?.let { RecapSkipItem(it, count) } }

        val uniqueArtists = summary.songs.map { it.artist.lowercase() }.toSet().size
        val earlierBounds = RecapAggregation.canGoEarlier(selection, bounds, inputs.earliestMillis)

        return RecapData(
            selection = selection,
            startMillis = bounds.start,
            endMillis = bounds.end,
            startDate = bounds.startDate,
            dayCount = bounds.dayCount,
            totalDurationMs = summary.totalDurationMs,
            previousDurationMs = previousDuration,
            plays = summary.totalPlayCount,
            uniqueSongs = summary.uniqueSongs,
            uniqueArtists = uniqueArtists,
            topSongs = summary.songs.take(5).map(::songItem),
            topArtists = topArtists,
            topAlbum = topAlbum,
            genres = genres,
            moods = moods,
            dayParts = dayParts,
            hourly = hourly.toList(),
            peakHour = RecapAggregation.peakHour(hourly),
            personality = RecapAggregation.personality(
                plays = summary.totalPlayCount,
                uniqueSongs = summary.uniqueSongs,
                newSongCount = if (selection.period == RecapPeriod.ALL) 0 else summary.newSongCount,
                totalDurationMs = summary.totalDurationMs,
                topArtistDurationMs = topArtists.firstOrNull()?.durationMs ?: 0L,
                dayParts = dayParts,
            ),
            activeDays = dates.size,
            activeDates = dates,
            longestStreak = RecapAggregation.longestStreak(dates),
            currentStreakDays = if (selection.isCurrent) RecapAggregation.currentStreak(dates, today) else 0,
            newSongCount = summary.newSongCount,
            newArtistCount = summary.newArtistCount,
            discoveries = summary.newSongs.take(3).map(::songItem),
            skipCount = summary.skipCount,
            startedCount = summary.startedCount,
            mostSkipped = mostSkipped,
            sources = sources,
            canGoEarlier = earlierBounds,
            canGoLater = selection.period != RecapPeriod.ALL && selection.offset > 0,
        )
    }

    /** Pulls two colours from each cover the stories use. Runs after the recap is already on screen. */
    private fun extractColors(data: RecapData) {
        val uris = buildList {
            data.topSongs.take(2).forEach { add(it.artUri) }
            data.topArtists.take(1).forEach { add(it.imageUri) }
            add(data.topAlbum?.artUri)
            data.discoveries.take(1).forEach { add(it.artUri) }
            data.mostSkipped.take(1).forEach { add(it.song.artUri) }
        }.filterNotNull().filter { it.isNotBlank() && it !in _artColors.value }.distinct()
        if (uris.isEmpty()) return
        colorJob?.cancel()
        colorJob = viewModelScope.launch(Dispatchers.IO) {
            uris.forEach { uri ->
                val colors = runCatching { colorsFor(uri) }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .getOrNull() ?: return@forEach
                _artColors.update { it + (uri to colors) }
            }
        }
    }

    private suspend fun colorsFor(uri: String): RecapArtColors? {
        val request = ImageRequest.Builder(appContext)
            .data(uri)
            .size(128)
            .allowHardware(false)
            .build()
        val drawable = appContext.imageLoader.execute(request).drawable ?: return null
        val bitmap = drawable.toBitmap(128, 128)
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val primary = palette.darkVibrantSwatch?.rgb
            ?: palette.darkMutedSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: return null
        val secondary = palette.vibrantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: primary
        return RecapArtColors(primary, secondary)
    }

    private companion object {
        const val UNKNOWN_ARTIST = "Unknown Artist"
        const val UNKNOWN_ALBUM = "Unknown Album"
        const val UNKNOWN_GENRE = "Unknown Genre"
    }
}
