package com.twilighty.lmusic.presentation.jiosaavn

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.data.jiosaavn.JioSaavnCollection
import com.twilighty.lmusic.data.jiosaavn.JioSaavnItemKind
import com.twilighty.lmusic.data.jiosaavn.JioSaavnLibrary
import com.twilighty.lmusic.data.jiosaavn.JioSaavnRepository
import com.twilighty.lmusic.data.jiosaavn.JioSaavnTrack
import com.twilighty.lmusic.data.jiosaavn.JioSaavnUris
import com.twilighty.lmusic.data.model.SearchFilterType
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.presentation.streaming.StreamingResultSection
import com.twilighty.lmusic.presentation.streaming.StreamingSearchResults
import com.twilighty.lmusic.presentation.streaming.StreamingSearchViewModel
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Backs the JioSaavn chip of the main Search screen. */
@HiltViewModel
class JioSaavnSearchViewModel @Inject constructor(
    private val repository: JioSaavnRepository,
    private val library: JioSaavnLibrary,
) : StreamingSearchViewModel<JioSaavnTrack, JioSaavnCollection>() {

    override suspend fun loadResults(query: String): List<StreamingResultSection<JioSaavnTrack, JioSaavnCollection>> {
        val link = JioSaavnUris.linkFrom(query)
        if (link != null) {
            val page = repository.linkPage(link.first, link.second)
            return listOf(
                StreamingResultSection(
                    title = page.title.orEmpty(),
                    tracks = page.shelves.flatMap { it.tracks },
                    collections = page.shelves.flatMap { it.playlists },
                )
            )
        }
        return repository.search(query).map { StreamingResultSection(it.title, it.tracks, it.playlists) }
    }

    override suspend fun loadPage(collection: JioSaavnCollection): StreamingResultSection<JioSaavnTrack, JioSaavnCollection> {
        val page = when (collection.kind) {
            JioSaavnItemKind.ARTIST -> repository.artist(collection.id)
            JioSaavnItemKind.ALBUM -> repository.album(collection.id)
            JioSaavnItemKind.PLAYLIST -> repository.playlist(collection.id)
        }
        return StreamingResultSection(
            title = page.title.orEmpty(),
            tracks = page.shelves.flatMap { it.tracks },
            collections = page.shelves.flatMap { it.playlists },
        )
    }

    override suspend fun loadSuggestions(query: String): List<String> = repository.searchSuggestions(query)

    override fun isLink(query: String): Boolean = JioSaavnUris.linkFrom(query) != null

    override fun prepareQueue(tracks: List<JioSaavnTrack>, start: JioSaavnTrack) {
        library.remember(tracks)
        viewModelScope.launch { library.saveIfQueued(start.id) }
    }

    override fun saveForOptions(track: JioSaavnTrack) {
        library.remember(listOf(track))
        viewModelScope.launch { library.saveIfQueued(track.id) }
    }
}

/** JioSaavn results for the main Search screen: songs, artists, albums and playlists. */
@Composable
fun JioSaavnSearchResults(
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
    viewModel: JioSaavnSearchViewModel = hiltViewModel(),
) {
    StreamingSearchResults(
        query = query,
        viewModel = viewModel,
        serviceName = JioSaavnUris.SERVICE_NAME,
        toSong = JioSaavnUris::toSong,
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
