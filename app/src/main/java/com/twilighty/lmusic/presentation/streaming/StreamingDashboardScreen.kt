package com.twilighty.lmusic.presentation.streaming

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.stream.StreamingCollection
import com.twilighty.lmusic.data.stream.StreamingShelf
import com.twilighty.lmusic.data.stream.StreamingTrack
import com.twilighty.lmusic.presentation.components.MiniPlayerHeight
import com.twilighty.lmusic.presentation.components.PlaylistBottomSheet
import com.twilighty.lmusic.presentation.components.SongInfoBottomSheet
import com.twilighty.lmusic.presentation.components.resolveNavBarOccupiedHeight
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.viewmodel.PlaylistViewModel
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuActionRow
import com.twilighty.lmusic.presentation.yuyu.YuyuArt
import com.twilighty.lmusic.presentation.yuyu.YuyuAvatar
import com.twilighty.lmusic.presentation.yuyu.YuyuAvatarHeader
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuCallout
import com.twilighty.lmusic.presentation.yuyu.YuyuCollectionHeader
import com.twilighty.lmusic.presentation.yuyu.YuyuDetailAppBar
import com.twilighty.lmusic.presentation.yuyu.YuyuDialog
import com.twilighty.lmusic.presentation.yuyu.YuyuEmptyState
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuPlayShuffleRow
import com.twilighty.lmusic.presentation.yuyu.YuyuSearchBar
import com.twilighty.lmusic.presentation.yuyu.YuyuSectionHeader
import com.twilighty.lmusic.presentation.yuyu.YuyuSegmented
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuSheetHandle
import com.twilighty.lmusic.presentation.yuyu.YuyuSheetShape
import com.twilighty.lmusic.presentation.yuyu.YuyuToast
import com.twilighty.lmusic.presentation.yuyu.YuyuTopBar
import com.twilighty.lmusic.presentation.yuyu.YuyuType

private val TabLabels = listOf("Feed", "Library", "Search")

