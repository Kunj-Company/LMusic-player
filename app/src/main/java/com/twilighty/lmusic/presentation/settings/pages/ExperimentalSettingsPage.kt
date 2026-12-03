package com.twilighty.lmusic.presentation.settings.pages

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.twilighty.lmusic.BuildConfig
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.presentation.haptics.HapticBottomSheetEffect
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.screens.ActionSettingsItem
import com.twilighty.lmusic.presentation.screens.SettingsItem
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.settingsRow
import com.twilighty.lmusic.presentation.viewmodel.StatsViewModel
import kotlinx.coroutines.launch

// Owner: page agent B4. Page: SettingsPage.EXPERIMENTAL.
// Experimental: smart features, maintenance, developer tools (debug builds only).
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "experimental"

private const val ROW_SMART_FEATURES = "smart_features"
private const val ROW_REBUILD_DAILY_MIX = "rebuild_daily_mix"
private const val ROW_REBUILD_STATS = "rebuild_stats"
private const val ROW_REBUILD_COLOURS = "rebuild_album_colours"
private const val ROW_TEST_SETUP = "test_setup_flow"
private const val ROW_TEST_CRASH = "trigger_test_crash"

private const val SECTION_MAINTENANCE = "Maintenance"
private const val SECTION_DEVELOPER = "Developer tools"

