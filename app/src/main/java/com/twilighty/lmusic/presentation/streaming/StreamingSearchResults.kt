package com.twilighty.lmusic.presentation.streaming

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.material3.Text
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.SearchFilterType
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.stream.StreamingCollection
import com.twilighty.lmusic.data.stream.StreamingTrack
import com.twilighty.lmusic.presentation.components.subcomps.EnhancedSongListItem
import com.twilighty.lmusic.presentation.screens.search.components.SearchArtistBubble
import com.twilighty.lmusic.presentation.screens.search.components.SearchGutter
import com.twilighty.lmusic.presentation.screens.search.components.SearchMatch
import com.twilighty.lmusic.presentation.screens.search.components.SearchResultRow
import com.twilighty.lmusic.presentation.screens.search.components.SearchSectionTitle
import com.twilighty.lmusic.presentation.screens.search.components.SearchSuggestionRow
import com.twilighty.lmusic.presentation.screens.search.components.SearchTopResultCard
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuArt
import com.twilighty.lmusic.presentation.yuyu.YuyuAvatar
import com.twilighty.lmusic.presentation.yuyu.YuyuCallout
import com.twilighty.lmusic.presentation.yuyu.YuyuCoverCard
import com.twilighty.lmusic.presentation.yuyu.YuyuEmptyState
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuType
import com.twilighty.lmusic.utils.formatSongCount
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A titled group of results: songs, and the playlists, albums and artists that came with them. */
data class StreamingResultSection<T : StreamingTrack, C : StreamingCollection>(
    val title: String,
    val tracks: List<T> = emptyList(),
    val collections: List<C> = emptyList(),
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && collections.isEmpty()
}

/** A playlist, album or artist opened inside Search (back returns to the results). */
data class StreamingSearchPage<T : StreamingTrack, C : StreamingCollection>(
    val collection: C,
    val loading: Boolean = true,
    val content: StreamingResultSection<T, C>? = null,
    val error: String? = null,
) {
    val title: String get() = content?.title?.ifBlank { null } ?: collection.title
}

data class StreamingSearchState<T : StreamingTrack, C : StreamingCollection>(
    val query: String = "",
    val loading: Boolean = false,
    /** The query [sections] belong to; differs from [query] while a new search is loading. */
    val resultsQuery: String = "",
    val sections: List<StreamingResultSection<T, C>> = emptyList(),
    val error: String? = null,
    val suggestions: List<String> = emptyList(),
    val pages: List<StreamingSearchPage<T, C>> = emptyList(),
) {
    val page: StreamingSearchPage<T, C>? get() = pages.lastOrNull()
    val busy: Boolean get() = loading || page?.loading == true
}

/** Backs a streaming service's chip on the main Search screen. */
abstract class StreamingSearchViewModel<T : StreamingTrack, C : StreamingCollection> : ViewModel() {
    private val _state = MutableStateFlow(StreamingSearchState<T, C>())
    val state: StateFlow<StreamingSearchState<T, C>> = _state.asStateFlow()
    private var searchJob: Job? = null
    private var pageJob: Job? = null
    private var requestedQuery: String? = null

    protected abstract suspend fun loadResults(query: String): List<StreamingResultSection<T, C>>
    protected abstract suspend fun loadSuggestions(query: String): List<String>
    /** A playlist or album as its songs; an artist as songs plus albums and playlists. */
    protected abstract suspend fun loadPage(collection: C): StreamingResultSection<T, C>
    /** Pasted links get no suggestions. */
    protected abstract fun isLink(query: String): Boolean

    /** Queues the section like the service's screen does; each song is saved as it plays. */
    abstract fun prepareQueue(tracks: List<T>, start: T)

    /** The options sheet can add to playlists and like, which need the song saved first. */
    abstract fun saveForOptions(track: T)

