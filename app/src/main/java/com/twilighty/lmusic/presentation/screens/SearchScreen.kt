package com.twilighty.lmusic.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animate
import androidx.compose.animation.expandVertically
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.Album
import com.twilighty.lmusic.data.model.Artist
import com.twilighty.lmusic.data.model.LibrarySourceFilter
import com.twilighty.lmusic.data.model.Playlist
import com.twilighty.lmusic.data.model.SearchFilterType
import com.twilighty.lmusic.data.model.SearchHistoryItem
import com.twilighty.lmusic.data.model.SearchResultItem
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.model.StorageFilter
import com.twilighty.lmusic.presentation.components.MiniPlayerBottomSpacer
import com.twilighty.lmusic.presentation.components.MiniPlayerHeight
import com.twilighty.lmusic.presentation.components.PlaylistBottomSheet
import com.twilighty.lmusic.presentation.components.PlaylistCover
import com.twilighty.lmusic.presentation.components.SongInfoBottomSheet
import com.twilighty.lmusic.presentation.components.subcomps.EnhancedSongListItem
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.navigation.navigateSafely
import com.twilighty.lmusic.presentation.navigation.navigateSafelyReplacing
import com.twilighty.lmusic.presentation.screens.search.SearchScreenViewModel
import com.twilighty.lmusic.presentation.screens.search.components.SearchArtistBubble
import com.twilighty.lmusic.presentation.screens.search.components.SearchGutter
import com.twilighty.lmusic.presentation.screens.search.components.SearchHistoryRow
import com.twilighty.lmusic.presentation.screens.search.components.SearchMatch
import com.twilighty.lmusic.presentation.screens.search.components.SearchResultRow
import com.twilighty.lmusic.presentation.screens.search.components.SearchSectionTitle
import com.twilighty.lmusic.presentation.screens.search.components.SearchShowMoreRow
import com.twilighty.lmusic.presentation.screens.search.components.topGenres
import com.twilighty.lmusic.presentation.screens.search.components.genreBrowseItems
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.viewmodel.PlaylistViewModel
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuArt
import com.twilighty.lmusic.presentation.yuyu.YuyuAvatar
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuChip
import com.twilighty.lmusic.presentation.yuyu.YuyuCoverCard
import com.twilighty.lmusic.presentation.yuyu.YuyuEmptyState
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuSearchBar
import com.twilighty.lmusic.presentation.yuyu.YuyuSettingsButton
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuType
import com.twilighty.lmusic.utils.formatSongCount
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Where Search looks. The library is the default; online services only when their chip is picked. */
private enum class SearchSource { LIBRARY, YOUTUBE, JIOSAAVN }

private data class SearchUiSlice(
    val selectedSearchFilter: SearchFilterType = SearchFilterType.ALL,
    val searchResults: List<SearchResultItem> = emptyList(),
    val searchHistory: List<SearchHistoryItem> = emptyList(),
    val hideLocalMedia: Boolean = false,
)