/**
 * The screen of a streaming service: Feed, Library and Search tabs, and playlist,
 * album and artist pages, on the Yuyu design system. [toSong] turns a track into the
 * library song the player queues. [onOpenSettings] opens the service's settings and
 * [onNavigate] follows routes from the song options sheet (album, artist, genre).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : StreamingTrack, C : StreamingCollection> StreamingDashboardScreen(
    viewModel: StreamingDashboardViewModel<T, C>,
    playerViewModel: PlayerViewModel,
    toSong: (T) -> Song,
    searchLabel: String,
    signInBody: String,
    onSignIn: () -> Unit,
    onBack: () -> Unit,
    brandColor: Color,
    brandIcon: ImageVector,
    onOpenSettings: (() -> Unit)? = null,
    onNavigate: ((String) -> Unit)? = null,
) {
    val loggedIn by viewModel.isLoggedIn.collectAsStateWithLifecycle()
    val accountName by viewModel.accountName.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val serviceName = viewModel.serviceName
    val page = state.openPage

    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val miniPlayerVisible = stablePlayerState.currentSong != null
    val bottomPadding by animateDpAsState(
        targetValue = (if (miniPlayerVisible) MiniPlayerHeight + 16.dp else 16.dp) + systemNavBarInset + 16.dp,
        label = "streamingBottomPadding",
    )

    var showSongSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    val actions = StreamingRowActions<T, C>(
        currentSongId = stablePlayerState.currentSong?.id,
        isPlaying = stablePlayerState.isPlaying,
        songIdOf = { toSong(it).id },
        play = { tracks, start, queueName ->
            viewModel.prepareQueue(tracks, start)
            playerViewModel.playSongs(tracks.map(toSong), toSong(start), queueName)
        },
        open = viewModel::openCollection,
        more = { track ->
            viewModel.saveForOptions(track)
            playerViewModel.selectSongForInfo(toSong(track))
            showSongSheet = true
        },
        download = { viewModel.download(listOf(it)) },
    )

    LaunchedEffect(loggedIn) { viewModel.onSession(loggedIn) }
    BackHandler(enabled = state.canGoBack) { viewModel.closePage() }

    val homeListState = rememberLazyListState()
    // The page being closed stays drawn while it fades out.
    var shownPage by remember { mutableStateOf(page) }
    if (page != null && page != shownPage) shownPage = page

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Yuyu.canvas)
    ) {
        AnimatedContent(
            targetState = page != null,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "streamingPage",
        ) { pageOpen ->
            val page = shownPage
            if (pageOpen && page != null) {
                val pageListState = remember(state.pageDepth, page.origin?.key) { LazyListState() }
                StreamingPageContent(
                    page = page,
                    loading = state.loading,
                    error = state.error,
                    listState = pageListState,
                    bottomPadding = bottomPadding,
                    actions = actions,
                    onBack = viewModel::closePage,
                    onRetry = viewModel::retry,
                    onDownloadAll = { viewModel.download(page.tracks) },
                    onImport = viewModel::importOpenPage,
                )
            } else {
                StreamingHome(
                    viewModel = viewModel,
                    state = state,
                    loggedIn = loggedIn,
                    accountName = accountName,
                    listState = homeListState,
                    bottomPadding = bottomPadding,
                    actions = actions,
                    searchLabel = searchLabel,
                    signInBody = signInBody,
                    brandColor = brandColor,
                    brandIcon = brandIcon,
                    onBack = onBack,
                    onSignIn = onSignIn,
                    onAccount = { showAccountSheet = true },
                    onOpenSettings = onOpenSettings,
                )
            }
        }

        StatusToast(
            status = state.status,
            onDismiss = viewModel::dismissStatus,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = bottomPadding - 8.dp),
        )
    }

    if (showAccountSheet) {
        AccountSheet(
            serviceName = serviceName,
            accountName = accountName,
            brandColor = brandColor,
            brandIcon = brandIcon,
            onSignOut = {
                showAccountSheet = false
                confirmSignOut = true
            },
            onOpenSettings = onOpenSettings?.let { open -> { showAccountSheet = false; open() } },
            onDismiss = { showAccountSheet = false },
        )
    }

    if (confirmSignOut) {
        YuyuDialog(
            onDismissRequest = { confirmSignOut = false },
            title = "Sign out of $serviceName?",
            body = "Your library and likes stop syncing. Feed, search, play and downloads keep working, and songs you saved stay in LMusic.",
            actions = {
                YuyuButton(text = "Cancel", onClick = { confirmSignOut = false }, style = YuyuButtonStyle.Secondary, size = YuyuButtonSize.Small)
                YuyuButton(
                    text = "Sign out",
                    onClick = {
                        confirmSignOut = false
                        viewModel.logout()
                    },
                    style = YuyuButtonStyle.Danger,
                    size = YuyuButtonSize.Small,
                )
            },
        )
    }

    if (showSongSheet) {
        StreamingSongSheet(
            playerViewModel = playerViewModel,
            onNavigate = onNavigate,
            onDismiss = { showSongSheet = false },
        )
    }
}

// ---------------------------------------------------------------- Feed / Library / Search

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun <T : StreamingTrack, C : StreamingCollection> StreamingHome(
    viewModel: StreamingDashboardViewModel<T, C>,
    state: StreamingDashboardState<T, C>,
    loggedIn: Boolean,
    accountName: String,
    listState: LazyListState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    actions: StreamingRowActions<T, C>,
    searchLabel: String,
    signInBody: String,
    brandColor: Color,
    brandIcon: ImageVector,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onAccount: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    val serviceName = viewModel.serviceName
    val tab = state.tab
    val shelves = when (tab) {
        StreamingTab.FEED -> state.feed
        StreamingTab.LIBRARY -> state.library
        StreamingTab.SEARCH -> state.searchResults
    }
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val submit: (String) -> Unit = { text ->
        if (text.isNotBlank()) {
            query = text
            focusManager.clearFocus()
            viewModel.search(text)
        }
    }
    val signedOutLibrary = tab == StreamingTab.LIBRARY && !loggedIn
    val showReload = tab != StreamingTab.SEARCH && !signedOutLibrary

    LaunchedEffect(tab) {
        if (tab == StreamingTab.SEARCH && query.isEmpty() && state.searchedQuery == null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    PullToRefreshBox(
        isRefreshing = state.loading && shelves.isNotEmpty(),
        onRefresh = viewModel::retry,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "top-bar", contentType = "top-bar") {
                YuyuTopBar(
                    title = serviceName,
                    kicker = if (loggedIn) accountName.ifBlank { "Signed in" } else "Not signed in",
                    // "YouTube Music" doesn't fit in h2 next to Sign in and Settings on a phone.
                    titleStyle = if (serviceName.length > 10) YuyuType.h3 else YuyuType.h2,
                    navigationIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            YuyuIconButton(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = onBack)
                            StreamingServiceBadge(color = brandColor, icon = brandIcon, size = 30.dp)
                        }
                    },
                    onSettingsClick = onOpenSettings,
                    actions = {
                        if (loggedIn) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = "Account", onClick = onAccount),
                                contentAlignment = Alignment.Center,
                            ) {
                                YuyuAvatar(model = null, name = accountName.ifBlank { serviceName }, size = 36.dp)
                            }
                        } else {
                            // An icon (same size as the signed-in avatar) so the service name fits;
                            // the kicker says "Not signed in" and Library has the full sign-in card.
                            YuyuIconButton(
                                imageVector = Icons.AutoMirrored.Rounded.Login,
                                contentDescription = "Sign in to $serviceName",
                                onClick = onSignIn,
                                style = YuyuIconButtonStyle.Outline,
                            )
                        }
                    },
                )
            }

            stickyHeader(key = "tabs", contentType = "tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Yuyu.canvas)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YuyuSegmented(
                        options = TabLabels,
                        selectedIndex = tab.ordinal,
                        onSelect = { viewModel.selectTab(StreamingTab.entries[it]) },
                    )
                    Spacer(Modifier.weight(1f))
                    if (showReload) {
                        YuyuIconButton(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload",
                            onClick = viewModel::reload,
                            style = YuyuIconButtonStyle.Tonal,
                            size = 40.dp,
                            iconSize = 20.dp,
                            enabled = !state.loading,
                        )
                    }
                }
            }

            when (tab) {
                StreamingTab.SEARCH -> {
                    item(key = "search-bar", contentType = "search-bar") {
                        YuyuSearchBar(
                            query = query,
                            onQueryChange = {
                                query = it
                                viewModel.suggest(it)
                            },
                            onSearch = submit,
                            placeholder = searchLabel,
                            focusRequester = focusRequester,
                            onClear = {
                                query = ""
                                viewModel.suggest("")
                                runCatching { focusRequester.requestFocus() }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    if (state.suggestions.isNotEmpty() && query.isNotBlank()) {
                        items(state.suggestions, key = { "suggestion-$it" }, contentType = { "suggestion" }) { suggestion ->
                            StreamingSuggestionRow(
                                text = suggestion,
                                onPick = { submit(suggestion) },
                                onFill = {
                                    query = suggestion
                                    viewModel.suggest(suggestion)
                                },
                            )
                        }
                    }
                    when {
                        state.loading -> items(6, key = { "search-skeleton-$it" }) { TrackRowSkeleton() }
                        state.error != null && state.searchedQuery != null -> item(key = "search-error") {
                            ErrorCallout(
                                title = "Search failed.",
                                message = state.error,
                                onRetry = viewModel::retry,
                            )
                        }
                        query.isBlank() || state.searchedQuery == null -> {
                            if (state.recentSearches.isNotEmpty()) {
                                item(key = "recent-header") {
                                    YuyuSectionHeader(
                                        title = "Recent searches",
                                        actionLabel = "Clear",
                                        onAction = viewModel::clearRecentSearches,
                                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
                                    )
                                }
                                items(state.recentSearches, key = { "recent-$it" }, contentType = { "recent" }) { recent ->
                                    StreamingRecentRow(
                                        text = recent,
                                        onPick = { submit(recent) },
                                        onRemove = { viewModel.removeRecentSearch(recent) },
                                    )
                                }
                            } else if (state.suggestions.isEmpty()) {
                                item(key = "search-empty") {
                                    YuyuEmptyState(
                                        title = "Search $serviceName",
                                        body = "Find songs, albums, artists and playlists, or paste a $serviceName link.",
                                        icon = rememberVectorPainter(Icons.Rounded.Search),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                    )
                                }
                            }
                        }
                        shelves.none { it.tracks.isNotEmpty() || it.playlists.isNotEmpty() } -> item(key = "search-none") {
                            YuyuEmptyState(
                                title = "No results",
                                body = "Nothing on $serviceName matches “${state.searchedQuery}”. Try other words or check the spelling.",
                                icon = rememberVectorPainter(Icons.Rounded.Search),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                            )
                        }
                        else -> streamingShelfItems(
                            shelves = shelves,
                            keyPrefix = "search",
                            fallbackTitle = serviceName,
                            expanded = expanded,
                            actions = actions,
                            listMode = { true },
                        )
                    }
                }

                StreamingTab.FEED, StreamingTab.LIBRARY -> when {
                    signedOutLibrary -> item(key = "sign-in") {
                        StreamingSignInCard(
                            serviceName = serviceName,
                            body = signInBody,
                            brandColor = brandColor,
                            brandIcon = brandIcon,
                            onSignIn = onSignIn,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                    state.loading && shelves.isEmpty() -> items(3, key = { "shelf-skeleton-$it" }) { ShelfSkeleton() }
                    state.error != null && shelves.isEmpty() -> item(key = "tab-error") {
                        ErrorCallout(
                            title = "Couldn't load $serviceName.",
                            message = state.error,
                            onRetry = viewModel::retry,
                        )
                    }
                    shelves.isEmpty() -> item(key = "tab-empty") {
                        YuyuEmptyState(
                            title = if (tab == StreamingTab.LIBRARY) "Your library is empty" else "Nothing here yet",
                            body = if (tab == StreamingTab.LIBRARY) {
                                "Playlists, albums and artists you save on $serviceName show up here."
                            } else {
                                "Pull down to refresh, or search for something to play."
                            },
                            icon = rememberVectorPainter(if (tab == StreamingTab.LIBRARY) Icons.Rounded.LibraryMusic else Icons.Rounded.MusicNote),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        ) {
                            YuyuButton(text = "Reload", onClick = viewModel::reload, style = YuyuButtonStyle.Secondary, size = YuyuButtonSize.Small)
                        }
                    }
                    else -> {
                        if (state.error != null && !state.loading) {
                            item(key = "tab-refresh-error") {
                                ErrorCallout(title = "Couldn't refresh.", message = state.error, onRetry = viewModel::retry)
                            }
                        }
                        streamingShelfItems(
                            shelves = shelves,
                            keyPrefix = tab.name.lowercase(),
                            fallbackTitle = serviceName,
                            expanded = expanded,
                            actions = actions,
                            listMode = { shelf -> shelf.playlists.isEmpty() && shelf.tracks.size > 8 },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Playlist / album / artist page

@Composable
private fun <T : StreamingTrack, C : StreamingCollection> StreamingPageContent(
    page: StreamingPage<T, C>,
    loading: Boolean,
    error: String?,
    listState: LazyListState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    actions: StreamingRowActions<T, C>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onDownloadAll: () -> Unit,
    onImport: () -> Unit,
) {
    val origin = page.origin
    val isArtist = origin?.isArtist == true || (page.tracks.isEmpty() && page.shelves.isNotEmpty())
    val tracks = remember(page.tracks) { page.tracks.distinctBy { it.key } }
    // An artist page plays its first song shelf (top songs).
    val playable = if (isArtist) page.shelves.firstOrNull { it.tracks.isNotEmpty() }?.tracks.orEmpty() else tracks
    val headerScrolledAway by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val importable = page.source?.importable == true && tracks.isNotEmpty()

    Column(Modifier.fillMaxSize()) {
        YuyuDetailAppBar(
            onBack = onBack,
            title = if (headerScrolledAway) page.title else null,
            actions = {
                if (importable) {
                    YuyuIconButton(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Import as LMusic playlist",
                        onClick = onImport,
                    )
                }
            },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding),
        ) {
            item(key = "page-header", contentType = "page-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (isArtist) {
                        YuyuAvatarHeader(
                            title = page.title,
                            caption = origin?.subtitle?.takeIf { it.isNotBlank() } ?: "Artist",
                        ) {
                            YuyuAvatar(model = origin?.thumbnailUrl, name = page.title, size = 168.dp)
                        }
                    } else {
                        val totalMs = tracks.sumOf { it.durationMs }
                        val caption = if (tracks.isEmpty()) null else {
                            listOfNotNull(
                                if (tracks.size == 1) "1 song" else "${tracks.size} songs",
                                formatTotalDuration(totalMs),
                            ).joinToString(" · ")
                        }
                        YuyuCollectionHeader(
                            overline = if (origin?.isAlbum == true) "Album" else "Playlist",
                            title = page.title,
                            titleColor = Yuyu.accentText,
                            subtitle = origin?.subtitle?.takeIf { it.isNotBlank() },
                            caption = caption,
                        ) {
                            YuyuArt(model = origin?.thumbnailUrl, title = page.title, size = 148.dp, shape = YuyuShapes.lg)
                        }
                    }
                    if (playable.isNotEmpty() || loading) {
                        YuyuPlayShuffleRow(
                            enabled = playable.isNotEmpty(),
                            onPlay = { playable.firstOrNull()?.let { actions.play(playable, it, page.title) } },
                            onShuffle = {
                                val shuffled = playable.shuffled()
                                shuffled.firstOrNull()?.let { actions.play(shuffled, it, page.title) }
                            },
                        )
                    }
                    if (!isArtist && tracks.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StreamingSmallButton(text = "Download all", icon = Icons.Rounded.Download, onClick = onDownloadAll)
                            if (importable) {
                                StreamingSmallButton(text = "Import", icon = Icons.AutoMirrored.Rounded.PlaylistAdd, onClick = onImport)
                            }
                        }
                    }
                }
            }

            if (error != null && !loading) {
                item(key = "page-error") {
                    ErrorCallout(title = "Couldn't open ${page.title}.", message = error, onRetry = onRetry)
                }
            }

            if (loading && tracks.isEmpty() && page.shelves.isEmpty()) {
                items(8, key = { "page-skeleton-$it" }) { TrackRowSkeleton() }
            }

            items(tracks, key = { "page-t-${it.key}" }, contentType = { "track-row" }) { track ->
                StreamingTrackRow(
                    track = track,
                    isCurrent = actions.currentSongId == actions.songIdOf(track),
                    isPlaying = actions.isPlaying,
                    onClick = { actions.play(tracks, track, page.title) },
                    onMore = { actions.more(track) },
                    onDownload = { actions.download(track) },
                )
            }

            streamingShelfItems(
                shelves = page.shelves,
                keyPrefix = "page",
                fallbackTitle = page.title,
                expanded = expanded,
                actions = actions,
                // Artist pages: songs as a list, albums and similar artists as carousels.
                listMode = { shelf -> shelf.playlists.isEmpty() },
            )
        }
    }
}

// ---------------------------------------------------------------- Shared pieces

@Composable
private fun ErrorCallout(title: String, message: String?, onRetry: () -> Unit) {
    YuyuCallout(
        boldText = title,
        text = message.orEmpty(),
        icon = rememberVectorPainter(Icons.Rounded.ErrorOutline),
        actionLabel = "Retry",
        onAction = onRetry,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun StatusToast(status: StreamingStatus?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    // Keep the last message while the toast slides away.
    var shown by remember { mutableStateOf(status) }
    if (status != null && status != shown) shown = status
    AnimatedVisibility(
        visible = status != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        val current = shown ?: return@AnimatedVisibility
        YuyuToast(
            text = current.text,
            actionLabel = if (current.kind == StreamingStatusKind.PROGRESS) null else "Dismiss",
            onAction = onDismiss,
            icon = {
                when (current.kind) {
                    StreamingStatusKind.PROGRESS -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    StreamingStatusKind.SUCCESS -> Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF86EFAC), modifier = Modifier.size(18.dp))
                    StreamingStatusKind.ERROR -> Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                    StreamingStatusKind.INFO -> Icon(Icons.Rounded.Info, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSheet(
    serviceName: String,
    accountName: String,
    brandColor: Color,
    brandIcon: ImageVector,
    onSignOut: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = YuyuSheetShape,
        containerColor = Yuyu.canvas,
        dragHandle = { YuyuSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box {
                    YuyuAvatar(model = null, name = accountName.ifBlank { serviceName }, size = 56.dp)
                    Box(Modifier.align(Alignment.BottomEnd)) {
                        StreamingServiceBadge(color = brandColor, icon = brandIcon, size = 22.dp)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        accountName.ifBlank { "Signed in" },
                        style = YuyuType.h3,
                        color = Yuyu.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("Signed in to $serviceName", style = YuyuType.meta, color = Yuyu.textMuted)
                }
            }
            Spacer(Modifier.height(4.dp))
            if (onOpenSettings != null) {
                YuyuActionRow(
                    text = "$serviceName settings",
                    subtitle = "Streaming and download quality",
                    icon = androidx.compose.ui.res.painterResource(com.twilighty.lmusic.R.drawable.rounded_settings_24),
                    onClick = onOpenSettings,
                )
            }
            YuyuActionRow(
                text = "Sign out",
                icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.Logout),
                danger = true,
                onClick = onSignOut,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** The app's song options sheet for a streamed song (like, playlists, radio, video). */
