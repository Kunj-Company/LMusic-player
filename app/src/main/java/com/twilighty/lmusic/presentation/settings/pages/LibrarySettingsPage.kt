package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.components.FileExplorerDialog
import com.twilighty.lmusic.presentation.folders.MusicFoldersSettingsItem
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.screens.RefreshLibraryItem
import com.twilighty.lmusic.presentation.settings.SettingsAdvancedFold
import com.twilighty.lmusic.presentation.settings.SettingsConfirmDialog
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsRowIds
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.settingsRow

// Owner: page agent B1. Page: SettingsPage.LIBRARY.
// Library: music folders, excluded subfolders, refresh, artists, library health, and the Advanced fold.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "library"

private const val ROW_EXCLUDED_SUBFOLDERS = "excluded_subfolders"
private const val ROW_REFRESH_LIBRARY = "refresh_library"
private const val ROW_ARTISTS = "artist_settings"
private const val ROW_LIBRARY_HEALTH = "library_health"
private const val ROW_MIN_SONG_DURATION = "min_song_duration_ms"
private const val ROW_MIN_TRACKS_PER_ALBUM = "min_tracks_per_album"

/** The .lrc switch. The Lyrics page shows the same stored value under the same id. */
internal const val ROW_AUTO_SCAN_LRC_FILES = "auto_scan_lrc_files"