/** Songs per section in the "All" view before "See all". */
private const val PREVIEW_SONGS = 5
private const val PREVIEW_PLAYLISTS = 3
private const val PREVIEW_LIBRARY_SONGS_ONLINE = 3

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    paddingValues: PaddingValues,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    navController: NavHostController,
    onSearchBarActiveChange: (Boolean) -> Unit = {},
    searchViewModel: SearchScreenViewModel = hiltViewModel(),
) {
    var searchQuery by rememberSaveable { mutableStateOf(playerViewModel.searchQuery) }
    var source by rememberSaveable { mutableStateOf(SearchSource.LIBRARY) }
    var searchFocused by remember { mutableStateOf(false) }
    var onlineBusy by remember { mutableStateOf(false) }
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }

    val searchUiState by remember(playerViewModel) {
        playerViewModel.playerUiState
            .map { uiState ->
                SearchUiSlice(
                    selectedSearchFilter = uiState.selectedSearchFilter,
                    searchResults = uiState.searchResults,
                    searchHistory = uiState.searchHistory,
                    hideLocalMedia = uiState.hideLocalMedia,
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = SearchUiSlice())
    val typeFilter = searchUiState.selectedSearchFilter
    val genres by playerViewModel.genres.collectAsStateWithLifecycle()
    val customGenreIcons by playerViewModel.customGenreIcons.collectAsStateWithLifecycle()
    val isGenreGridView by playerViewModel.isGenreGridView.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val isLibrarySearching by searchViewModel.isSearching.collectAsStateWithLifecycle()
    val localFilter by searchViewModel.localSourceFilter.collectAsStateWithLifecycle()
    val genreArtwork by searchViewModel.genreArtwork.collectAsStateWithLifecycle()

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchInputFocusRequester = remember { FocusRequester() }

    // Search's Phone / Cloud / Downloaded choice is its own; "hide local media" still means cloud only.
    LaunchedEffect(searchUiState.hideLocalMedia) {
        if (searchUiState.hideLocalMedia) searchViewModel.setLocalSourceFilter(StorageFilter.ONLINE)
    }

    LaunchedEffect(Unit) { onSearchBarActiveChange(false) }
    DisposableEffect(Unit) { onDispose { onSearchBarActiveChange(false) } }

    LaunchedEffect(playerViewModel, keyboardController) {
        playerViewModel.searchNavDoubleTapEvents.collect {
            delay(40L)
            searchInputFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // Typing searches straight away (so the "searching" state is set before the next frame);
    // a type-chip change re-runs the current query.
    val updateQuery: (String) -> Unit = { query ->
        searchQuery = query
        playerViewModel.updateSearchQuery(query)
        playerViewModel.performSearch(query)
    }
    LaunchedEffect(typeFilter) { playerViewModel.performSearch(searchQuery) }
    LaunchedEffect(source) { onlineBusy = false }

    val dismissKeyboard: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
    }
    /** A result was played or opened: remember the query and get the keyboard out of the way. */
    val onResultUsed: () -> Unit = {
        if (searchQuery.isNotBlank()) playerViewModel.onSearchQuerySubmitted(searchQuery.trim())
        dismissKeyboard()
    }
    val onSuggestionPick: (String) -> Unit = { suggestion ->
        updateQuery(suggestion)
        playerViewModel.onSearchQuerySubmitted(suggestion)
        dismissKeyboard()
    }

    BackHandler(enabled = searchFocused || searchQuery.isNotEmpty()) {
        if (searchQuery.isNotEmpty()) updateQuery("")
        dismissKeyboard()
    }

    // ---- Collapsing header ----
    // The chip row floats over the top of the list and slides away as the list scrolls down,
    // coming back on any scroll up (enterAlways). It is translated, never resized, so the list
    // content never jumps; the list's top padding reserves the row's measured height.
    val density = LocalDensity.current
    var chipRowHeightPx by remember { mutableIntStateOf(0) }
    val chipOffsetPx = remember { mutableFloatStateOf(0f) }
    val chipRowHeightState = rememberUpdatedState(chipRowHeightPx)

    val focusedState = rememberUpdatedState(searchFocused)
    val headerScrollConnection = remember(keyboardController, focusManager) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (focusedState.value && source == NestedScrollSource.UserInput && abs(available.y) > 2f) {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val height = chipRowHeightState.value.toFloat()
                if (height > 0f) {
                    // Only scroll the list actually did moves the chips, so a short list never hides them.
                    var next = chipOffsetPx.floatValue + consumed.y
                    if (available.y > 0f) next = 0f // pulled past the top: always show
                    chipOffsetPx.floatValue = next.coerceIn(-height, 0f)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // Settle a half-shown row fully in or out.
                val height = chipRowHeightState.value.toFloat()
                val current = chipOffsetPx.floatValue
                if (height > 0f && current < 0f && current > -height) {
                    val target = if (current > -height / 2f) 0f else -height
                    animate(current, target, animationSpec = tween(160)) { value, _ ->
                        chipOffsetPx.floatValue = value
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val handleSongMoreOptionsClick: (Song) -> Unit = { song ->
        dismissKeyboard()
        playerViewModel.selectSongForInfo(song)
        showSongInfoBottomSheet = true
    }

    val imeVisible = WindowInsets.isImeVisible
    val miniPlayerSpace = if (stablePlayerState.currentSong != null) MiniPlayerHeight + MiniPlayerBottomSpacer else 0.dp
    val chipRowHeight = if (chipRowHeightPx > 0) with(density) { chipRowHeightPx.toDp() } else ChipRowMinHeight
    val listContentPadding = PaddingValues(
        top = chipRowHeight + 2.dp,
        bottom = if (imeVisible) 24.dp else paddingValues.calculateBottomPadding() + miniPlayerSpace + 24.dp,
    )
    val listModifier = Modifier
        .fillMaxSize()
        .imePadding()
        .nestedScroll(headerScrollConnection)

    val busy = searchQuery.isNotBlank() && when (source) {
        SearchSource.LIBRARY -> isLibrarySearching
        else -> onlineBusy
    }
    val searchActive = searchFocused || searchQuery.isNotEmpty()
    val mode = if (searchQuery.isBlank()) null else source

    // The browse list's state lives here so the title row can tell when it is back at the top.
    val browseListState = rememberLazyListState()
    val browseAtTop by remember {
        derivedStateOf { browseListState.firstVisibleItemIndex == 0 && browseListState.firstVisibleItemScrollOffset == 0 }
    }
    LaunchedEffect(mode == null) {
        if (mode == null) browseListState.scrollToItem(0)
    }
    // New content (another source, type or query): bring the chips back.
    LaunchedEffect(mode, typeFilter, searchQuery.isBlank()) { chipOffsetPx.floatValue = 0f }

    // The big title only shows on the untouched browse page; otherwise Settings moves into the search bar.
    val showTitle = !searchActive && browseAtTop
    val openSettings: () -> Unit = { navController.navigateSafely(Screen.Settings.route) }
    val focusSearchBar: () -> Unit = {
        searchInputFocusRequester.requestFocus()
        keyboardController?.show()
    }
    /** Switches the source chip the same way tapping it does (an online chip counts as a search). */
    val pickSource: (SearchSource) -> Unit = { picked ->
        if (picked != source) {
            source = picked
            if (picked != SearchSource.LIBRARY && searchQuery.isNotBlank()) {
                playerViewModel.onSearchQuerySubmitted(searchQuery.trim())
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Yuyu.canvas)
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        AnimatedVisibility(
            visible = showTitle,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(220)),
        ) {
            SearchTitleRow(onSettingsClick = openSettings)
        }
        YuyuSearchBar(
            trailing = {
                AnimatedVisibility(
                    visible = !showTitle,
                    enter = fadeIn() + scaleIn(initialScale = 0.7f),
                    exit = fadeOut() + scaleOut(targetScale = 0.7f),
                ) {
                    YuyuIconButton(
                        painter = painterResource(R.drawable.rounded_settings_24),
                        contentDescription = "Settings",
                        onClick = openSettings,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            },
            query = searchQuery,
            onQueryChange = updateQuery,
            onSearch = { query -> if (query.isNotBlank()) playerViewModel.onSearchQuerySubmitted(query.trim()) },
            placeholder = stringResource(
                when (source) {
                    SearchSource.LIBRARY -> R.string.search_rv_placeholder_library
                    SearchSource.YOUTUBE -> R.string.search_rv_placeholder_youtube
                    SearchSource.JIOSAAVN -> R.string.search_rv_placeholder_jiosaavn
                }
            ),
            focusRequester = searchInputFocusRequester,
            onClear = {
                updateQuery("")
                searchInputFocusRequester.requestFocus()
            },
            onBack = if (searchActive) ({ if (searchQuery.isNotEmpty()) updateQuery("") }) else null,
            onFocusChange = { searchFocused = it },
            modifier = Modifier
                .padding(horizontal = SearchGutter)
                .padding(top = 2.dp),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .height(2.dp)
        ) {
            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Yuyu.ink,
                    trackColor = Yuyu.muted,
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
        ) {
            Crossfade(targetState = mode, animationSpec = tween(180), label = "search_mode") { current ->
                when (current) {
                    null -> BrowseList(
                        history = searchUiState.searchHistory,
                        genres = genres,
                        genreArtwork = genreArtwork,
                        customGenreIcons = customGenreIcons,
                        isGenreGridView = isGenreGridView,
                        onHistoryClick = { query ->
                            updateQuery(query)
                            playerViewModel.onSearchQuerySubmitted(query)
                            dismissKeyboard()
                        },
                        onHistoryFill = { query ->
                            updateQuery(query)
                            focusSearchBar()
                        },
                        onStartTyping = focusSearchBar,
                        onTryYouTube = {
                            pickSource(SearchSource.YOUTUBE)
                            focusSearchBar()
                        },
                        onOpenSettings = openSettings,
                        onHistoryRemove = playerViewModel::deleteSearchHistoryItem,
                        onClearHistory = playerViewModel::clearSearchHistory,
                        onToggleGenreView = playerViewModel::toggleGenreViewMode,
                        onGenreClick = { genre ->
                            dismissKeyboard()
                            val encodedGenreId = java.net.URLEncoder.encode(genre.id, "UTF-8")
                            navController.navigateSafely(Screen.GenreDetail.createRoute(encodedGenreId))
                        },
                        contentPadding = listContentPadding,
                        modifier = listModifier,
                        listState = browseListState,
                    )

                    SearchSource.LIBRARY -> LibraryResultsList(
                        query = searchQuery,
                        results = searchUiState.searchResults,
                        typeFilter = typeFilter,
                        isSearching = isLibrarySearching,
                        playerViewModel = playerViewModel,
                        navController = navController,
                        currentSong = stablePlayerState.currentSong,
                        isPlaying = stablePlayerState.isPlaying,
                        localFilterNarrowed = localFilter != StorageFilter.ALL,
                        onSearchAllSources = { searchViewModel.setLocalSourceFilter(StorageFilter.ALL) },
                        onTryOnline = { picked -> pickSource(picked) },
                        onSongMoreOptionsClick = handleSongMoreOptionsClick,
                        onResultUsed = onResultUsed,
                        contentPadding = listContentPadding,
                        modifier = listModifier,
                    )

                    SearchSource.YOUTUBE -> com.twilighty.lmusic.presentation.ytmusic.YouTubeMusicSearchResults(
                        query = searchQuery,
                        typeFilter = typeFilter,
                        onTypeFilterChange = playerViewModel::updateSearchFilter,
                        playerViewModel = playerViewModel,
                        currentPlayingSongId = stablePlayerState.currentSong?.id,
                        isPlaying = stablePlayerState.isPlaying,
                        onSongMoreOptionsClick = handleSongMoreOptionsClick,
                        onSuggestionPick = onSuggestionPick,
                        onResultUsed = onResultUsed,
                        onBusyChange = { onlineBusy = it },
                        contentPadding = listContentPadding,
                        modifier = listModifier,
                        leadingItems = {
                            libraryMatchesItems(
                                query = searchQuery,
                                results = searchUiState.searchResults,
                                playerViewModel = playerViewModel,
                                currentPlayingSongId = stablePlayerState.currentSong?.id,
                                isPlaying = stablePlayerState.isPlaying,
                                onSongMoreOptionsClick = handleSongMoreOptionsClick,
                                onResultUsed = onResultUsed,
                            )
                        },
                    )

                    SearchSource.JIOSAAVN -> com.twilighty.lmusic.presentation.jiosaavn.JioSaavnSearchResults(
                        query = searchQuery,
                        typeFilter = typeFilter,
                        onTypeFilterChange = playerViewModel::updateSearchFilter,
                        playerViewModel = playerViewModel,
                        currentPlayingSongId = stablePlayerState.currentSong?.id,
                        isPlaying = stablePlayerState.isPlaying,
                        onSongMoreOptionsClick = handleSongMoreOptionsClick,
                        onSuggestionPick = onSuggestionPick,
                        onResultUsed = onResultUsed,
                        onBusyChange = { onlineBusy = it },
                        contentPadding = listContentPadding,
                        modifier = listModifier,
                        leadingItems = {
                            libraryMatchesItems(
                                query = searchQuery,
                                results = searchUiState.searchResults,
                                playerViewModel = playerViewModel,
                                currentPlayingSongId = stablePlayerState.currentSong?.id,
                                isPlaying = stablePlayerState.isPlaying,
                                onSongMoreOptionsClick = handleSongMoreOptionsClick,
                                onResultUsed = onResultUsed,
                            )
                        },
                    )
                }
            }

            SearchChipRow(
                source = source,
                // Picking an online chip is the user asking for that service: count it as a search.
                onSourceChange = pickSource,
                localFilter = localFilter,
                localOptions = LibrarySourceFilter.searchOptions(searchUiState.hideLocalMedia),
                onLocalFilterChange = searchViewModel::setLocalSourceFilter,
                showTypes = searchQuery.isNotBlank(),
                typeFilter = typeFilter,
                onTypeSelect = playerViewModel::updateSearchFilter,
                modifier = Modifier
                    .onSizeChanged { chipRowHeightPx = it.height }
                    .graphicsLayer { translationY = chipOffsetPx.floatValue },
            )
        }
    }

    if (showSongInfoBottomSheet && selectedSongForInfo != null) {
        val currentSong = selectedSongForInfo
        if (currentSong != null) {
            val isFavorite = favoriteSongIds.contains(currentSong.id)
            SongInfoBottomSheet(
                song = currentSong,
                isFavorite = isFavorite,
                // Library results are live database queries, so a removed song drops out by itself.
                removeFromListTrigger = { playerViewModel.performSearch(searchQuery) },
                onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(currentSong) },
                onDismiss = { showSongInfoBottomSheet = false },
                onPlaySong = {
                    playerViewModel.showAndPlaySong(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToQueue = {
                    playerViewModel.addSongToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddNextToQueue = {
                    playerViewModel.addSongNextToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToPlayList = { showPlaylistBottomSheet = true },
                onDeleteFromDevice = playerViewModel::deleteFromDevice,
                onNavigateToAlbum = {
                    navController.navigateSafelyReplacing(
                        route = Screen.AlbumDetail.createRoute(currentSong.albumId),
                        patternToPop = Screen.AlbumDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtist = {
                    navController.navigateSafelyReplacing(
                        route = Screen.ArtistDetail.createRoute(currentSong.artistId),
                        patternToPop = Screen.ArtistDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToGenre = {
                    currentSong.genre?.let {
                        navController.navigateSafely(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")))
                    }
                    showSongInfoBottomSheet = false
                },
                onEditSong = { newTitle, newArtist, newAlbum, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate ->
                    playerViewModel.editSongMetadata(
                        currentSong,
                        newTitle,
                        newArtist,
                        newAlbum,
                        newGenre,
                        newLyrics,
                        newTrackNumber,
                        newDiscNumber,
                        replayGainTrackGainDb,
                        replayGainAlbumGainDb,
                        coverArtUpdate
                    )
                },
                generateAiMetadata = { fields ->
                    playerViewModel.generateAiMetadata(currentSong, fields)
                },
            )
            if (showPlaylistBottomSheet) {
                val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
                PlaylistBottomSheet(
                    playlistUiState = playlistUiState,
                    songs = listOf(currentSong),
                    onDismiss = { showPlaylistBottomSheet = false },
                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                    playerViewModel = playerViewModel,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Chip rows

/** The chip row's height before it is measured (36 dp chips plus 4 dp above and below). */
private val ChipRowMinHeight = 44.dp

/** The collapsible title row: "Search" and the Settings gear. */
@Composable
private fun SearchTitleRow(onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = SearchGutter, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.search),
            style = YuyuType.h2,
            color = Yuyu.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        YuyuSettingsButton(onClick = onSettingsClick)
    }
}

@Composable
private fun ChipDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(20.dp)
            .background(Yuyu.border)
    )
}

/**
 * One horizontally scrolling row: where to search (Library + its Phone/Cloud/Downloaded filter,
 * YouTube Music, JioSaavn) and, once there is a query, the result type chips after a divider.
 */
@Composable
private fun SearchChipRow(
    source: SearchSource,
    onSourceChange: (SearchSource) -> Unit,
    localFilter: StorageFilter,
    localOptions: List<StorageFilter>,
    onLocalFilterChange: (StorageFilter) -> Unit,
    showTypes: Boolean,
    typeFilter: SearchFilterType,
    onTypeSelect: (SearchFilterType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ChipRowMinHeight)
            .background(Yuyu.canvas)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = SearchGutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YuyuChip(
            text = stringResource(R.string.search_rv_source_library),
            selected = source == SearchSource.LIBRARY,
            onClick = { onSourceChange(SearchSource.LIBRARY) },
        )
        // Only shown for the library: a filter of Search's own that leaves the Library tab's alone.
        if (source == SearchSource.LIBRARY && localOptions.isNotEmpty()) {
            LocalFilterChip(current = localFilter, options = localOptions, onSelect = onLocalFilterChange)
        }
        ChipDivider()
        YuyuChip(
            text = stringResource(R.string.search_rv_source_youtube),
            selected = source == SearchSource.YOUTUBE,
            onClick = { onSourceChange(SearchSource.YOUTUBE) },
        )
        YuyuChip(
            text = stringResource(R.string.search_rv_source_jiosaavn),
            selected = source == SearchSource.JIOSAAVN,
            onClick = { onSourceChange(SearchSource.JIOSAAVN) },
        )
        AnimatedVisibility(
            visible = showTypes,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChipDivider()
                SearchFilterType.entries.forEach { type ->
                    YuyuChip(
                        text = typeLabel(type),
                        selected = type == typeFilter,
                        onClick = { if (type != typeFilter) onTypeSelect(type) },
                    )
                }
            }
        }
    }
}

@Composable
private fun storageFilterLabel(filter: StorageFilter): String = stringResource(
    when (filter) {
        StorageFilter.ALL -> R.string.search_rv_local_all
        StorageFilter.OFFLINE -> R.string.search_rv_local_phone
        StorageFilter.ONLINE -> R.string.search_rv_local_cloud
        StorageFilter.DOWNLOADED -> R.string.search_rv_local_downloaded
    }
)

@Composable
private fun LocalFilterChip(
    current: StorageFilter,
    options: List<StorageFilter>,
    onSelect: (StorageFilter) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        YuyuChip(
            text = storageFilterLabel(current),
            selected = false,
            onClick = { expanded = true },
            icon = rememberVectorPainter(Icons.Rounded.ArrowDropDown),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(storageFilterLabel(option), style = YuyuType.label) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun typeLabel(type: SearchFilterType): String = stringResource(
    when (type) {
        SearchFilterType.ALL -> R.string.search_rv_type_all
        SearchFilterType.SONGS -> R.string.search_rv_section_songs
        SearchFilterType.ALBUMS -> R.string.search_rv_section_albums
        SearchFilterType.ARTISTS -> R.string.search_rv_section_artists
        SearchFilterType.PLAYLISTS -> R.string.search_rv_section_playlists
    }
)

// ---------------------------------------------------------------- Browse (blank query)

/** Recent searches shown before "Show more". */
private const val PREVIEW_HISTORY = 8

@Composable
private fun BrowseList(
    history: List<SearchHistoryItem>,
    genres: List<com.twilighty.lmusic.data.model.Genre>,
    genreArtwork: Map<String, com.twilighty.lmusic.data.repository.GenreArtwork>,
    customGenreIcons: Map<String, Int>,
    isGenreGridView: Boolean,
    onHistoryClick: (String) -> Unit,
    onHistoryFill: (String) -> Unit,
    onHistoryRemove: (String) -> Unit,
    onClearHistory: () -> Unit,
    onStartTyping: () -> Unit,
    onTryYouTube: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleGenreView: () -> Unit,
    onGenreClick: (com.twilighty.lmusic.data.model.Genre) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier,
    listState: LazyListState,
) {
    val genreTitle = stringResource(R.string.search_rv_browse_all)
    val topGenresTitle = stringResource(R.string.search_rv_top_genres)
    val toggleCd = stringResource(R.string.search_rv_toggle_genre_view)
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    val shownHistory = if (historyExpanded) history else history.take(PREVIEW_HISTORY)
    val topGenreList = remember(genres, genreArtwork) { topGenres(genres, genreArtwork) }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        if (history.isNotEmpty()) {
            item(key = "history_header", contentType = "header") {
                SearchSectionTitle(
                    title = stringResource(R.string.recent_searches),
                    actionLabel = stringResource(R.string.clear_all),
                    onAction = onClearHistory,
                )
            }
            items(shownHistory, key = { "history_${it.id ?: it.query}" }, contentType = { "history" }) { item ->
                SearchHistoryRow(
                    text = item.query,
                    onClick = { onHistoryClick(item.query) },
                    onRemove = { onHistoryRemove(item.query) },
                    onFill = { onHistoryFill(item.query) },
                )
            }
            if (history.size > PREVIEW_HISTORY) {
                item(key = "history_more", contentType = "more") {
                    SearchShowMoreRow(expanded = historyExpanded, onToggle = { historyExpanded = !historyExpanded })
                }
            }
        }
        if (history.isEmpty() && genres.isEmpty()) {
            item(key = "browse_empty", contentType = "empty") {
                YuyuEmptyState(
                    title = stringResource(R.string.search_rv_start_title),
                    body = stringResource(R.string.search_rv_start_body),
                    icon = rememberVectorPainter(Icons.Rounded.Search),
                    modifier = Modifier.padding(horizontal = SearchGutter, vertical = 20.dp),
                    actions = {
                        YuyuButton(
                            text = stringResource(R.string.search_rv_start_typing),
                            onClick = onStartTyping,
                            size = YuyuButtonSize.Small,
                        )
                        YuyuButton(
                            text = stringResource(R.string.search_rv_try_service, stringResource(R.string.search_rv_source_youtube)),
                            onClick = onTryYouTube,
                            style = YuyuButtonStyle.Secondary,
                            size = YuyuButtonSize.Small,
                        )
                    },
                )
            }
        } else if (genres.isEmpty()) {
            item(key = "genres_empty", contentType = "empty") {
                YuyuEmptyState(
                    title = stringResource(R.string.search_rv_no_genres_title),
                    body = stringResource(R.string.search_rv_no_genres_body),
                    icon = rememberVectorPainter(Icons.Rounded.Category),
                    modifier = Modifier.padding(horizontal = SearchGutter, vertical = 20.dp),
                    actions = {
                        YuyuButton(
                            text = stringResource(R.string.search_rv_open_settings),
                            onClick = onOpenSettings,
                            style = YuyuButtonStyle.Secondary,
                            size = YuyuButtonSize.Small,
                        )
                    },
                )
            }
        }
        genreBrowseItems(
            genres = genres,
            artwork = genreArtwork,
            topGenres = topGenreList,
            customIcons = customGenreIcons,
            isGridView = isGenreGridView,
            topTitle = topGenresTitle,
            title = genreTitle,
            toggleContentDescription = toggleCd,
            onToggleView = onToggleGenreView,
            onGenreClick = onGenreClick,
        )
    }
}

// ---------------------------------------------------------------- Library results

private sealed interface LibraryTop {
    data class SongTop(val song: Song) : LibraryTop
    data class AlbumTop(val album: Album) : LibraryTop
    data class ArtistTop(val artist: Artist) : LibraryTop
}

/** Best exact or prefix title match; ties go to the artist, then the album, then the song. */
private fun pickLibraryTop(query: String, songs: List<Song>, albums: List<Album>, artists: List<Artist>): LibraryTop? {
    var best: Pair<Pair<Int, Int>, LibraryTop>? = null
    fun offer(rank: Int?, kind: Int, top: LibraryTop) {
        if (rank == null) return
        val score = rank to kind
        if (best == null || compareValuesBy(score, best!!.first, { it.first }, { it.second }) < 0) best = score to top
    }
    artists.forEach { offer(SearchMatch.rank(query, it.name), 0, LibraryTop.ArtistTop(it)) }
    albums.forEach { offer(SearchMatch.rank(query, it.title), 1, LibraryTop.AlbumTop(it)) }
    songs.forEach { offer(SearchMatch.rank(query, it.title), 2, LibraryTop.SongTop(it)) }
    return best?.second
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LibraryResultsList(
    query: String,
    results: List<SearchResultItem>,
    typeFilter: SearchFilterType,
    isSearching: Boolean,
    playerViewModel: PlayerViewModel,
    navController: NavHostController,
    currentSong: Song?,
    isPlaying: Boolean,
    localFilterNarrowed: Boolean,
    onSearchAllSources: () -> Unit,
    onTryOnline: (SearchSource) -> Unit,
    onSongMoreOptionsClick: (Song) -> Unit,
    onResultUsed: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier,
) {
    val currentPlayingSongId = currentSong?.id
    val songs = remember(results) { results.mapNotNull { (it as? SearchResultItem.SongItem)?.song } }
    val albums = remember(results) { results.mapNotNull { (it as? SearchResultItem.AlbumItem)?.album } }
    val artists = remember(results) { results.mapNotNull { (it as? SearchResultItem.ArtistItem)?.artist } }
    val playlists = remember(results) { results.mapNotNull { (it as? SearchResultItem.PlaylistItem)?.playlist } }
    val top = remember(query, songs, albums, artists) { pickLibraryTop(query, songs, albums, artists) }
    val queueName = queueNameFor(query)
    val scope = rememberCoroutineScope()
    val emptyPlaylistMessage = stringResource(R.string.search_rv_empty_playlist)

    val actions = remember(playerViewModel, navController, songs, queueName, onResultUsed) {
        LibraryActions(
            playSong = { song ->
                playerViewModel.showAndPlaySong(song, songs.takeIf { list -> list.any { it.id == song.id } } ?: listOf(song), queueName)
                onResultUsed()
            },
            playAlbum = { album -> playerViewModel.playAlbum(album); onResultUsed() },
            openAlbum = { album ->
                navController.navigateSafelyReplacing(
                    route = Screen.AlbumDetail.createRoute(album.id),
                    patternToPop = Screen.AlbumDetail.route
                )
                onResultUsed()
            },
            playArtist = { artist -> playerViewModel.playArtist(artist); onResultUsed() },
            openArtist = { artist ->
                navController.navigateSafelyReplacing(
                    route = Screen.ArtistDetail.createRoute(artist.id),
                    patternToPop = Screen.ArtistDetail.route
                )
                onResultUsed()
            },
            playPlaylist = { playlist ->
                scope.launch {
                    val playlistSongs = playerViewModel.getSongs(playlist.songIds)
                    if (playlistSongs.isNotEmpty()) {
                        // Plays in playlist order with the user's shuffle setting left as it is.
                        playerViewModel.playSongs(playlistSongs, playlistSongs.first(), playlist.name, playlist.id)
                    } else {
                        playerViewModel.sendToast(emptyPlaylistMessage)
                    }
                    onResultUsed()
                }
            },
            openPlaylist = { playlist ->
                navController.navigateSafely(Screen.PlaylistDetail.createRoute(playlist.id))
                onResultUsed()
            },
        )
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        if (results.isEmpty()) {
            if (!isSearching) {
                item(key = "library_empty", contentType = "empty") {
                    YuyuEmptyState(
                        title = stringResource(R.string.search_no_results_for_query, query.trim()),
                        body = stringResource(R.string.search_rv_library_empty_body),
                        icon = rememberVectorPainter(Icons.Rounded.SearchOff),
                        modifier = Modifier.padding(horizontal = SearchGutter, vertical = 16.dp),
                        actions = {
                            if (localFilterNarrowed) {
                                YuyuButton(
                                    text = stringResource(R.string.search_rv_search_all_sources),
                                    onClick = onSearchAllSources,
                                    size = YuyuButtonSize.Small,
                                )
                            } else {
                                YuyuButton(
                                    text = stringResource(R.string.search_rv_try_service, stringResource(R.string.search_rv_source_youtube)),
                                    onClick = { onTryOnline(SearchSource.YOUTUBE) },
                                    size = YuyuButtonSize.Small,
                                )
                                YuyuButton(
                                    text = stringResource(R.string.search_rv_source_jiosaavn),
                                    onClick = { onTryOnline(SearchSource.JIOSAAVN) },
                                    style = YuyuButtonStyle.Secondary,
                                    size = YuyuButtonSize.Small,
                                )
                            }
                        },
                    )
                }
            }
            return@LazyColumn
        }

        when (typeFilter) {
            SearchFilterType.ALL -> {
                if (top != null) {
                    item(key = "library_top", contentType = "top") {
                        Column {
                            SearchSectionTitle(stringResource(R.string.search_rv_top_result))
                            LibraryTopCard(top, actions, currentSong)
                        }
                    }
                }
                songSection(
                    songs = songs,
                    limit = PREVIEW_SONGS,
                    keyPrefix = "library_song",
                    titleRes = R.string.search_rv_section_songs,
                    onSeeAll = { playerViewModel.updateSearchFilter(SearchFilterType.SONGS) },
                    currentPlayingSongId = currentPlayingSongId,
                    isPlaying = isPlaying,
                    onSongMoreOptionsClick = onSongMoreOptionsClick,
                    onPlay = actions.playSong,
                )
                if (artists.isNotEmpty()) {
                    item(key = "library_artists", contentType = "artist_row") {
                        Column {
                            SearchSectionTitle(
                                title = stringResource(R.string.search_rv_section_artists),
                                actionLabel = stringResource(R.string.search_rv_see_all),
                                onAction = { playerViewModel.updateSearchFilter(SearchFilterType.ARTISTS) },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = SearchGutter),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(artists, key = { "artist_${it.id}" }) { artist ->
                                    SearchArtistBubble(
                                        name = artist.name,
                                        imageModel = artist.effectiveImageUrl,
                                        meta = formatSongCount(artist.songCount),
                                        onClick = { actions.openArtist(artist) },
                                        highlighted = currentSong?.artistId == artist.id,
                                    )
                                }
                            }
                        }
                    }
                }
                if (albums.isNotEmpty()) {
                    item(key = "library_albums", contentType = "album_row") {
                        Column {
                            SearchSectionTitle(
                                title = stringResource(R.string.search_rv_section_albums),
                                actionLabel = stringResource(R.string.search_rv_see_all),
                                onAction = { playerViewModel.updateSearchFilter(SearchFilterType.ALBUMS) },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = SearchGutter),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(albums, key = { "album_${it.id}" }) { album ->
                                    YuyuCoverCard(
                                        artModel = album.albumArtUriString,
                                        artKey = album.title,
                                        title = album.title,
                                        meta = album.artist,
                                        onClick = { actions.openAlbum(album) },
                                        onLongClick = { actions.playAlbum(album) },
                                        size = 140.dp,
                                        highlighted = currentSong?.albumId == album.id,
                                    )
                                }
                            }
                        }
                    }
                }
                if (playlists.isNotEmpty()) {
                    val more = playlists.size > PREVIEW_PLAYLISTS
                    item(key = "library_playlists_header", contentType = "header") {
                        SearchSectionTitle(
                            title = stringResource(R.string.search_rv_section_playlists),
                            actionLabel = if (more) stringResource(R.string.search_rv_see_all) else null,
                            onAction = if (more) ({ playerViewModel.updateSearchFilter(SearchFilterType.PLAYLISTS) }) else null,
                        )
                    }
                    playlistItems(playlists.take(PREVIEW_PLAYLISTS), playerViewModel, actions)
                }
            }

            SearchFilterType.SONGS -> songSection(
                songs = songs,
                limit = Int.MAX_VALUE,
                keyPrefix = "library_song",
                titleRes = null,
                onSeeAll = null,
                currentPlayingSongId = currentPlayingSongId,
                isPlaying = isPlaying,
                onSongMoreOptionsClick = onSongMoreOptionsClick,
                onPlay = actions.playSong,
            )

            SearchFilterType.ALBUMS -> items(albums, key = { "album_${it.id}" }, contentType = { "album" }) { album ->
                SearchResultRow(
                    title = album.title,
                    subtitle = listOf(stringResource(R.string.search_rv_type_album), album.artist).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { actions.openAlbum(album) },
                    onPlay = { actions.playAlbum(album) },
                    playContentDescription = stringResource(R.string.cd_play_album),
                    leading = { YuyuArt(model = album.albumArtUriString, title = album.title, size = 56.dp, shape = YuyuShapes.md) },
                    highlighted = currentSong?.albumId == album.id,
                )
            }

            SearchFilterType.ARTISTS -> items(artists, key = { "artist_${it.id}" }, contentType = { "artist" }) { artist ->
                SearchResultRow(
                    title = artist.name,
                    subtitle = "${stringResource(R.string.search_rv_type_artist)} · ${formatSongCount(artist.songCount)}",
                    onClick = { actions.openArtist(artist) },
                    onPlay = { actions.playArtist(artist) },
                    accentPlay = true,
                    leading = { YuyuAvatar(model = artist.effectiveImageUrl, name = artist.name, size = 56.dp) },
                    highlighted = currentSong?.artistId == artist.id,
                )
            }

            SearchFilterType.PLAYLISTS -> playlistItems(playlists, playerViewModel, actions)
        }
    }
}

private class LibraryActions(
    val playSong: (Song) -> Unit,
    val playAlbum: (Album) -> Unit,
    val openAlbum: (Album) -> Unit,
    val playArtist: (Artist) -> Unit,
    val openArtist: (Artist) -> Unit,
    val playPlaylist: (Playlist) -> Unit,
    val openPlaylist: (Playlist) -> Unit,
)

@Composable
private fun queueNameFor(query: String): String {
    val trimmed = query.trim()
    return if (trimmed.isEmpty()) stringResource(R.string.search_rv_queue_default)
    else stringResource(R.string.search_rv_queue_name, trimmed)
}

@Composable
private fun LibraryTopCard(top: LibraryTop, actions: LibraryActions, currentSong: Song?) {
    when (top) {
        is LibraryTop.ArtistTop -> com.twilighty.lmusic.presentation.screens.search.components.SearchTopResultCard(
            title = top.artist.name,
            typeLabel = "${stringResource(R.string.search_rv_type_artist)} · ${formatSongCount(top.artist.songCount)}",
            art = { YuyuAvatar(model = top.artist.effectiveImageUrl, name = top.artist.name, size = 96.dp) },
            onClick = { actions.openArtist(top.artist) },
            onPlay = { actions.playArtist(top.artist) },
            highlighted = currentSong?.artistId == top.artist.id,
        )
        is LibraryTop.AlbumTop -> com.twilighty.lmusic.presentation.screens.search.components.SearchTopResultCard(
            title = top.album.title,
            typeLabel = listOf(stringResource(R.string.search_rv_type_album), top.album.artist).filter { it.isNotBlank() }.joinToString(" · "),
            art = { YuyuArt(model = top.album.albumArtUriString, title = top.album.title, size = 96.dp, shape = YuyuShapes.lg) },
            onClick = { actions.openAlbum(top.album) },
            onPlay = { actions.playAlbum(top.album) },
            highlighted = currentSong?.albumId == top.album.id,
        )
        is LibraryTop.SongTop -> com.twilighty.lmusic.presentation.screens.search.components.SearchTopResultCard(
            title = top.song.title,
            typeLabel = listOf(stringResource(R.string.search_rv_type_song), top.song.displayArtist).filter { it.isNotBlank() }.joinToString(" · "),
            art = { YuyuArt(model = top.song.albumArtUriString, title = top.song.album.ifBlank { top.song.title }, size = 96.dp, shape = YuyuShapes.lg) },
            onClick = { actions.playSong(top.song) },
            onPlay = { actions.playSong(top.song) },
            highlighted = currentSong?.id == top.song.id,
        )
    }
}

private fun LazyListScope.songSection(
    songs: List<Song>,
    limit: Int,
    keyPrefix: String,
    titleRes: Int?,
    onSeeAll: (() -> Unit)?,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (Song) -> Unit,
    onPlay: (Song) -> Unit,
) {
    if (songs.isEmpty()) return
    if (titleRes != null) {
        val more = songs.size > limit
        item(key = "${keyPrefix}_header", contentType = "header") {
            SearchSectionTitle(
                title = stringResource(titleRes),
                actionLabel = if (more && onSeeAll != null) stringResource(R.string.search_rv_see_all) else null,
                onAction = if (more) onSeeAll else null,
            )
        }
    } else {
        item(key = "${keyPrefix}_top_space") { Spacer(Modifier.height(4.dp)) }
    }
    items(songs.take(limit), key = { "${keyPrefix}_${it.id}" }, contentType = { "song" }) { song ->
        EnhancedSongListItem(
            modifier = Modifier.padding(horizontal = SearchGutter, vertical = 2.dp),
            song = song,
            // Only the current row is told about play/pause, so the other rows skip when it toggles.
            isPlaying = isPlaying && currentPlayingSongId == song.id,
            isCurrentSong = currentPlayingSongId == song.id,
            onMoreOptionsClick = onSongMoreOptionsClick,
            onClick = { onPlay(song) },
        )
    }
}

private fun LazyListScope.playlistItems(
    playlists: List<Playlist>,
    playerViewModel: PlayerViewModel,
    actions: LibraryActions,
) {
    items(playlists, key = { "playlist_${it.id}" }, contentType = { "playlist" }) { playlist ->
        val playlistSongs by remember(playlist.songIds, playerViewModel) {
            playerViewModel.observeSongs(playlist.songIds)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        SearchResultRow(
            title = playlist.name,
            subtitle = "${stringResource(R.string.search_rv_type_playlist)} · ${formatSongCount(playlist.songIds.size)}",
            onClick = { actions.openPlaylist(playlist) },
            onPlay = { actions.playPlaylist(playlist) },
            leading = { PlaylistCover(playlist = playlist, playlistSongs = playlistSongs, size = 56.dp) },
        )
    }
}

/**
 * While an online chip is on, the few library songs that match come first, so a song the user
 * already has is never hidden behind the online results. These are local results only.
 */
private fun LazyListScope.libraryMatchesItems(
    query: String,
    results: List<SearchResultItem>,
    playerViewModel: PlayerViewModel,
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (Song) -> Unit,
    onResultUsed: () -> Unit,
) {
    val songs = results.mapNotNull { (it as? SearchResultItem.SongItem)?.song }
    if (songs.isEmpty()) return
    item(key = "from_library_header", contentType = "header") {
        SearchSectionTitle(stringResource(R.string.search_rv_from_library))
    }
    val shown = songs.take(PREVIEW_LIBRARY_SONGS_ONLINE)
    items(shown, key = { "from_library_${it.id}" }, contentType = { "song" }) { song ->
        val queueName = queueNameFor(query)
        EnhancedSongListItem(
            modifier = Modifier.padding(horizontal = SearchGutter, vertical = 2.dp),
            song = song,
            // Only the current row is told about play/pause, so the other rows skip when it toggles.
            isPlaying = isPlaying && currentPlayingSongId == song.id,
            isCurrentSong = currentPlayingSongId == song.id,
            onMoreOptionsClick = onSongMoreOptionsClick,
            onClick = {
                playerViewModel.showAndPlaySong(song, songs, queueName)
                onResultUsed()
            },
        )
    }
}
