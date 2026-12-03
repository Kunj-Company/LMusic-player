package com.twilighty.lmusic.presentation.ytmusic

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.data.model.SearchFilterType
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicItemKind
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicLibrary
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicPlaylist
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicRepository
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicTrack
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicUris
import com.twilighty.lmusic.presentation.streaming.StreamingResultSection
import com.twilighty.lmusic.presentation.streaming.StreamingSearchResults
import com.twilighty.lmusic.presentation.streaming.StreamingSearchViewModel
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Backs the YouTube Music chip of the main Search screen. */
@HiltViewModel
class YouTubeMusicSearchViewModel @Inject constructor(
    private val repository: YouTubeMusicRepository,
    private val library: YouTubeMusicLibrary,
) : StreamingSearchViewModel<YouTubeMusicTrack, YouTubeMusicPlaylist>() {

    override suspend fun loadResults(query: String): List<StreamingResultSection<YouTubeMusicTrack, YouTubeMusicPlaylist>> {
        val linkedVideoId = YouTubeMusicUris.videoIdFromLink(query)
        val page = if (linkedVideoId != null) repository.trackPage(linkedVideoId) else repository.search(query)
        return page.shelves.map { StreamingResultSection(it.title, it.tracks, it.playlists) }
    }

    override suspend fun loadPage(collection: YouTubeMusicPlaylist): StreamingResultSection<YouTubeMusicTrack, YouTubeMusicPlaylist> {
        val page = when (collection.kind) {
            YouTubeMusicItemKind.ARTIST -> repository.artist(collection.playlistId)
            YouTubeMusicItemKind.ALBUM -> repository.album(collection.playlistId)
            YouTubeMusicItemKind.PLAYLIST -> repository.playlist(collection.playlistId)
        }
        return StreamingResultSection(
            title = page.title.orEmpty(),
            tracks = page.shelves.flatMap { it.tracks },
            collections = page.shelves.flatMap { it.playlists },
        )
    }

    override suspend fun loadSuggestions(query: String): List<String> = repository.searchSuggestions(query)

    override fun isLink(query: String): Boolean = YouTubeMusicUris.videoIdFromLink(query) != null

    override fun prepareQueue(tracks: List<YouTubeMusicTrack>, start: YouTubeMusicTrack) {
        library.remember(tracks)
        viewModelScope.launch { library.saveIfQueued(start.videoId) }
    }

    override fun saveForOptions(track: YouTubeMusicTrack) {
        library.remember(listOf(track))
        viewModelScope.launch { library.saveIfQueued(track.videoId) }
    }
}

/**
 * YouTube Music results for the main Search screen: songs in the same rows as library songs
 * (YouTube Music songs first, then plain YouTube videos), plus artists, albums and playlists.
 */
@Composable
fun YouTubeMusicSearchResults(
    query: String,
    typeFilter: SearchFilterType,
    onTypeFilterChange: (SearchFilterType) -> Unit,
    playerViewModel: PlayerViewModel,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (Song) -> Unit,
    onSuggestionPick: (String) -> Unit,
    onResultUsed: () -> Unit,
    onBusyChange: (Boolean) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    leadingItems: LazyListScope.() -> Unit = {},
    viewModel: YouTubeMusicSearchViewModel = hiltViewModel(),
) {
    StreamingSearchResults(
        query = query,
        viewModel = viewModel,
        serviceName = "YouTube Music",
        toSong = YouTubeMusicUris::toSong,
        typeFilter = typeFilter,
        onTypeFilterChange = onTypeFilterChange,
        playerViewModel = playerViewModel,
        currentPlayingSongId = currentPlayingSongId,
        isPlaying = isPlaying,
        onSongMoreOptionsClick = onSongMoreOptionsClick,
        onSuggestionPick = onSuggestionPick,
        onResultUsed = onResultUsed,
        onBusyChange = onBusyChange,
        contentPadding = contentPadding,
        modifier = modifier,
        leadingItems = leadingItems,
    )
}