    fun search(query: String, force: Boolean = false) {
        val trimmed = query.trim()
        if (!force && trimmed == requestedQuery) return
        requestedQuery = trimmed
        searchJob?.cancel()
        pageJob?.cancel()
        if (trimmed.isEmpty()) {
            _state.value = StreamingSearchState()
            return
        }
        // Old results stay on screen (under the progress bar) until the new ones arrive.
        _state.update { it.copy(query = trimmed, loading = true, error = null, pages = emptyList()) }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS) // the query changes with every keystroke
            if (!isLink(trimmed)) {
                launch {
                    val suggestions = runCatching { loadSuggestions(trimmed) }.getOrDefault(emptyList())
                    _state.update { state ->
                        state.copy(suggestions = suggestions.filterNot { it.equals(trimmed, ignoreCase = true) }.take(MAX_SUGGESTIONS))
                    }
                }
            } else {
                _state.update { it.copy(suggestions = emptyList()) }
            }
            runCatching { loadResults(trimmed) }
                .onSuccess { sections ->
                    _state.update {
                        it.copy(
                            loading = false,
                            resultsQuery = trimmed,
                            sections = sections.filterNot { section -> section.isEmpty },
                        )
                    }
                }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    _state.update {
                        it.copy(loading = false, resultsQuery = trimmed, sections = emptyList(), error = error.message.orEmpty())
                    }
                }
        }
    }

    fun retry() = search(requestedQuery.orEmpty(), force = true)

    fun openCollection(collection: C) {
        _state.update { it.copy(pages = it.pages + StreamingSearchPage(collection)) }
        loadTopPage()
    }

    fun retryPage() {
        _state.update { state ->
            val page = state.page ?: return
            state.copy(pages = state.pages.dropLast(1) + page.copy(loading = true, error = null))
        }
        loadTopPage()
    }

    /** Back from an open page; false when no page is open. */
    fun closePage(): Boolean {
        if (_state.value.pages.isEmpty()) return false
        pageJob?.cancel()
        _state.update { it.copy(pages = it.pages.dropLast(1)) }
        return true
    }

    private fun loadTopPage() {
        val collection = _state.value.page?.collection ?: return
        pageJob?.cancel()
        pageJob = viewModelScope.launch {
            val result = runCatching { loadPage(collection) }
            if (result.exceptionOrNull() is kotlinx.coroutines.CancellationException) return@launch
            _state.update { state ->
                val top = state.page
                if (top == null || top.collection.key != collection.key) return@update state
                val loaded = result.fold(
                    onSuccess = { top.copy(loading = false, content = it, error = null) },
                    onFailure = { top.copy(loading = false, error = it.message.orEmpty()) },
                )
                state.copy(pages = state.pages.dropLast(1) + loaded)
            }
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 400L
        const val MAX_SUGGESTIONS = 5
    }
}

/** Songs shown per section in the "All" view before "See all". */
private const val PREVIEW_SONGS = 5

/**
 * A streaming service's results for the main Search screen: songs in the same rows as library
 * songs, artists as round avatars, albums and playlists as covers. The type chips apply here too,
 * and a playlist, album or artist opens in place (back returns to the results).
 */