private const val SECTION_ORGANISE = "Organise"
private const val SECTION_ADVANCED = "Advanced"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val librarySearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = SettingsRowIds.MUSIC_FOLDERS, pageId = PAGE_ID, title = "Music folders",
        keywords = listOf(
            "folders", "directories", "include", "choose folders", "scan folders", "storage",
            "sd card", "where is my music", "missing songs",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_EXCLUDED_SUBFOLDERS, pageId = PAGE_ID, title = "Excluded subfolders",
        keywords = listOf(
            "exclude", "skip folders", "ignore folder", "blocked folders", "blacklist",
            "hide folder", "whatsapp", "recordings",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_REFRESH_LIBRARY, pageId = PAGE_ID, title = "Refresh library",
        keywords = listOf(
            "full rescan", "rescan", "scan", "sync", "rebuild database", "reset library",
            "reload", "update library", "missing songs", "new songs not showing",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_ARTISTS, pageId = PAGE_ID, title = "Artists",
        keywords = listOf(
            "multi-artist", "artist parsing", "split artists", "delimiters", "separators",
            "album artist", "group by album artist", "feat", "featuring",
        ),
        section = SECTION_ORGANISE,
    ),
    SettingsSearchEntry(
        rowId = ROW_LIBRARY_HEALTH, pageId = PAGE_ID, title = "Library health",
        keywords = listOf(
            "missing tags", "missing artwork", "duplicates", "fix tags", "clean up",
            "metadata", "album art",
        ),
        section = SECTION_ORGANISE,
    ),
    SettingsSearchEntry(
        rowId = ROW_MIN_SONG_DURATION, pageId = PAGE_ID, title = "Minimum song duration",
        keywords = listOf(
            "filtering", "short songs", "hide short files", "ringtones", "voice notes",
            "recordings", "length", "seconds",
        ),
        section = SECTION_ADVANCED,
    ),
    SettingsSearchEntry(
        rowId = ROW_MIN_TRACKS_PER_ALBUM, pageId = PAGE_ID, title = "Minimum tracks per album",
        keywords = listOf(
            "filtering", "singles", "hide albums", "small albums", "one song albums",
            "album size",
        ),
        section = SECTION_ADVANCED,
    ),
    SettingsSearchEntry(
        rowId = ROW_AUTO_SCAN_LRC_FILES, pageId = PAGE_ID, title = "Scan .lrc files with the library",
        keywords = listOf(
            "auto-scan .lrc files", "lrc", "lyrics files", "local lyrics", "synced lyrics",
            "sidecar",
        ),
        section = SECTION_ADVANCED,
    ),
)

@Composable
fun LibrarySettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel
    val context = LocalContext.current

    // Excluded subfolders explorer
    val currentPath by settingsViewModel.currentPath.collectAsStateWithLifecycle()
    val directoryChildren by settingsViewModel.currentDirectoryChildren.collectAsStateWithLifecycle()
    val availableStorages by settingsViewModel.availableStorages.collectAsStateWithLifecycle()
    val selectedStorageIndex by settingsViewModel.selectedStorageIndex.collectAsStateWithLifecycle()
    val isLoadingDirectories by settingsViewModel.isLoadingDirectories.collectAsStateWithLifecycle()
    val isExplorerPriming by settingsViewModel.isExplorerPriming.collectAsStateWithLifecycle()
    val isExplorerReady by settingsViewModel.isExplorerReady.collectAsStateWithLifecycle()
    val isCurrentDirectoryResolved by settingsViewModel.isCurrentDirectoryResolved.collectAsStateWithLifecycle()
    val explorerRoot = settingsViewModel.explorerRoot()
    var showExplorerSheet by remember { mutableStateOf(false) }

    // Refresh library
    val isSyncing by settingsViewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by settingsViewModel.syncProgress.collectAsStateWithLifecycle()
    var refreshRequested by remember { mutableStateOf(false) }
    var syncRequestObservedRunning by remember { mutableStateOf(false) }
    var syncIndicatorLabel by remember { mutableStateOf<String?>(null) }
    var showRebuildDatabaseWarning by remember { mutableStateOf(false) }

    // Slider drafts: move freely, save once when the finger lifts.
    var minSongDurationDraft by remember(uiState.minSongDuration) {
        mutableStateOf(uiState.minSongDuration.toFloat())
    }
    var minTracksPerAlbumDraft by remember(uiState.minTracksPerAlbum) {
        mutableStateOf(uiState.minTracksPerAlbum.toFloat())
    }

    // Says "finished" once a refresh started from this page has been seen running and then stops.
    LaunchedEffect(isSyncing, refreshRequested) {
        if (!refreshRequested) return@LaunchedEffect

        if (isSyncing) {
            syncRequestObservedRunning = true
        } else if (syncRequestObservedRunning) {
            ctx.showToast(context.getString(R.string.settings2_library_sync_finished))
            refreshRequested = false
            syncRequestObservedRunning = false
            syncIndicatorLabel = null
        }
    }

    SettingsGroup {
        SettingsRow(ctx, SettingsRowIds.MUSIC_FOLDERS) {
            MusicFoldersSettingsItem()
        }
        SettingsValueRow(
            title = stringResource(R.string.settings2_library_excluded_title),
            value = null,
            subtitle = stringResource(R.string.settings2_library_excluded_subtitle),
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Folder) },
            onClick = {
                showExplorerSheet = true
                settingsViewModel.openExplorer()
            },
            modifier = Modifier.settingsRow(ctx, ROW_EXCLUDED_SUBFOLDERS),
        )
        SettingsRow(ctx, ROW_REFRESH_LIBRARY) {
            RefreshLibraryItem(
                isSyncing = isSyncing,
                syncProgress = syncProgress,
                activeOperationLabel = if (isSyncing) syncIndicatorLabel else null,
                onFullSync = {
                    if (isSyncing) return@RefreshLibraryItem
                    refreshRequested = true
                    syncRequestObservedRunning = false
                    syncIndicatorLabel = context.getString(R.string.settings2_library_full_rescan_running)
                    ctx.showToast(context.getString(R.string.settings2_library_full_rescan_started))
                    settingsViewModel.fullSyncLibrary()
                },
                onRebuild = {
                    if (isSyncing) return@RefreshLibraryItem
                    showRebuildDatabaseWarning = true
                }
            )
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_library_organise)) {
        SettingsValueRow(
            title = stringResource(R.string.settings2_library_artists_title),
            value = null,
            subtitle = stringResource(R.string.settings2_library_artists_subtitle),
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Person) },
            onClick = { ctx.openRoute(Screen.ArtistSettings.route) },
            modifier = Modifier.settingsRow(ctx, ROW_ARTISTS),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_library_health_title),
            value = null,
            subtitle = stringResource(R.string.settings2_library_health_subtitle),
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.HealthAndSafety) },
            onClick = { ctx.openRoute(Screen.LibraryHealth.route) },
            modifier = Modifier.settingsRow(ctx, ROW_LIBRARY_HEALTH),
        )
    }

    SettingsAdvancedFold(
        ctx = ctx,
        summary = stringResource(R.string.settings2_library_advanced_summary),
        rowIds = listOf(ROW_MIN_SONG_DURATION, ROW_MIN_TRACKS_PER_ALBUM, ROW_AUTO_SCAN_LRC_FILES),
    ) {
        LibrarySliderRow(
            title = stringResource(R.string.settings2_library_min_duration_title),
            subtitle = stringResource(R.string.settings2_library_min_duration_subtitle),
            value = minSongDurationDraft,
            valueText = stringResource(
                R.string.settings2_value_seconds,
                (minSongDurationDraft / 1000).toInt()
            ),
            valueRange = 0f..120000f,
            steps = 23, // 0, 5, 10, 15, ... 120 seconds (24 intervals, 23 steps)
            onValueChange = { minSongDurationDraft = it },
            onValueChangeFinished = {
                val selectedDuration = minSongDurationDraft.toInt()
                if (selectedDuration != uiState.minSongDuration) {
                    settingsViewModel.setMinSongDuration(selectedDuration)
                }
            },
            modifier = Modifier.settingsRow(ctx, ROW_MIN_SONG_DURATION),
        )
        LibrarySliderRow(
            title = stringResource(R.string.settings2_library_min_tracks_title),
            subtitle = stringResource(R.string.settings2_library_min_tracks_subtitle),
            value = minTracksPerAlbumDraft,
            valueText = minTracksPerAlbumDraft.toInt().toString(),
            valueRange = 1f..5f,
            steps = 3, // 1, 2, 3, 4, 5
            onValueChange = { minTracksPerAlbumDraft = it },
            onValueChangeFinished = {
                val selectedTracks = minTracksPerAlbumDraft.toInt()
                if (selectedTracks != uiState.minTracksPerAlbum) {
                    settingsViewModel.setMinTracksPerAlbum(selectedTracks)
                }
            },
            modifier = Modifier.settingsRow(ctx, ROW_MIN_TRACKS_PER_ALBUM),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_library_scan_lrc_title),
            subtitle = stringResource(R.string.settings2_library_scan_lrc_subtitle),
            checked = uiState.autoScanLrcFiles,
            onCheckedChange = { settingsViewModel.setAutoScanLrcFiles(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Folder) },
            modifier = Modifier.settingsRow(ctx, ROW_AUTO_SCAN_LRC_FILES),
        )
    }

    FileExplorerDialog(
        visible = showExplorerSheet,
        currentPath = currentPath,
        directoryChildren = directoryChildren,
        availableStorages = availableStorages,
        selectedStorageIndex = selectedStorageIndex,
        isLoading = isLoadingDirectories,
        isPriming = isExplorerPriming,
        isReady = isExplorerReady,
        isCurrentDirectoryResolved = isCurrentDirectoryResolved,
        isAtRoot = settingsViewModel.isAtRoot(),
        rootDirectory = explorerRoot,
        onNavigateTo = settingsViewModel::loadDirectory,
        onNavigateUp = settingsViewModel::navigateUp,
        onNavigateHome = { settingsViewModel.loadDirectory(explorerRoot) },
        onToggleAllowed = settingsViewModel::toggleDirectoryAllowed,
        onRefresh = settingsViewModel::refreshExplorer,
        onStorageSelected = settingsViewModel::selectStorage,
        onDone = {
            settingsViewModel.applyPendingDirectoryRuleChanges()
            showExplorerSheet = false
        },
        onDismiss = {
            settingsViewModel.applyPendingDirectoryRuleChanges()
            showExplorerSheet = false
        },
        title = stringResource(R.string.settings2_library_excluded_title),
        hint = stringResource(R.string.settings2_library_excluded_hint)
    )

    if (showRebuildDatabaseWarning) {
        SettingsConfirmDialog(
            title = stringResource(R.string.settings2_library_rebuild_dialog_title),
            text = stringResource(R.string.settings2_library_rebuild_dialog_text),
            confirmLabel = stringResource(R.string.settings2_library_rebuild_confirm),
            onConfirm = {
                LMusicHaptics.get().selection()
                showRebuildDatabaseWarning = false
                refreshRequested = true
                syncRequestObservedRunning = false
                syncIndicatorLabel = context.getString(R.string.settings2_library_rebuilding)
                ctx.showToast(context.getString(R.string.settings2_library_rebuilding_started))
                settingsViewModel.rebuildDatabase()
            },
            onDismiss = { showRebuildDatabaseWarning = false },
        )
    }
}
