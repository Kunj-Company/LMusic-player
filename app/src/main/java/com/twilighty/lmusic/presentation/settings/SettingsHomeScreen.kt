package com.twilighty.lmusic.presentation.settings

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.equalizer.EqualizerController
import com.twilighty.lmusic.data.preferences.AppThemeMode
import com.twilighty.lmusic.presentation.backup.AutoBackupViewModel
import com.twilighty.lmusic.presentation.folders.MusicFoldersSettingsItem
import com.twilighty.lmusic.presentation.jiosaavn.JioSaavnSettingsViewModel
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.navigation.navigateSafely
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.viewmodel.SettingsViewModel
import com.twilighty.lmusic.presentation.ytmusic.YouTubeMusicSettingsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Live values the Settings home shows that no other settings view model exposes. */
@HiltViewModel
class SettingsHomeViewModel @Inject constructor(
    equalizerController: EqualizerController,
) : ViewModel() {
    /** Whether the equalizer is switched on (the same flag as the Equalizer screen's switch). */
    val equalizerEnabled: StateFlow<Boolean> = equalizerController.state
        .map { it.enabled }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            equalizerController.state.value.enabled
        )
}

/**
 * The Settings home: search, the six settings people change most (each showing its current
 * value), the eight groups, and the "More" footer. Typing in the search field replaces
 * everything below it with the results.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun SettingsHomeScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    onNavigationIconClick: () -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    homeViewModel: SettingsHomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settingsTitle = stringResource(R.string.settings_top_bar_title)
    var query by rememberSaveable { mutableStateOf("") }
    val searchIndex = remember(context, settingsTitle) {
        buildSettingsSearchIndex(context, settingsTitle)
    }
    val results = remember(searchIndex, query) { SettingsSearch.search(searchIndex, query) }
    val isSearching = query.isNotBlank()

    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    SettingsScaffold(
        title = settingsTitle,
        onBackClick = onNavigationIconClick,
    ) {
        SettingsSearchField(
            query = query,
            onQueryChange = { query = it },
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (isSearching) {
            SettingsSearchResults(
                query = query,
                results = results,
                onOpen = { entry ->
                    val route = entry.route
                    if (route != null) {
                        navController.navigateSafely(route)
                    } else {
                        navController.openSettingsPage(
                            entry.pageId,
                            entry.rowId.takeIf { it.isNotEmpty() }
                        )
                    }
                }
            )
        } else {
            SettingsHomeEssentials(
                navController = navController,
                settingsViewModel = settingsViewModel,
                homeViewModel = homeViewModel,
            )

            SettingsGroup {
                SettingsPage.homeGroups.forEach { page ->
                    SettingsHomePageRow(page = page, navController = navController)
                }
            }

            SettingsGroup(title = stringResource(R.string.settings2_home_more)) {
                SettingsPage.homeFooter.forEach { page ->
                    SettingsHomePageRow(page = page, navController = navController)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/** The essentials block: one group, no header, every row shows its live value. */
@Composable
private fun SettingsHomeEssentials(
    navController: NavController,
    settingsViewModel: SettingsViewModel,
    homeViewModel: SettingsHomeViewModel,
    youTubeMusicViewModel: YouTubeMusicSettingsViewModel = hiltViewModel(),
    jioSaavnViewModel: JioSaavnSettingsViewModel = hiltViewModel(),
    autoBackupViewModel: AutoBackupViewModel = hiltViewModel(),
) {
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val equalizerEnabled by homeViewModel.equalizerEnabled.collectAsStateWithLifecycle()
    val youTubeMusicQuality by youTubeMusicViewModel.streamQuality.collectAsStateWithLifecycle()
    val jioSaavnQuality by jioSaavnViewModel.streamQuality.collectAsStateWithLifecycle()
    val lastBackupAt by autoBackupViewModel.lastBackupAt.collectAsStateWithLifecycle()

    val valueOn = stringResource(R.string.settings2_value_on)
    val valueOff = stringResource(R.string.settings2_value_off)

    SettingsGroup {
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_theme_title),
            options = mapOf(
                AppThemeMode.LIGHT to stringResource(R.string.settings2_theme_light),
                AppThemeMode.DARK to stringResource(R.string.settings2_theme_dark),
                AppThemeMode.FOLLOW_SYSTEM to stringResource(R.string.settings2_theme_follow_system),
            ),
            selected = uiState.appThemeMode,
            onSelected = { settingsViewModel.setAppThemeMode(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.LightMode) },
        )

        // The existing row: shows the chosen folders and opens the folders dialog.
        MusicFoldersSettingsItem()

        SettingsValueRow(
            title = stringResource(R.string.settings2_home_equalizer),
            value = if (equalizerEnabled) valueOn else valueOff,
            onClick = { navController.navigateSafely(Screen.Equalizer.route) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.GraphicEq) },
        )

        SettingsValueRow(
            title = stringResource(R.string.settings2_home_streaming_quality),
            value = stringResource(
                R.string.settings2_home_streaming_quality_value,
                youTubeMusicQuality.label,
                jioSaavnQuality.label
            ),
            onClick = {
                navController.openSettingsPage(
                    SettingsPage.AUDIO,
                    SettingsRowIds.STREAM_QUALITY_YTMUSIC
                )
            },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Cloud) },
            valueBelow = true,
        )

        SettingsValueRow(
            title = stringResource(R.string.settings2_home_crossfade),
            value = if (uiState.isCrossfadeEnabled) {
                stringResource(
                    R.string.settings2_value_seconds,
                    (uiState.crossfadeDuration / 1000f).roundToInt()
                )
            } else {
                valueOff
            },
            onClick = {
                navController.openSettingsPage(SettingsPage.PLAYBACK, SettingsRowIds.CROSSFADE)
            },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Tune) },
        )

        SettingsValueRow(
            title = stringResource(R.string.settings2_home_backup),
            value = if (lastBackupAt > 0L) {
                stringResource(
                    R.string.settings2_home_backup_last,
                    DateUtils.getRelativeTimeSpanString(lastBackupAt).toString()
                )
            } else {
                stringResource(R.string.settings2_home_backup_never)
            },
            onClick = { navController.openSettingsPage(SettingsPage.DATA) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Schedule) },
            valueBelow = true,
        )
    }
}

/** A group or footer row: icon, page title, one line naming what is inside. */
@Composable
private fun SettingsHomePageRow(page: SettingsPage, navController: NavController) {
    SettingsValueRow(
        title = stringResource(page.titleRes),
        value = null,
        subtitle = stringResource(page.subtitleRes),
        onClick = { navController.openSettingsPage(page) },
        leadingIcon = { SettingsPageIcon(page) },
    )
}