@Composable
private fun StreamingSongSheet(
    playerViewModel: PlayerViewModel,
    onNavigate: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val song by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val playlistViewModel: PlaylistViewModel = hiltViewModel()
    var showPlaylistSheet by remember { mutableStateOf(false) }
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val current = song ?: return

    SongInfoBottomSheet(
        song = current,
        isFavorite = current.id in favoriteIds,
        onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(current) },
        onDismiss = onDismiss,
        onPlaySong = {
            playerViewModel.showAndPlaySong(current)
            onDismiss()
        },
        onAddToQueue = {
            playerViewModel.addSongToQueue(current)
            onDismiss()
        },
        onAddNextToQueue = {
            playerViewModel.addSongNextToQueue(current)
            onDismiss()
        },
        onAddToPlayList = { showPlaylistSheet = true },
        onDeleteFromDevice = playerViewModel::deleteFromDevice,
        onNavigateToAlbum = {
            onNavigate?.invoke(Screen.AlbumDetail.createRoute(current.albumId))
            onDismiss()
        },
        onNavigateToArtist = {
            onNavigate?.invoke(Screen.ArtistDetail.createRoute(current.artistId))
            onDismiss()
        },
        onNavigateToGenre = {
            current.genre?.let { onNavigate?.invoke(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8"))) }
            onDismiss()
        },
        onEditSong = { newTitle, newArtist, newAlbum, newGenre, newLyrics, newTrackNumber, newDiscNumber, trackGain, albumGain, coverArtUpdate ->
            playerViewModel.editSongMetadata(
                current, newTitle, newArtist, newAlbum, newGenre, newLyrics,
                newTrackNumber, newDiscNumber, trackGain, albumGain, coverArtUpdate,
            )
        },
        generateAiMetadata = { fields -> playerViewModel.generateAiMetadata(current, fields) },
        removeFromListTrigger = {},
    )
    if (showPlaylistSheet) {
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = listOf(current),
            onDismiss = { showPlaylistSheet = false },
            bottomBarHeight = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode),
            playerViewModel = playerViewModel,
        )
    }
}

/** The service's suggestions for the text being typed (used by the main Search screen too). */
@Composable
fun StreamingSearchSuggestions(
    suggestions: List<String>,
    onPick: (String) -> Unit,
) {
    if (suggestions.isEmpty()) return
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        suggestions.forEach { suggestion ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(YuyuShapes.md)
                    .clickable(role = Role.Button) { onPick(suggestion) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Yuyu.textMuted,
                )
                Text(
                    suggestion,
                    style = YuyuType.body,
                    color = Yuyu.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