@Composable
fun <T : StreamingTrack, C : StreamingCollection> StreamingSearchResults(
    query: String,
    viewModel: StreamingSearchViewModel<T, C>,
    serviceName: String,
    toSong: (T) -> Song,
    typeFilter: SearchFilterType,
    onTypeFilterChange: (SearchFilterType) -> Unit,
    playerViewModel: PlayerViewModel,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (Song) -> Unit,
    onSuggestionPick: (String) -> Unit,
    /** Called when a result is played or opened: saves the query to history and hides the keyboard. */
    onResultUsed: () -> Unit,
    onBusyChange: (Boolean) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    leadingItems: LazyListScope.() -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(query) { viewModel.search(query) }
    LaunchedEffect(state.busy) { onBusyChange(state.busy) }
    BackHandler(enabled = state.page != null) { viewModel.closePage() }

    val page = state.page
    val listState = remember(page?.collection?.key) { androidx.compose.foundation.lazy.LazyListState() }
    val resultsListState = rememberLazyListState()

    val playTracks: (List<T>, T, String) -> Unit = { tracks, track, queueName ->
        viewModel.prepareQueue(tracks, track)
        playerViewModel.playSongs(tracks.map(toSong), toSong(track), queueName)
        onResultUsed()
    }
    val openCollection: (C) -> Unit = { collection ->
        viewModel.openCollection(collection)
        onResultUsed()
    }
    // Built here, not inside the list builder, so it is the same instance on every pass and the
    // rows that use it can skip.
    val moreOptions: (T) -> Unit = { track ->
        viewModel.saveForOptions(track)
        onSongMoreOptionsClick(toSong(track))
    }

    LazyColumn(
        state = if (page != null) listState else resultsListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        if (page != null) {
            streamingPageItems(
                page = page,
                toSong = toSong,
                currentPlayingSongId = currentPlayingSongId,
                isPlaying = isPlaying,
                onBack = { viewModel.closePage() },
                onRetry = { viewModel.retryPage() },
                onPlay = playTracks,
                onOpen = openCollection,
                onMoreOptions = moreOptions,
            )
            return@LazyColumn
        }

        if (state.suggestions.isNotEmpty()) {
            items(state.suggestions, key = { "stream_suggest_$it" }, contentType = { "suggestion" }) { suggestion ->
                SearchSuggestionRow(text = suggestion, onClick = { onSuggestionPick(suggestion) })
            }
        }

        leadingItems()

        if (state.error != null) {
            item(key = "stream_error", contentType = "callout") {
                YuyuCallout(
                    boldText = stringResource(R.string.search_rv_online_error_title, serviceName),
                    text = state.error.orEmpty().ifBlank { stringResource(R.string.search_rv_online_error_body) },
                    actionLabel = stringResource(R.string.search_rv_retry),
                    onAction = { viewModel.retry() },
                    modifier = Modifier.padding(horizontal = SearchGutter, vertical = 12.dp),
                )
            }
            return@LazyColumn
        }

        val sections = state.sections
        val allTracksBySection = sections.filter { it.tracks.isNotEmpty() }
        val collections = sections.flatMap { it.collections }.distinctBy { it.key }
        val artists = collections.filter { it.isArtist }
        val albums = collections.filter { it.isAlbum && !it.isArtist }
        val playlists = collections.filter { !it.isAlbum && !it.isArtist }

        val nothing = when (typeFilter) {
            SearchFilterType.ALL -> sections.isEmpty()
            SearchFilterType.SONGS -> allTracksBySection.isEmpty()
            SearchFilterType.ALBUMS -> albums.isEmpty()
            SearchFilterType.ARTISTS -> artists.isEmpty()
            SearchFilterType.PLAYLISTS -> playlists.isEmpty()
        }
        if (nothing) {
            if (!state.loading && state.resultsQuery == state.query && state.query.isNotEmpty()) {
                item(key = "stream_empty", contentType = "empty") {
                    YuyuEmptyState(
                        title = stringResource(R.string.search_rv_online_no_results, serviceName),
                        body = stringResource(R.string.search_rv_online_empty_body, serviceName),
                        icon = rememberVectorPainter(Icons.Rounded.Search),
                        modifier = Modifier.padding(horizontal = SearchGutter, vertical = 16.dp),
                    )
                }
            }
            return@LazyColumn
        }

        when (typeFilter) {
            SearchFilterType.ALL -> {
                val top = topStreamingResult(state.resultsQuery, sections, artists, albums)
                if (top != null) {
                    item(key = "stream_top", contentType = "top") {
                        SearchSectionTitle(stringResource(R.string.search_rv_top_result))
                        when (top) {
                            is StreamingTop.Collection -> SearchTopResultCard(
                                title = top.collection.title,
                                typeLabel = collectionTypeLabel(top.collection),
                                art = { CollectionArt(top.collection, 96.dp) },
                                onClick = { openCollection(top.collection) },
                                onPlay = null,
                            )
                            is StreamingTop.Track -> SearchTopResultCard(
                                title = top.track.title,
                                typeLabel = listOf(stringResource(R.string.search_rv_type_song), top.track.artist)
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                art = { YuyuArt(model = top.track.thumbnailUrl, title = top.track.title, size = 96.dp, shape = YuyuShapes.lg) },
                                onClick = { playTracks(top.section.tracks, top.track, top.section.title.ifBlank { serviceName }) },
                                onPlay = { playTracks(top.section.tracks, top.track, top.section.title.ifBlank { serviceName }) },
                            )
                        }
                    }
                }
                allTracksBySection.forEachIndexed { index, section ->
                    val more = section.tracks.size > PREVIEW_SONGS
                    item(key = "stream_songs_header_$index", contentType = "header") {
                        SearchSectionTitle(
                            title = section.title.ifBlank { stringResource(R.string.search_rv_section_songs) },
                            actionLabel = if (more) stringResource(R.string.search_rv_see_all) else null,
                            onAction = if (more) ({ onTypeFilterChange(SearchFilterType.SONGS) }) else null,
                        )
                    }
                    trackItems(
                        keyPrefix = "stream_s${index}",
                        tracks = section.tracks.distinctBy { it.key }.take(PREVIEW_SONGS),
                        queue = section.tracks,
                        queueName = section.title.ifBlank { serviceName },
                        toSong = toSong,
                        currentPlayingSongId = currentPlayingSongId,
                        isPlaying = isPlaying,
                        onPlay = playTracks,
                        onMoreOptions = moreOptions,
                    )
                }
                collectionRow("stream_artists", R.string.search_rv_section_artists, artists, SearchFilterType.ARTISTS, onTypeFilterChange, openCollection)
                collectionRow("stream_albums", R.string.search_rv_section_albums, albums, SearchFilterType.ALBUMS, onTypeFilterChange, openCollection)
                collectionRow("stream_playlists", R.string.search_rv_section_playlists, playlists, SearchFilterType.PLAYLISTS, onTypeFilterChange, openCollection)
            }
            SearchFilterType.SONGS -> allTracksBySection.forEachIndexed { index, section ->
                item(key = "stream_songs_header_$index", contentType = "header") {
                    SearchSectionTitle(section.title.ifBlank { stringResource(R.string.search_rv_section_songs) })
                }
                trackItems(
                    keyPrefix = "stream_s${index}",
                    tracks = section.tracks.distinctBy { it.key },
                    queue = section.tracks,
                    queueName = section.title.ifBlank { serviceName },
                    toSong = toSong,
                    currentPlayingSongId = currentPlayingSongId,
                    isPlaying = isPlaying,
                    onPlay = playTracks,
                    onMoreOptions = moreOptions,
                )
            }
            SearchFilterType.ALBUMS -> collectionList("stream_albums", albums, openCollection)
            SearchFilterType.ARTISTS -> collectionList("stream_artists", artists, openCollection)
            SearchFilterType.PLAYLISTS -> collectionList("stream_playlists", playlists, openCollection)
        }
    }
}

