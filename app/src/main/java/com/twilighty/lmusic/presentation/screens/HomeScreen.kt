package com.twilighty.lmusic.presentation.screens

import com.twilighty.lmusic.presentation.navigation.navigateSafely
import com.twilighty.lmusic.presentation.settings.SettingsPage
import com.twilighty.lmusic.presentation.settings.openSettingsPage
import com.twilighty.lmusic.presentation.navigation.navigateToTopLevelSafely

import android.content.Intent
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.OfflineSongFilter
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.presentation.components.ChangelogBottomSheet
import com.twilighty.lmusic.presentation.netease.dashboard.NeteaseDashboardViewModel
import com.twilighty.lmusic.presentation.ytmusic.dashboard.YouTubeMusicDashboardViewModel
import com.twilighty.lmusic.presentation.jellyfin.dashboard.JellyfinDashboardViewModel
import com.twilighty.lmusic.presentation.navidrome.dashboard.NavidromeDashboardViewModel
import com.twilighty.lmusic.presentation.qqmusic.dashboard.QqMusicDashboardViewModel
import com.twilighty.lmusic.presentation.yuyu.YuyuHomeHeader
import com.twilighty.lmusic.presentation.yuyu.YuyuMixTile
import com.twilighty.lmusic.presentation.yuyu.YuyuRecentlyPlayedRow
import com.twilighty.lmusic.presentation.yuyu.YuyuWeekStats
import com.twilighty.lmusic.presentation.yuyu.MadeForYouMix
import com.twilighty.lmusic.presentation.yuyu.YuyuHomeViewModel
import com.twilighty.lmusic.presentation.yuyu.YuyuMadeForYouRow
import com.twilighty.lmusic.presentation.yuyu.YuyuSongCoverRow
import com.twilighty.lmusic.presentation.yuyu.YuyuTopArtistsRow
import com.twilighty.lmusic.presentation.components.MiniPlayerHeight
import com.twilighty.lmusic.presentation.components.NavBarContentHeight
import com.twilighty.lmusic.presentation.components.RecentlyPlayedSectionMinSongsToShow
import com.twilighty.lmusic.presentation.model.collectRecentlyPlayedSongIds
import com.twilighty.lmusic.presentation.model.mapRecentlyPlayedSongs
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.components.StreamingProviderSheet
import com.twilighty.lmusic.presentation.telegram.auth.TelegramLoginActivity
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.viewmodel.SettingsViewModel
import com.twilighty.lmusic.presentation.viewmodel.StatsViewModel
import com.twilighty.lmusic.ui.theme.ExpTitleTypography
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import androidx.compose.ui.res.stringResource

private const val HomeLoadingPlaceholderMinDurationMillis = 1200L