/** The developer rows exist only in debug builds, so they are only searchable there. */
private val experimentalDeveloperSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_TEST_SETUP, pageId = PAGE_ID, title = "Test setup flow",
        keywords = listOf("onboarding", "setup screen", "first run", "welcome", "developer"),
        section = SECTION_DEVELOPER,
    ),
    SettingsSearchEntry(
        rowId = ROW_TEST_CRASH, pageId = PAGE_ID, title = "Trigger test crash",
        keywords = listOf("diagnostics", "crash", "crash reporting", "simulate crash", "developer"),
        section = SECTION_DEVELOPER,
    ),
)

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val experimentalSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_SMART_FEATURES, pageId = PAGE_ID, title = "Smart features",
        keywords = listOf(
            "smart features (experimental)", "experiments", "song radio", "mood mixes", "insights",
            "on-device", "recommendations",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_REBUILD_DAILY_MIX, pageId = PAGE_ID, title = "Rebuild Daily Mix",
        keywords = listOf(
            "force daily mix regeneration", "regenerate daily mix", "refresh daily mix",
            "new daily mix", "playlist",
        ),
        section = SECTION_MAINTENANCE,
    ),
    SettingsSearchEntry(
        rowId = ROW_REBUILD_STATS, pageId = PAGE_ID, title = "Rebuild stats",
        keywords = listOf(
            "force stats regeneration", "regenerate stats", "statistics", "recalculate",
            "stats cache", "listening history",
        ),
        section = SECTION_MAINTENANCE,
    ),
    SettingsSearchEntry(
        rowId = ROW_REBUILD_COLOURS, pageId = PAGE_ID, title = "Rebuild album colours",
        keywords = listOf(
            "force album palette regeneration", "regenerate palette", "palette", "album colors",
            "theme colours", "wrong colours", "choose song", "regenerate all",
        ),
        section = SECTION_MAINTENANCE,
    ),
) + if (BuildConfig.DEBUG) experimentalDeveloperSearchEntries else emptyList()

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExperimentalSettingsPage(ctx: SettingsPageContext) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val settingsViewModel = ctx.settingsViewModel
    val playerViewModel = ctx.playerViewModel
    val statsViewModel: StatsViewModel = hiltViewModel()
    val paletteRegenerateTargets by playerViewModel.paletteRegenerationTargets.collectAsStateWithLifecycle()

    var showRegenerateDailyMixDialog by remember { mutableStateOf(false) }
    var showRegenerateStatsDialog by remember { mutableStateOf(false) }
    var showRegenerateAllPalettesDialog by remember { mutableStateOf(false) }

    var showPaletteRegenerateSheet by remember { mutableStateOf(false) }
    var isPaletteRegenerateRunning by remember { mutableStateOf(false) }
    var isPaletteBulkRegenerateRunning by remember { mutableStateOf(false) }
    var paletteBulkCompletedCount by remember { mutableStateOf(0) }
    var paletteBulkTotalCount by remember { mutableStateOf(0) }
    var paletteSongSearchQuery by remember { mutableStateOf("") }
    val paletteRegenerateSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isAnyPaletteRegenerateRunning = isPaletteRegenerateRunning || isPaletteBulkRegenerateRunning
    val filteredPaletteSongs = remember(paletteRegenerateTargets, paletteSongSearchQuery) {
        val query = paletteSongSearchQuery.trim()
        if (query.isBlank()) {
            paletteRegenerateTargets
        } else {
            paletteRegenerateTargets.filter { song ->
                song.title.contains(query, ignoreCase = true) ||
                    song.displayArtist.contains(query, ignoreCase = true) ||
                    song.album.contains(query, ignoreCase = true)
            }
        }
    }

    SettingsGroup {
        SettingsValueRow(
            title = stringResource(R.string.settings2_experimental_smart_features),
            value = null,
            subtitle = stringResource(R.string.settings2_experimental_smart_features_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.AutoAwesome) },
            onClick = { ctx.openRoute(Screen.SmartFeatures.route) },
            modifier = Modifier.settingsRow(ctx, ROW_SMART_FEATURES),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_experimental_maintenance)) {
        SettingsRow(ctx, ROW_REBUILD_DAILY_MIX) {
            ActionSettingsItem(
                title = stringResource(R.string.settings2_experimental_daily_mix),
                subtitle = stringResource(R.string.settings2_experimental_daily_mix_desc),
                icon = { Icon(painterResource(R.drawable.rounded_instant_mix_24), null, tint = MaterialTheme.colorScheme.secondary) },
                primaryActionLabel = stringResource(R.string.settings2_experimental_daily_mix),
                onPrimaryAction = { showRegenerateDailyMixDialog = true }
            )
        }
        SettingsRow(ctx, ROW_REBUILD_STATS) {
            ActionSettingsItem(
                title = stringResource(R.string.settings2_experimental_stats),
                subtitle = stringResource(R.string.settings2_experimental_stats_desc),
                icon = { Icon(painterResource(R.drawable.rounded_monitoring_24), null, tint = MaterialTheme.colorScheme.secondary) },
                primaryActionLabel = stringResource(R.string.settings2_experimental_stats),
                onPrimaryAction = { showRegenerateStatsDialog = true }
            )
        }
        SettingsRow(ctx, ROW_REBUILD_COLOURS) {
            ActionSettingsItem(
                title = stringResource(R.string.settings2_experimental_colours),
                subtitle = if (paletteRegenerateTargets.isEmpty()) {
                    stringResource(R.string.settings2_experimental_colours_empty)
                } else {
                    stringResource(R.string.settings2_experimental_colours_desc)
                },
                icon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                primaryActionLabel = if (isPaletteBulkRegenerateRunning) {
                    stringResource(R.string.settings2_experimental_colours_running)
                } else {
                    stringResource(R.string.settings2_experimental_colours_all)
                },
                onPrimaryAction = { showRegenerateAllPalettesDialog = true },
                secondaryActionLabel = stringResource(R.string.settings2_experimental_colours_choose),
                onSecondaryAction = { showPaletteRegenerateSheet = true },
                enabled = paletteRegenerateTargets.isNotEmpty() && !isAnyPaletteRegenerateRunning
            )
        }
    }

    // Developer tools: debug builds only.
    if (BuildConfig.DEBUG) {
        SettingsGroup(title = stringResource(R.string.settings2_experimental_developer)) {
            SettingsRow(ctx, ROW_TEST_SETUP) {
                SettingsItem(
                    title = stringResource(R.string.settings2_experimental_test_setup),
                    subtitle = stringResource(R.string.settings2_experimental_test_setup_desc),
                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.tertiary) },
                    onClick = {
                        settingsViewModel.resetSetupFlow()
                    }
                )
            }
            SettingsRow(ctx, ROW_TEST_CRASH) {
                SettingsItem(
                    title = stringResource(R.string.settings2_experimental_test_crash),
                    subtitle = stringResource(R.string.settings2_experimental_test_crash_desc),
                    leadingIcon = { Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { settingsViewModel.triggerTestCrash() }
                )
            }
        }
    }

    // The "choose song" sheet for album colours.
    if (showPaletteRegenerateSheet) {
        HapticBottomSheetEffect(paletteRegenerateSheetState)
        ModalBottomSheet(
            onDismissRequest = {
                if (!isAnyPaletteRegenerateRunning) {
                    showPaletteRegenerateSheet = false
                    paletteSongSearchQuery = ""
                }
            },
            sheetState = paletteRegenerateSheetState
        ) {
            ExperimentalPaletteSongSheetContent(
                songs = filteredPaletteSongs,
                isRunning = isPaletteRegenerateRunning,
                searchQuery = paletteSongSearchQuery,
                onSearchQueryChange = { paletteSongSearchQuery = it },
                onClearSearch = { paletteSongSearchQuery = "" },
                onSongClick = { song ->
                    if (isAnyPaletteRegenerateRunning) return@ExperimentalPaletteSongSheetContent
                    isPaletteRegenerateRunning = true
                    coroutineScope.launch {
                        val success = playerViewModel.forceRegenerateAlbumPaletteForSong(song)
                        isPaletteRegenerateRunning = false
                        if (success) {
                            showPaletteRegenerateSheet = false
                            paletteSongSearchQuery = ""
                            Toast.makeText(
                                context,
                                context.getString(R.string.dialog_palette_regenerated, song.title),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.dialog_palette_regenerate_failed, song.title),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }

    if (showRegenerateAllPalettesDialog) {
        AlertDialog(
            icon = {
                Icon(
                    Icons.Outlined.Style,
                    null,
                    tint = if (isPaletteBulkRegenerateRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            },
            title = {
                Text(
                    if (isPaletteBulkRegenerateRunning) {
                        stringResource(R.string.settings2_experimental_colours_dialog_running_title)
                    } else {
                        stringResource(R.string.settings2_experimental_colours_dialog_title)
                    }
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isPaletteBulkRegenerateRunning) {
                            stringResource(R.string.dialog_regenerate_palettes_progress_body, paletteBulkTotalCount)
                        } else {
                            stringResource(R.string.dialog_regenerate_palettes_confirm_body, paletteRegenerateTargets.size)
                        }
                    )

                    if (isPaletteBulkRegenerateRunning) {
                        val progress = if (paletteBulkTotalCount > 0) {
                            paletteBulkCompletedCount.toFloat() / paletteBulkTotalCount.toFloat()
                        } else {
                            0f
                        }

                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )

                        Text(
                            text = stringResource(R.string.dialog_palette_progress_format, paletteBulkCompletedCount, paletteBulkTotalCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            onDismissRequest = {
                if (!isPaletteBulkRegenerateRunning) {
                    showRegenerateAllPalettesDialog = false
                }
            },
            confirmButton = {
                if (isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = {},
                        enabled = false
                    ) {
                        Text(stringResource(R.string.working_ellipsis))
                    }
                } else {
                    TextButton(
                        onClick = {
                            isPaletteBulkRegenerateRunning = true
                            paletteBulkCompletedCount = 0
                            paletteBulkTotalCount = paletteRegenerateTargets.size

                            coroutineScope.launch {
                                var successCount = 0
                                paletteRegenerateTargets.forEachIndexed { index, song ->
                                    if (playerViewModel.forceRegenerateAlbumPaletteForSong(song)) {
                                        successCount++
                                    }
                                    paletteBulkCompletedCount = index + 1
                                }

                                isPaletteBulkRegenerateRunning = false
                                showRegenerateAllPalettesDialog = false

                                val totalCount = paletteRegenerateTargets.size
                                Toast.makeText(
                                    context,
                                    if (successCount == totalCount) {
                                        context.getString(R.string.toast_regenerated_palettes_all, successCount)
                                    } else {
                                        context.getString(R.string.toast_regenerated_palettes_partial, successCount, totalCount)
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    ) {
                        Text(stringResource(R.string.settings2_experimental_colours_all))
                    }
                }
            },
            dismissButton = {
                if (!isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = { showRegenerateAllPalettesDialog = false }
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        )
    }

    if (showRegenerateDailyMixDialog) {
        AlertDialog(
            icon = { Icon(painterResource(R.drawable.rounded_instant_mix_24), null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.settings2_experimental_daily_mix_dialog_title)) },
            text = { Text(stringResource(R.string.dialog_regenerate_daily_mix_body)) },
            onDismissRequest = { showRegenerateDailyMixDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        // The haptic comes before the view-model call.
                        LMusicHaptics.get().success()
                        showRegenerateDailyMixDialog = false
                        playerViewModel.forceUpdateDailyMix()
                        Toast.makeText(context, context.getString(R.string.toast_daily_mix_regeneration_started), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.settings2_experimental_daily_mix))
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateDailyMixDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (showRegenerateStatsDialog) {
        AlertDialog(
            icon = { Icon(painterResource(R.drawable.rounded_monitoring_24), null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.settings2_experimental_stats_dialog_title)) },
            text = { Text(stringResource(R.string.dialog_regenerate_stats_body)) },
            onDismissRequest = { showRegenerateStatsDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        // The haptic comes before the view-model call.
                        LMusicHaptics.get().success()
                        showRegenerateStatsDialog = false
                        statsViewModel.forceRegenerateStats()
                        Toast.makeText(context, context.getString(R.string.toast_stats_regeneration_started), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.settings2_experimental_stats))
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateStatsDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** The song list of the "choose song" sheet (copied from the old settings screen). */
@Composable
private fun ExperimentalPaletteSongSheetContent(
    songs: List<Song>,
    isRunning: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSongClick: (Song) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.palette_force_regenerate_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.palette_force_regenerate_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !isRunning,
            placeholder = { Text(stringResource(R.string.search_songs_by_title_artist_album)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(
                        onClick = onClearSearch,
                        enabled = !isRunning
                    ) {
                        Icon(Icons.Outlined.ClearAll, contentDescription = stringResource(R.string.cd_clear_search))
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )

        if (isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = stringResource(R.string.palette_regenerating_progress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (songs.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.search_no_songs_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(songs, key = { it.id }) { song ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRunning) { onSongClick(song) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.displayArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (song.album.isNotBlank()) {
                                Text(
                                    text = song.album,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