private sealed interface StreamingTop<T : StreamingTrack, C : StreamingCollection> {
    data class Track<T : StreamingTrack, C : StreamingCollection>(val track: T, val section: StreamingResultSection<T, C>) : StreamingTop<T, C>
    data class Collection<T : StreamingTrack, C : StreamingCollection>(val collection: C) : StreamingTop<T, C>
}

/** Best exact or prefix title match: an artist first, then an album, then a song. */
private fun <T : StreamingTrack, C : StreamingCollection> topStreamingResult(
    query: String,
    sections: List<StreamingResultSection<T, C>>,
    artists: List<C>,
    albums: List<C>,
): StreamingTop<T, C>? {
    if (query.isBlank()) return null
    val candidates = buildList<Triple<Int, Int, StreamingTop<T, C>>> {
        artists.forEach { a -> SearchMatch.rank(query, a.title)?.let { add(Triple(it, 0, StreamingTop.Collection(a))) } }
        albums.forEach { a -> SearchMatch.rank(query, a.title)?.let { add(Triple(it, 1, StreamingTop.Collection(a))) } }
        sections.forEach { section ->
            section.tracks.forEach { t -> SearchMatch.rank(query, t.title)?.let { add(Triple(it, 2, StreamingTop.Track(t, section))) } }
        }
    }
    return candidates.minWithOrNull(compareBy<Triple<Int, Int, StreamingTop<T, C>>>({ it.first }, { it.second }))?.third
}

@Composable
private fun collectionTypeLabel(collection: StreamingCollection): String {
    val type = when {
        collection.isArtist -> stringResource(R.string.search_rv_type_artist)
        collection.isAlbum -> stringResource(R.string.search_rv_type_album)
        else -> stringResource(R.string.search_rv_type_playlist)
    }
    return listOf(type, collection.subtitle).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun CollectionArt(collection: StreamingCollection, size: androidx.compose.ui.unit.Dp) {
    if (collection.isArtist) {
        YuyuAvatar(model = collection.thumbnailUrl, name = collection.title, size = size)
    } else {
        YuyuArt(model = collection.thumbnailUrl, title = collection.title, size = size, shape = YuyuShapes.md)
    }
}

private fun <T : StreamingTrack> LazyListScope.trackItems(
    keyPrefix: String,
    tracks: List<T>,
    queue: List<T>,
    queueName: String,
    toSong: (T) -> Song,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onPlay: (List<T>, T, String) -> Unit,
    onMoreOptions: (T) -> Unit,
) {
    items(tracks, key = { "${keyPrefix}_${it.key}" }, contentType = { "song" }) { track ->
        val song = remember(track) { toSong(track) }
        EnhancedSongListItem(
            modifier = Modifier.padding(horizontal = SearchGutter, vertical = 2.dp),
            song = song,
            // Only the current row is told about play/pause, so the other rows skip when it toggles.
            isPlaying = isPlaying && currentPlayingSongId == song.id,
            isCurrentSong = currentPlayingSongId == song.id,
            onMoreOptionsClick = { onMoreOptions(track) },
            onClick = { onPlay(queue, track, queueName) },
        )
    }
}

private fun <C : StreamingCollection> LazyListScope.collectionRow(
    key: String,
    titleRes: Int,
    collections: List<C>,
    type: SearchFilterType,
    onSeeAll: (SearchFilterType) -> Unit,
    onOpen: (C) -> Unit,
) {
    if (collections.isEmpty()) return
    item(key = key, contentType = "collection_row") {
        Column {
            SearchSectionTitle(
                title = stringResource(titleRes),
                actionLabel = stringResource(R.string.search_rv_see_all),
                onAction = { onSeeAll(type) },
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = SearchGutter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(collections, key = { it.key }) { collection ->
                    if (collection.isArtist) {
                        SearchArtistBubble(
                            name = collection.title,
                            imageModel = collection.thumbnailUrl,
                            meta = collection.subtitle,
                            onClick = { onOpen(collection) },
                        )
                    } else {
                        YuyuCoverCard(
                            artModel = collection.thumbnailUrl,
                            artKey = collection.title,
                            title = collection.title,
                            meta = collection.subtitle,
                            onClick = { onOpen(collection) },
                            size = 140.dp,
                        )
                    }
                }
            }
        }
    }
}

private fun <C : StreamingCollection> LazyListScope.collectionList(
    keyPrefix: String,
    collections: List<C>,
    onOpen: (C) -> Unit,
) {
    item(key = "${keyPrefix}_top_space") { androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 4.dp)) }
    items(collections, key = { "${keyPrefix}_${it.key}" }, contentType = { "collection" }) { collection ->
        SearchResultRow(
            title = collection.title,
            subtitle = collectionTypeLabel(collection),
            onClick = { onOpen(collection) },
            leading = { CollectionArt(collection, 56.dp) },
        )
    }
}