// Modern HomeScreen with collapsible top bar and staggered grid layout
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    paddingValuesParent: PaddingValues,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    neteaseViewModel: NeteaseDashboardViewModel = hiltViewModel(),
    qqMusicViewModel: QqMusicDashboardViewModel = hiltViewModel(),
    navidromeViewModel: NavidromeDashboardViewModel = hiltViewModel(),
    jellyfinViewModel: JellyfinDashboardViewModel = hiltViewModel(),
    youTubeMusicViewModel: YouTubeMusicDashboardViewModel = hiltViewModel(),
    jioSaavnViewModel: com.twilighty.lmusic.presentation.jiosaavn.dashboard.JioSaavnDashboardViewModel = hiltViewModel(),
    yuyuHomeViewModel: YuyuHomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    // DETECTAR MODO BENCHMARK
    val isBenchmarkMode = remember {
        (context as? android.app.Activity)?.intent?.getBooleanExtra("is_benchmark", false) ?: false
    }
    val statsViewModel: StatsViewModel = hiltViewModel()
    // Your mix and Daily mix are local only: added files and downloads, never streams.
    val allDailyMixSongs by playerViewModel.dailyMixSongs.collectAsStateWithLifecycle()
    val allCuratedYourMixSongs by playerViewModel.yourMixSongs.collectAsStateWithLifecycle()
    val allHomeMixPreviewSongs by playerViewModel.homeMixPreviewSongs.collectAsStateWithLifecycle()
    val dailyMixSongs = remember(allDailyMixSongs) {
        OfflineSongFilter.filter(allDailyMixSongs).toImmutableList()
    }
    val curatedYourMixSongs = remember(allCuratedYourMixSongs) {
        OfflineSongFilter.filter(allCuratedYourMixSongs).toImmutableList()
    }
    val homeMixPreviewSongs = remember(allHomeMixPreviewSongs) {
        OfflineSongFilter.filter(allHomeMixPreviewSongs).toImmutableList()
    }
    val playbackHistory by playerViewModel.playbackHistory.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val usesFallbackHomeMix = remember(curatedYourMixSongs, dailyMixSongs) {
        curatedYourMixSongs.isEmpty() && dailyMixSongs.isEmpty()
    }
    val yourMixSongs = remember(curatedYourMixSongs, dailyMixSongs, homeMixPreviewSongs) {
        when {
            curatedYourMixSongs.isNotEmpty() -> curatedYourMixSongs
            dailyMixSongs.isNotEmpty() -> dailyMixSongs
            else -> homeMixPreviewSongs
        }
    }
    var homePlaceholderRefreshGeneration by rememberSaveable { mutableIntStateOf(0) }
    var hasHomeLoadingMinimumElapsed by rememberSaveable(homePlaceholderRefreshGeneration) {
        mutableStateOf(false)
    }

    LaunchedEffect(homePlaceholderRefreshGeneration, yourMixSongs.isEmpty()) {
        if (yourMixSongs.isEmpty()) {
            hasHomeLoadingMinimumElapsed = false
            delay(HomeLoadingPlaceholderMinDurationMillis)
            hasHomeLoadingMinimumElapsed = true
        } else {
            hasHomeLoadingMinimumElapsed = true
        }
    }

    val shouldShowYourMixLoadingPlaceholder = yourMixSongs.isEmpty() && !hasHomeLoadingMinimumElapsed
    val recentSongIds = remember(playbackHistory) {
        collectRecentlyPlayedSongIds(
            playbackHistory = playbackHistory,
            maxItems = 64
        )
    }
    val recentlyPlayedSourceSongsInitialValue = remember(recentSongIds) {
        if (recentSongIds.isEmpty()) persistentListOf<Song>() else null
    }
    val recentlyPlayedSourceSongs by remember(recentSongIds, playerViewModel) {
        playerViewModel.observeSongs(recentSongIds)
            .map<List<Song>, List<Song>?> { it }
    }.collectAsStateWithLifecycle(initialValue = recentlyPlayedSourceSongsInitialValue)
    val latestRecentlyPlayedSongs = remember(playbackHistory, recentlyPlayedSourceSongs) {
        val sourceSongs = recentlyPlayedSourceSongs ?: return@remember emptyList()
        mapRecentlyPlayedSongs(
            playbackHistory = playbackHistory,
            songs = sourceSongs,
            maxItems = 64
        )
    }
    // Keep the visible Home snapshot stable and only refresh it once the screen is off-screen.
    var recentlyPlayedSongs by remember { mutableStateOf(latestRecentlyPlayedSongs) }
    val latestRecentlyPlayedSongsState = rememberUpdatedState(latestRecentlyPlayedSongs)

    LaunchedEffect(latestRecentlyPlayedSongs, lifecycleOwner) {
        val isHomeVisible = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (recentlyPlayedSongs.isEmpty() || !isHomeVisible) {
            recentlyPlayedSongs = latestRecentlyPlayedSongs
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                recentlyPlayedSongs = latestRecentlyPlayedSongsState.value
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val recentlyPlayedQueue = remember(recentlyPlayedSongs) {
        recentlyPlayedSongs.map { it.song }.toImmutableList()
    }

    ReportDrawnWhen {
        yourMixSongs.isNotEmpty() || hasHomeLoadingMinimumElapsed || isBenchmarkMode
    }

    val yourMixSong: String = "Today's Mix for you"

    // 2) Observar sólo el currentSong (o null) para saber si mostrar padding
    val currentSong by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong }
    }.collectAsStateWithLifecycle(initialValue = null)

    // 3) Observe shuffle state for sync
    val isShuffleEnabled by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState
            .map { it.isShuffleEnabled }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)


    // Yuyu Home data: "Made for you" rule-based mixes, recently added, top artists.
    val recentlyAddedSongs by yuyuHomeViewModel.recentlyAdded.collectAsStateWithLifecycle()
    val favouriteSongs by yuyuHomeViewModel.favourites.collectAsStateWithLifecycle()
    val smartMixes by yuyuHomeViewModel.smartMixes.collectAsStateWithLifecycle()
    val forgottenFavourites by yuyuHomeViewModel.forgottenFavourites.collectAsStateWithLifecycle()
    val topArtists by yuyuHomeViewModel.topArtists.collectAsStateWithLifecycle()
    DisposableEffect(lifecycleOwner, yuyuHomeViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) yuyuHomeViewModel.refreshIfStale()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val madeForYouMixes = remember(dailyMixSongs, favouriteSongs, forgottenFavourites) {
        buildList {
            if (dailyMixSongs.isNotEmpty()) add(
                MadeForYouMix("daily", "Daily mix", "${dailyMixSongs.size} songs picked for today", dailyMixSongs)
            )
            if (favouriteSongs.isNotEmpty()) add(
                MadeForYouMix("favourites", "Liked songs", "Everything you have liked", favouriteSongs)
            )
            if (forgottenFavourites.isNotEmpty()) add(
                MadeForYouMix("forgotten", "Forgotten favourites", "Not played in a month", forgottenFavourites)
            )
        }
    }

    // Padding inferior si hay canción en reproducción
    val bottomPadding = if (currentSong != null) MiniPlayerHeight else 0.dp

    // Written here, read only inside the two sheet hosts at the bottom: opening or closing a sheet must
    // not recompose the whole Home screen (see HomeStreamingProviderSheetHost).
    var showChangelogBottomSheet by remember { mutableStateOf(false) }
    var showStreamingProviderSheet by remember { mutableStateOf(false) }
    LocalContext.current

    val homeStatsOverview by statsViewModel.homeOverview.collectAsStateWithLifecycle()
    LaunchedEffect(homeStatsOverview) {
        homeStatsOverview?.let { overview ->
            yuyuHomeViewModel.setTopArtistNames(overview.topArtists.map { it.artist })
        }
    }

    val listState = rememberLazyListState()

    // Drawer state for sidebar

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface
        ) { innerPadding ->
            val showUpdateBanner = com.twilighty.lmusic.presentation.update.rememberUpdateBannerVisible()
            val showFoldersNotice = com.twilighty.lmusic.presentation.folders.rememberFoldersMigratedNoticeVisible()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(
                    top = 0.dp,
                    bottom = paddingValuesParent.calculateBottomPadding()
                            + 38.dp + bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                item(key = "yuyu_home_header", contentType = "yuyu_home_header") {
                    YuyuHomeHeader(
                        onSettingsClick = { navController.navigateSafely(Screen.Settings.route) },
                        onWhatsNewClick = { showChangelogBottomSheet = true },
                        onSourcesClick = { showStreamingProviderSheet = true }
                    )
                }
                if (showUpdateBanner) item(key = "update_banner") { com.twilighty.lmusic.presentation.update.UpdateBanner() }
                if (showFoldersNotice) item(key = "folders_migrated_notice") {
                    com.twilighty.lmusic.presentation.folders.FoldersMigratedNotice(
                        onReview = { navController.openSettingsPage(SettingsPage.LIBRARY) }
                    )
                }

                if (yourMixSongs.isEmpty()) {
                    item(
                        key = "your_mix_placeholder",
                        contentType = "your_mix_placeholder"
                    ) {
                        if (shouldShowYourMixLoadingPlaceholder) {
                            YourMixLoadingPlaceholder()
                        } else {
                            YourMixEmptyPlaceholder(
                                onRefresh = {
                                    homePlaceholderRefreshGeneration++
                                    settingsViewModel.refreshLibrary()
                                    playerViewModel.forceUpdateDailyMix()
                                    yuyuHomeViewModel.refreshIfStale(force = true)
                                }
                            )
                        }
                    }
                } else {
                    item(
                        key = "your_mix_header",
                        contentType = "your_mix_header"
                    ) {
                        YuyuMixTile(
                            songs = yourMixSongs,
                            isShuffleEnabled = isShuffleEnabled,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onPlay = {
                                if (usesFallbackHomeMix) {
                                    playerViewModel.shuffleAllSongs(queueName = "Your Mix")
                                } else {
                                    playerViewModel.playSongsShuffled(
                                        songsToPlay = yourMixSongs,
                                        queueName = "Your Mix",
                                        startAtZero = true,
                                    )
                                }
                            }
                        )
                    }
                }

                item(key = "spaces", contentType = "spaces") {
                    com.twilighty.lmusic.presentation.yuyu.YuyuSpacesRow(
                        onLofi = { navController.navigateSafely(Screen.Lofi.route) },
                        onFocus = { navController.navigateSafely(Screen.Focus.route) },
                        onSleep = { navController.navigateSafely(Screen.Sleep.route) },
                        onGarden = { navController.navigateSafely(Screen.Garden.route) },
                        onParty = { navController.navigateSafely(Screen.Party.route) },
                        onTasteMatch = { navController.navigateSafely(Screen.TasteMatch.route) },
                        onCovers = { navController.navigateSafely(Screen.CoverStudio.createRoute()) },
                    )
                }
                if (madeForYouMixes.isNotEmpty() || smartMixes.isNotEmpty()) {
                    item(key = "made_for_you", contentType = "made_for_you") {
                        YuyuMadeForYouRow(
                            // On-device smart mixes lead the row when the smart layer is on.
                            mixes = smartMixes + madeForYouMixes,
                            onMixClick = { mix ->
                                mix.songs.firstOrNull()?.let { first ->
                                    playerViewModel.playSongs(
                                        songsToPlay = mix.songs,
                                        startSong = first,
                                        queueName = mix.title
                                    )
                                }
                            }
                        )
                    }
                }

                if (recentlyPlayedSongs.size >= RecentlyPlayedSectionMinSongsToShow) {
                    item(
                        key = "recently_played_section",
                        contentType = "recently_played_section"
                    ) {
                        YuyuRecentlyPlayedRow(
                            songs = recentlyPlayedQueue.take(20),
                            onSongClick = { song ->
                                if (recentlyPlayedQueue.isNotEmpty()) {
                                    playerViewModel.playSongs(
                                        songsToPlay = recentlyPlayedQueue,
                                        startSong = song,
                                        queueName = "Recently Played"
                                    )
                                }
                            },
                            onSeeAll = {
                                navController.navigateSafely(Screen.RecentlyPlayed.route)
                            },
                            currentSongId = currentSong?.id
                        )
                    }
                }

                if (recentlyAddedSongs.isNotEmpty()) {
                    item(key = "recently_added_section", contentType = "recently_added_section") {
                        YuyuSongCoverRow(
                            title = "Recently added",
                            songs = recentlyAddedSongs.take(20),
                            currentSongId = currentSong?.id,
                            keyPrefix = "added",
                            onSongClick = { song ->
                                playerViewModel.playSongs(
                                    songsToPlay = recentlyAddedSongs,
                                    startSong = song,
                                    queueName = "Recently added"
                                )
                            }
                        )
                    }
                }

                if (homeStatsOverview != null) {
                    item(
                        key = "listening_stats_preview",
                        contentType = "listening_stats_preview"
                    ) {
                        homeStatsOverview?.let { overview ->
                            YuyuWeekStats(
                                summary = overview,
                                onOpenStats = { navController.navigateToTopLevelSafely(Screen.Stats.route) }
                            )
                        }
                    }
                }

                if (topArtists.isNotEmpty()) {
                    item(key = "top_artists", contentType = "top_artists") {
                        YuyuTopArtistsRow(
                            artists = topArtists,
                            onArtistClick = { artist ->
                                navController.navigateSafely(Screen.ArtistDetail.createRoute(artist.id))
                            }
                        )
                    }
                }
            }
        }
    }
    HomeChangelogSheetHost(
        isVisible = { showChangelogBottomSheet },
        onDismissRequest = { showChangelogBottomSheet = false }
    )
    HomeStreamingProviderSheetHost(
        isVisible = { showStreamingProviderSheet },
        onDismissRequest = { showStreamingProviderSheet = false },
        navController = navController,
        neteaseViewModel = neteaseViewModel,
        qqMusicViewModel = qqMusicViewModel,
        navidromeViewModel = navidromeViewModel,
        jellyfinViewModel = jellyfinViewModel,
        youTubeMusicViewModel = youTubeMusicViewModel,
        jioSaavnViewModel = jioSaavnViewModel
    )
}

