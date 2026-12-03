package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Style
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.preferences.NavBarStyle
import com.twilighty.lmusic.presentation.settings.SettingsChoiceRow
import com.twilighty.lmusic.presentation.settings.SettingsCost
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.costNote
import com.twilighty.lmusic.presentation.settings.settingsRow

// Owner: page agent B3. Page: SettingsPage.APPEARANCE_NAVBAR.
// Appearance › Navigation bar: style, compact mode, corner radius, liquid glass.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "appearance_navbar"
private const val ROW_STYLE = "nav_bar_style"
private const val ROW_COMPACT = "nav_bar_compact_mode"
private const val ROW_CORNER_RADIUS = "nav_bar_corner_radius"
private const val ROW_LIQUID_GLASS = "nav_bar_liquid_glass_effects"

/** The slider screen's route. It has no `Screen` constant (see AppNavigation.kt). */
private const val CORNER_RADIUS_ROUTE = "nav_bar_corner_radius"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val appearanceNavBarSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_STYLE, pageId = PAGE_ID, title = "Style",
        keywords = listOf(
            "navbar style", "nav bar style", "navigation bar style", "bottom bar", "default",
            "full width", "floating",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_COMPACT, pageId = PAGE_ID, title = "Compact mode",
        keywords = listOf(
            "navbar", "nav bar", "navigation bar", "icons only", "hide labels", "smaller bar",
            "bar height",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_CORNER_RADIUS, pageId = PAGE_ID, title = "Corner radius",
        keywords = listOf(
            "navbar corner radius", "nav bar", "navigation bar", "rounded corners", "roundness",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_LIQUID_GLASS, pageId = PAGE_ID, title = "Liquid glass effects",
        keywords = listOf(
            "navbar", "nav bar", "navigation bar", "glass", "blur", "refraction", "squish",
            "battery", "gpu", "battery saver",
        ),
    ),
)

@Composable
fun AppearanceNavBarSettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel

    SettingsGroup(addBottomSpace = false) {
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_navbar_style),
            subtitle = stringResource(R.string.settings2_navbar_style_desc),
            options = mapOf(
                NavBarStyle.DEFAULT to stringResource(R.string.settings2_navbar_style_default),
                NavBarStyle.FULL_WIDTH to stringResource(R.string.settings2_navbar_style_full_width),
            ),
            selected = uiState.navBarStyle,
            onSelected = { settingsViewModel.setNavBarStyle(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Style) },
            modifier = Modifier.settingsRow(ctx, ROW_STYLE),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_navbar_compact),
            subtitle = stringResource(R.string.settings2_navbar_compact_desc),
            checked = uiState.navBarCompactMode,
            onCheckedChange = { settingsViewModel.setNavBarCompactMode(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_view_week_24) },
            modifier = Modifier.settingsRow(ctx, ROW_COMPACT),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_navbar_corner_radius),
            subtitle = stringResource(R.string.settings2_navbar_corner_radius_desc),
            value = stringResource(
                R.string.settings2_navbar_corner_radius_value,
                uiState.navBarCornerRadius,
            ),
            onClick = { ctx.openRoute(CORNER_RADIUS_ROUTE) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_rounded_corner_24) },
            modifier = Modifier.settingsRow(ctx, ROW_CORNER_RADIUS),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_navbar_liquid_glass),
            subtitle = costNote(
                stringResource(R.string.settings2_navbar_liquid_glass_desc),
                SettingsCost.BATTERY,
            ),
            checked = uiState.navBarLiquidGlassEffects,
            onCheckedChange = { settingsViewModel.setNavBarLiquidGlassEffects(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Style) },
            modifier = Modifier.settingsRow(ctx, ROW_LIQUID_GLASS),
        )
    }
}