private fun <T : StreamingTrack, C : StreamingCollection> LazyListScope.streamingPageItems(
    page: StreamingSearchPage<T, C>,
    toSong: (T) -> Song,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (List<T>, T, String) -> Unit,
    onOpen: (C) -> Unit,
    onMoreOptions: (T) -> Unit,
) {
    val tracks = page.content?.tracks.orEmpty().distinctBy { it.key }
    item(key = "page_header_${page.collection.key}", contentType = "page_header") {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = SearchGutter, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            YuyuIconButton(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.search_rv_back),
                onClick = onBack,
            )
            CollectionArt(page.collection, 72.dp)
            Column(Modifier.weight(1f)) {
                Text(page.title, style = YuyuType.h3, color = Yuyu.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    collectionTypeLabel(page.collection),
                    tracks.takeIf { it.isNotEmpty() && !page.collection.isArtist }?.let { formatSongCount(it.size) },
                ).joinToString(" · ")
                Text(meta, style = YuyuType.meta, color = Yuyu.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (tracks.isNotEmpty()) {
                YuyuIconButton(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.search_rv_play_all),
                    onClick = { onPlay(tracks, tracks.first(), page.title) },
                    style = YuyuIconButtonStyle.Accent,
                    size = 48.dp,
                    iconSize = 26.dp,
                )
            }
        }
    }
    if (page.error != null) {
        item(key = "page_error", contentType = "callout") {
            YuyuCallout(
                boldText = stringResource(R.string.search_rv_page_error),
                text = page.error,
                actionLabel = stringResource(R.string.search_rv_retry),
                onAction = onRetry,
                modifier = Modifier.padding(horizontal = SearchGutter, vertical = 12.dp),
            )
        }
        return
    }
    trackItems(
        keyPrefix = "page_${page.collection.key}",
        tracks = tracks,
        queue = tracks,
        queueName = page.title,
        toSong = toSong,
        currentPlayingSongId = currentPlayingSongId,
        isPlaying = isPlaying,
        onPlay = onPlay,
        onMoreOptions = onMoreOptions,
    )
    val pageCollections = page.content?.collections.orEmpty().distinctBy { it.key }
    if (pageCollections.isNotEmpty()) {
        item(key = "page_collections", contentType = "collection_row") {
            Column {
                SearchSectionTitle(stringResource(R.string.search_rv_more_from, page.title))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = SearchGutter),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(pageCollections, key = { it.key }) { collection ->
                        if (collection.isArtist) {
                            SearchArtistBubble(
                                name = collection.title,
                                imageModel = collection.thumbnailUrl,
                                meta = collection.subtitle,
                                onClick = { onOpen(collection) },
                            )
                        } else {
                            YuyuCoverCard(
                                artModel = collection.thumbnailUrl,
                                artKey = collection.title,
                                title = collection.title,
                                meta = collection.subtitle,
                                onClick = { onOpen(collection) },
                                size = 140.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
