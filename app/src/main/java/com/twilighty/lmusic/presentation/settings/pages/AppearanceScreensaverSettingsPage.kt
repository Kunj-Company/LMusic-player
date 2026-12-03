package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.runtime.Composable
import com.twilighty.lmusic.presentation.screensaver.ScreensaverSettingsSection
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry

// Owner: page agent B3. Page: SettingsPage.APPEARANCE_SCREENSAVER.
// Appearance › Screensaver: ScreensaverSettingsSection as is.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "appearance_screensaver"

/**
 * The whole section is one tagged block: ScreensaverSettingsSection owns its rows (and its
 * location permission launcher) and takes no modifier, so every search entry below points here.
 */
private const val ROW_SECTION = "screensaver"

/**
 * Search entries for this page: one per row of ScreensaverSettingsSection, all with the
 * section's row id (the rows cannot be tagged one by one). Leave `path` empty (it is built from
 * the page title and `section`). The page itself is already searchable.
 */
val appearanceScreensaverSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "Start screensaver",
        keywords = listOf("open screensaver", "clock", "now playing", "dim screen", "bedside", "dock"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID,
        title = "Offer screensaver when charging in landscape",
        keywords = listOf("charging offer", "charger", "sideways", "landscape", "ask", "prompt"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "Clock style",
        keywords = listOf("screensaver clock", "large digital", "minimal", "time"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "Show album art",
        keywords = listOf("screensaver artwork", "cover", "album art"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "Burn-in protection",
        keywords = listOf("burn in", "oled", "amoled", "pixel shift", "shift interval", "screen burn"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "Show weather",
        keywords = listOf("screensaver weather", "open-meteo", "temperature", "forecast"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "Use my approximate location",
        keywords = listOf("weather location", "location permission", "coarse location", "gps"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "City",
        keywords = listOf("weather city", "place", "town", "search city"),
    ),
    SettingsSearchEntry(
        rowId = ROW_SECTION, pageId = PAGE_ID, title = "System screen saver",
        keywords = listOf("daydream", "dream", "display settings", "android screen saver"),
    ),
)

@Composable
fun AppearanceScreensaverSettingsPage(ctx: SettingsPageContext) {
    SettingsGroup(addBottomSpace = false) {
        SettingsRow(ctx, ROW_SECTION) {
            ScreensaverSettingsSection()
        }
    }
}
