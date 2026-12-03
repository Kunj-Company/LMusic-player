package com.twilighty.lmusic.presentation.settings.pages

import android.app.Activity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.preferences.AppColorStyle
import com.twilighty.lmusic.data.preferences.AppLanguage
import com.twilighty.lmusic.data.preferences.AppThemeMode
import com.twilighty.lmusic.data.preferences.CollagePattern
import com.twilighty.lmusic.data.preferences.LaunchTab
import com.twilighty.lmusic.data.preferences.LibraryNavigationMode
import com.twilighty.lmusic.data.preferences.NavBarStyle
import com.twilighty.lmusic.data.preferences.ThemePreference
import com.twilighty.lmusic.presentation.screens.HighRefreshRateSettingItem
import com.twilighty.lmusic.presentation.settings.SettingsChoiceRow
import com.twilighty.lmusic.presentation.settings.SettingsCost
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPage
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsPageIcon
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsRowIds
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.costNote
import com.twilighty.lmusic.presentation.settings.settingsRow
import com.twilighty.lmusic.presentation.yuyu.YuyuHomeSettingsViewModel

// Owner: page agent B3. Page: SettingsPage.APPEARANCE.
// Appearance: theme, colours, language, links to the three sub-pages, Home, start and layout.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "appearance"
private const val ROW_APP_COLOURS = "app_color_style"
private const val ROW_LANGUAGE = "app_language_tag"
private const val ROW_OPEN_PLAYER = "open_appearance_player"
private const val ROW_OPEN_NAVBAR = "open_appearance_navbar"
private const val ROW_OPEN_SCREENSAVER = "open_appearance_screensaver"
private const val ROW_CLASSIC_HOME = "show_classic_home_sections"
private const val ROW_COLLAGE_PATTERN = "collage_pattern"
private const val ROW_COLLAGE_ROTATE = "collage_auto_rotate"
private const val ROW_START_ON = "launch_tab"
private const val ROW_LIBRARY_TABS = "library_navigation_mode"
private const val ROW_SMOOTH_CORNERS = "use_smooth_corners"
private const val ROW_HIGH_REFRESH_RATE = "high_refresh_rate"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val appearanceSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = SettingsRowIds.THEME, pageId = PAGE_ID, title = "Theme",
        keywords = listOf(
            "app theme", "dark mode", "light mode", "night mode", "dark", "light",
            "follow system", "global theme",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_APP_COLOURS, pageId = PAGE_ID, title = "App colours",
        keywords = listOf(
            "app colors", "color style", "colour style", "yuyu", "material you", "wallpaper",
            "dynamic colour", "dynamic color", "accent",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_LANGUAGE, pageId = PAGE_ID, title = "Language",
        keywords = listOf(
            "app language", "locale", "translation", "english", "español", "spanish", "deutsch",
            "german", "français", "french", "russian", "chinese", "indonesian", "italian",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_CLASSIC_HOME, pageId = PAGE_ID, title = "Show classic Home sections",
        keywords = listOf("home collage", "album collage", "daily mix", "your mix", "old home"),
        section = "Home",
    ),
    SettingsSearchEntry(
        rowId = ROW_COLLAGE_PATTERN, pageId = PAGE_ID, title = "Collage pattern",
        keywords = listOf(
            "home collage", "your mix", "shape", "cosmic swirl", "honeycomb groove",
            "vinyl stack", "pixel mosaic", "stardust scatter",
        ),
        section = "Home",
    ),
    SettingsSearchEntry(
        rowId = ROW_COLLAGE_ROTATE, pageId = PAGE_ID, title = "Rotate collage patterns",
        keywords = listOf("auto-rotate patterns", "auto rotate", "cycle patterns", "home collage"),
        section = "Home",
    ),
    SettingsSearchEntry(
        rowId = ROW_START_ON, pageId = PAGE_ID, title = "Start on",
        keywords = listOf(
            "default tab", "launch tab", "start screen", "startup", "home", "search", "library",
            "app navigation",
        ),
        section = "Start and layout",
    ),
    SettingsSearchEntry(
        rowId = ROW_LIBRARY_TABS, pageId = PAGE_ID, title = "Library tabs",
        keywords = listOf(
            "library navigation", "tab row", "compact pill", "pill and grid", "app navigation",
        ),
        section = "Start and layout",
    ),
    SettingsSearchEntry(
        rowId = ROW_SMOOTH_CORNERS, pageId = PAGE_ID, title = "Smooth corners",
        keywords = listOf(
            "use smooth corners", "squircle", "rounded corners", "corner shape", "slow", "lag",
        ),
        section = "Performance",
    ),
    SettingsSearchEntry(
        rowId = ROW_HIGH_REFRESH_RATE, pageId = PAGE_ID, title = "Smooth motion (high refresh rate)",
        keywords = listOf(
            "90 hz", "120 hz", "hz", "fps", "frame rate", "display", "battery", "smooth scrolling",
        ),
        section = "Performance",
    ),
)

@Composable
fun AppearanceSettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel
    val context = LocalContext.current
    val useSmoothCorners by settingsViewModel.useSmoothCorners.collectAsStateWithLifecycle()
    val appColorStyle by settingsViewModel.appColorStyle.collectAsStateWithLifecycle()
    val yuyuHomeSettings: YuyuHomeSettingsViewModel = hiltViewModel()
    val showClassicHomeSections by yuyuHomeSettings.showClassicSections.collectAsStateWithLifecycle()

    SettingsGroup {
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_theme_title),
            subtitle = stringResource(R.string.settings2_appearance_theme_desc),
            options = mapOf(
                AppThemeMode.LIGHT to stringResource(R.string.settings2_theme_light),
                AppThemeMode.DARK to stringResource(R.string.settings2_theme_dark),
                AppThemeMode.FOLLOW_SYSTEM to stringResource(R.string.settings2_theme_follow_system),
            ),
            selected = uiState.appThemeMode,
            onSelected = { settingsViewModel.setAppThemeMode(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.LightMode) },
            modifier = Modifier.settingsRow(ctx, SettingsRowIds.THEME),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_appearance_colours),
            subtitle = stringResource(R.string.settings2_appearance_colours_desc),
            options = mapOf(
                AppColorStyle.YUYU to stringResource(R.string.lmusic_color_style_yuyu),
                AppColorStyle.MATERIAL_YOU to stringResource(R.string.lmusic_color_style_material_you),
            ),
            selected = appColorStyle,
            onSelected = { settingsViewModel.setAppColorStyle(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Style) },
            modifier = Modifier.settingsRow(ctx, ROW_APP_COLOURS),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_appearance_language),
            subtitle = stringResource(R.string.settings2_appearance_language_desc),
            options = AppLanguage.getLanguageOptions(context),
            selected = uiState.appLanguageTag,
            onSelected = {
                settingsViewModel.setAppLanguage(it)
                (context as? Activity)?.recreate()
            },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Language) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_LANGUAGE),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_appearance_screens)) {
        SettingsValueRow(
            title = stringResource(R.string.settings2_page_appearance_player_title),
            subtitle = stringResource(R.string.settings2_page_appearance_player_subtitle),
            value = when (uiState.playerThemePreference) {
                ThemePreference.ALBUM_ART -> stringResource(R.string.settings2_player_colours_album_art)
                ThemePreference.DYNAMIC -> stringResource(R.string.settings2_player_colours_system)
                else -> null
            },
            onClick = { ctx.openPage(SettingsPage.APPEARANCE_PLAYER) },
            leadingIcon = { SettingsPageIcon(SettingsPage.APPEARANCE_PLAYER) },
            modifier = Modifier.settingsRow(ctx, ROW_OPEN_PLAYER),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_page_appearance_navbar_title),
            subtitle = stringResource(R.string.settings2_page_appearance_navbar_subtitle),
            value = when (uiState.navBarStyle) {
                NavBarStyle.DEFAULT -> stringResource(R.string.settings2_navbar_style_default)
                NavBarStyle.FULL_WIDTH -> stringResource(R.string.settings2_navbar_style_full_width)
                else -> null
            },
            onClick = { ctx.openPage(SettingsPage.APPEARANCE_NAVBAR) },
            leadingIcon = { SettingsPageIcon(SettingsPage.APPEARANCE_NAVBAR) },
            modifier = Modifier.settingsRow(ctx, ROW_OPEN_NAVBAR),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_page_appearance_screensaver_title),
            subtitle = stringResource(R.string.settings2_page_appearance_screensaver_subtitle),
            value = null,
            onClick = { ctx.openPage(SettingsPage.APPEARANCE_SCREENSAVER) },
            leadingIcon = { SettingsPageIcon(SettingsPage.APPEARANCE_SCREENSAVER) },
            modifier = Modifier.settingsRow(ctx, ROW_OPEN_SCREENSAVER),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_appearance_home)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_appearance_classic_home),
            subtitle = stringResource(R.string.settings2_appearance_classic_home_desc),
            checked = showClassicHomeSections,
            onCheckedChange = { yuyuHomeSettings.setShowClassicSections(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_view_column_24) },
            modifier = Modifier.settingsRow(ctx, ROW_CLASSIC_HOME),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_appearance_collage_pattern),
            subtitle = stringResource(R.string.settings2_appearance_collage_pattern_desc),
            options = CollagePattern.entries.associate { it.storageKey to it.label },
            selected = uiState.collagePattern.storageKey,
            onSelected = { key ->
                settingsViewModel.setCollagePattern(CollagePattern.fromStorageKey(key))
            },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_view_column_24) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_COLLAGE_PATTERN),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_appearance_collage_rotate),
            subtitle = stringResource(R.string.settings2_appearance_collage_rotate_desc),
            checked = uiState.collageAutoRotate,
            onCheckedChange = { settingsViewModel.setCollageAutoRotate(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_shuffle_24) },
            modifier = Modifier.settingsRow(ctx, ROW_COLLAGE_ROTATE),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_appearance_start_layout)) {
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_appearance_start_on),
            subtitle = stringResource(R.string.settings2_appearance_start_on_desc),
            options = mapOf(
                LaunchTab.HOME to stringResource(R.string.tab_home),
                LaunchTab.SEARCH to stringResource(R.string.search),
                LaunchTab.LIBRARY to stringResource(R.string.tab_library),
            ),
            selected = uiState.launchTab,
            onSelected = { settingsViewModel.setLaunchTab(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.tab_24) },
            modifier = Modifier.settingsRow(ctx, ROW_START_ON),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_appearance_library_tabs),
            subtitle = stringResource(R.string.settings2_appearance_library_tabs_desc),
            options = mapOf(
                LibraryNavigationMode.TAB_ROW to stringResource(R.string.settings2_appearance_library_tabs_row),
                LibraryNavigationMode.COMPACT_PILL to stringResource(R.string.settings2_appearance_library_tabs_pill),
            ),
            selected = uiState.libraryNavigationMode,
            onSelected = { settingsViewModel.setLibraryNavigationMode(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_library_music_24) },
            modifier = Modifier.settingsRow(ctx, ROW_LIBRARY_TABS),
        )
    }

    SettingsGroup(
        title = stringResource(R.string.settings2_appearance_performance),
        addBottomSpace = false,
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_appearance_smooth_corners),
            subtitle = costNote(
                stringResource(R.string.settings2_appearance_smooth_corners_desc),
                SettingsCost.PERFORMANCE,
            ),
            checked = useSmoothCorners,
            onCheckedChange = settingsViewModel::setUseSmoothCorners,
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_rounded_corner_24) },
            modifier = Modifier.settingsRow(ctx, ROW_SMOOTH_CORNERS),
        )
        // Shows nothing on displays without a mode above 60 Hz.
        SettingsRow(ctx, ROW_HIGH_REFRESH_RATE) {
            HighRefreshRateSettingItem()
        }
    }
}