/**
 * Hosts the "What's new" sheet. [isVisible] is read here and not in [HomeScreen], so showing or hiding
 * the sheet recomposes only this function.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeChangelogSheetHost(
    isVisible: () -> Boolean,
    onDismissRequest: () -> Unit
) {
    if (!isVisible()) return
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState()
    ) {
        ChangelogBottomSheet()
    }
}

/**
 * Hosts the music sources sheet. [isVisible] is read here and not in [HomeScreen]: read up there, each
 * flip of the flag recomposed all of Home in the frame the sheet was added, and again in the frame it
 * was removed at the end of a swipe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeStreamingProviderSheetHost(
    isVisible: () -> Boolean,
    onDismissRequest: () -> Unit,
    navController: NavController,
    neteaseViewModel: NeteaseDashboardViewModel,
    qqMusicViewModel: QqMusicDashboardViewModel,
    navidromeViewModel: NavidromeDashboardViewModel,
    jellyfinViewModel: JellyfinDashboardViewModel,
    youTubeMusicViewModel: YouTubeMusicDashboardViewModel,
    jioSaavnViewModel: com.twilighty.lmusic.presentation.jiosaavn.dashboard.JioSaavnDashboardViewModel
) {
    if (isVisible()) {
        val isNeteaseLoggedIn by neteaseViewModel.isLoggedIn.collectAsStateWithLifecycle()
        val isQqMusicLoggedIn by qqMusicViewModel.isLoggedIn.collectAsStateWithLifecycle()
        val isNavidromeLoggedIn by navidromeViewModel.isLoggedIn.collectAsStateWithLifecycle()
        val isJellyfinLoggedIn by jellyfinViewModel.isLoggedIn.collectAsStateWithLifecycle()
        val isYouTubeMusicLoggedIn by youTubeMusicViewModel.isLoggedIn.collectAsStateWithLifecycle()
        val isJioSaavnLoggedIn by jioSaavnViewModel.isLoggedIn.collectAsStateWithLifecycle()
        StreamingProviderSheet(
            onDismissRequest = onDismissRequest,
            isNeteaseLoggedIn = isNeteaseLoggedIn,
            onNavigateToNeteaseDashboard = {
                navController.navigateSafely(Screen.NeteaseDashboard.route)
            },
            isQqMusicLoggedIn = isQqMusicLoggedIn,
            onNavigateToQqMusicDashboard = {
                navController.navigateSafely(Screen.QqMusicDashboard.route)
            },
            isNavidromeLoggedIn = isNavidromeLoggedIn,
            onNavigateToNavidromeDashboard = {
                navController.navigateSafely(Screen.NavidromeDashboard.route)
            },
            isJellyfinLoggedIn = isJellyfinLoggedIn,
            onNavigateToJellyfinDashboard = {
                navController.navigateSafely(Screen.JellyfinDashboard.route)
            },
            isYouTubeMusicLoggedIn = isYouTubeMusicLoggedIn,
            onNavigateToYouTubeMusicDashboard = {
                navController.navigateSafely(Screen.YouTubeMusicDashboard.route)
            },
            isJioSaavnLoggedIn = isJioSaavnLoggedIn,
            onNavigateToJioSaavnDashboard = {
                navController.navigateSafely(Screen.JioSaavnDashboard.route)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun YourMixLoadingPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(256.dp)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        LoadingIndicator(
            modifier = Modifier.size(128.dp),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun YourMixEmptyPlaceholder(
    onRefresh: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 256.dp)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(76.dp),
                shape = AbsoluteSmoothCornerShape(
                    cornerRadiusTL = 28.dp,
                    smoothnessAsPercentTR = 60,
                    cornerRadiusBR = 28.dp,
                    smoothnessAsPercentTL = 60,
                    cornerRadiusBL = 28.dp,
                    smoothnessAsPercentBR = 60,
                    cornerRadiusTR = 28.dp,
                    smoothnessAsPercentBL = 60,
                ),
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_empty_placeholder_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.home_empty_placeholder_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            FilledTonalButton(
                onClick = onRefresh,
                shape = AbsoluteSmoothCornerShape(
                    cornerRadiusTL = 22.dp,
                    smoothnessAsPercentTR = 60,
                    cornerRadiusBR = 22.dp,
                    smoothnessAsPercentTL = 60,
                    cornerRadiusBL = 22.dp,
                    smoothnessAsPercentBR = 60,
                    cornerRadiusTR = 22.dp,
                    smoothnessAsPercentBL = 60,
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.home_empty_placeholder_refresh))
            }
        }
    }
}
