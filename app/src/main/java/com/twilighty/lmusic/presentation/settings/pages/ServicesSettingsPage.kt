package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.jiosaavn.JioSaavnSettingsViewModel
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPage
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRowIds
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.settingsRow
import com.twilighty.lmusic.presentation.viewmodel.AccountsViewModel
import com.twilighty.lmusic.presentation.ytmusic.YouTubeMusicSettingsViewModel

// Owner: page agent B2. Page: SettingsPage.SERVICES.
// Accounts and services: connected accounts, YouTube Music, JioSaavn.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "services"

private const val ROW_ACCOUNTS = "accounts"
private const val ROW_SEARCH_SUGGESTIONS = "search_suggestions"
private const val ROW_YTMUSIC_QUALITY = "ytmusic_quality_link"
private const val ROW_JIOSAAVN_QUALITY = "jiosaavn_quality_link"

private const val SECTION_YTMUSIC = "YouTube Music"
private const val SECTION_JIOSAAVN = "JioSaavn"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val servicesSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_ACCOUNTS, pageId = PAGE_ID, title = "Accounts",
        keywords = listOf(
            "connected accounts", "linked services", "sign in", "log in", "login", "sign out",
            "log out", "logout", "telegram", "google drive", "netease", "qq music", "navidrome",
            "jellyfin", "youtube music", "jiosaavn",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_SEARCH_SUGGESTIONS, pageId = PAGE_ID, title = "Search suggestions",
        keywords = listOf(
            "youtube", "autocomplete", "suggest searches", "keystrokes", "privacy",
            "search as you type",
        ),
        section = SECTION_YTMUSIC,
    ),
    SettingsSearchEntry(
        rowId = ROW_YTMUSIC_QUALITY, pageId = PAGE_ID, title = "Quality",
        keywords = listOf("youtube music quality", "youtube", "streaming quality", "download quality"),
        section = SECTION_YTMUSIC,
    ),
    SettingsSearchEntry(
        rowId = ROW_JIOSAAVN_QUALITY, pageId = PAGE_ID, title = "Quality",
        keywords = listOf("jiosaavn quality", "saavn", "streaming quality", "download quality"),
        section = SECTION_JIOSAAVN,
    ),
)

@Composable
fun ServicesSettingsPage(ctx: SettingsPageContext) {
    val accountsViewModel: AccountsViewModel = hiltViewModel()
    val youTubeMusicViewModel: YouTubeMusicSettingsViewModel = hiltViewModel()
    val jioSaavnViewModel: JioSaavnSettingsViewModel = hiltViewModel()
    val accountsState by accountsViewModel.uiState.collectAsStateWithLifecycle()
    val searchSuggestions by youTubeMusicViewModel.searchSuggestionsEnabled.collectAsStateWithLifecycle()
    val youTubeMusicStreamQuality by youTubeMusicViewModel.streamQuality.collectAsStateWithLifecycle()
    val jioSaavnStreamQuality by jioSaavnViewModel.streamQuality.collectAsStateWithLifecycle()

    // The state starts empty and fills in once the services have been read. Every service is
    // either connected or not, so both lists being empty means "not known yet": show no value
    // rather than a wrong "None connected".
    val accountsLoaded = accountsState.connectedAccounts.isNotEmpty() ||
        accountsState.disconnectedServices.isNotEmpty()
    val connectedCount = accountsState.connectedAccounts.size
    val accountsValue = when {
        !accountsLoaded -> null
        connectedCount == 0 -> stringResource(R.string.settings2_services_accounts_none)
        else -> pluralStringResource(
            R.plurals.settings2_services_accounts_connected,
            connectedCount,
            connectedCount
        )
    }

    SettingsGroup {
        SettingsValueRow(
            title = stringResource(R.string.settings2_services_accounts),
            value = accountsValue,
            subtitle = stringResource(R.string.settings2_services_accounts_desc),
            onClick = { ctx.openRoute(Screen.Accounts.route) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.AccountCircle) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_ACCOUNTS),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_services_ytmusic)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_services_search_suggestions),
            subtitle = stringResource(R.string.settings2_services_search_suggestions_desc),
            checked = searchSuggestions,
            onCheckedChange = { youTubeMusicViewModel.setSearchSuggestionsEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Search) },
            modifier = Modifier.settingsRow(ctx, ROW_SEARCH_SUGGESTIONS),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_services_quality),
            value = youTubeMusicStreamQuality.label,
            subtitle = stringResource(R.string.settings2_services_quality_desc),
            onClick = { ctx.openPage(SettingsPage.AUDIO, SettingsRowIds.STREAM_QUALITY_YTMUSIC) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.MusicNote) },
            modifier = Modifier.settingsRow(ctx, ROW_YTMUSIC_QUALITY),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_services_jiosaavn)) {
        SettingsValueRow(
            title = stringResource(R.string.settings2_services_quality),
            value = jioSaavnStreamQuality.label,
            subtitle = stringResource(R.string.settings2_services_quality_desc),
            onClick = { ctx.openPage(SettingsPage.AUDIO, SettingsRowIds.STREAM_QUALITY_JIOSAAVN) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.MusicNote) },
            modifier = Modifier.settingsRow(ctx, ROW_JIOSAAVN_QUALITY),
        )
    }
}
