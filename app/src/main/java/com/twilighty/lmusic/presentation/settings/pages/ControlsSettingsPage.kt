package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.gestures.GestureSettingsSection
import com.twilighty.lmusic.presentation.haptics.HapticsSettingsSection
import com.twilighty.lmusic.presentation.navigation.SwipeBetweenPagesSetting
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.settingsRow

// Owner: page agent B4. Page: SettingsPage.CONTROLS.
// Gestures and haptics: in the player, moving around, haptics.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "controls"

private const val ROW_TAP_BACKGROUND = "tap_background_closes_player"

/** The whole GestureSettingsSection: double-tap, shake (+ sensitivity), face-down, resume. */
private const val ROW_PLAYER_GESTURES = "player_gestures"
private const val ROW_SWIPE_PAGES = "swipe_between_pages"
private const val ROW_FOLDER_BACK = "folder_back_gesture_navigation"

/** The whole HapticsSettingsSection: level and seek ticks. */
private const val ROW_HAPTICS = "haptics"

private const val SECTION_PLAYER = "In the player"
private const val SECTION_MOVING = "Moving around"
private const val SECTION_HAPTICS = "Haptics"

/**
 * Search entries for this page. The rows inside the reused gesture and haptics sections share
 * the id of the section they sit in, so a result scrolls to and lights up that section.
 */
val controlsSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_TAP_BACKGROUND, pageId = PAGE_ID, title = "Tap background to close player",
        keywords = listOf(
            "tap background closes player", "player gestures", "dismiss player", "close player",
            "blurred background", "player sheet",
        ),
        section = SECTION_PLAYER,
    ),
    SettingsSearchEntry(
        rowId = ROW_PLAYER_GESTURES, pageId = PAGE_ID, title = "Double-tap artwork to like",
        keywords = listOf(
            "double tap", "like", "favourite", "favorite", "heart", "cover", "album art", "gestures",
        ),
        section = SECTION_PLAYER,
    ),
    SettingsSearchEntry(
        rowId = ROW_PLAYER_GESTURES, pageId = PAGE_ID, title = "Shake for next song",
        keywords = listOf(
            "shake to shuffle", "shake to skip", "skip", "next track", "motion", "gestures",
            "accelerometer",
        ),
        section = SECTION_PLAYER,
    ),
    SettingsSearchEntry(
        rowId = ROW_PLAYER_GESTURES, pageId = PAGE_ID, title = "Shake sensitivity",
        keywords = listOf("shake strength", "low", "medium", "high", "firm shake", "light shake"),
        section = SECTION_PLAYER,
    ),
    SettingsSearchEntry(
        rowId = ROW_PLAYER_GESTURES, pageId = PAGE_ID, title = "Turn face-down to pause",
        keywords = listOf(
            "flip to pause", "face down", "flip", "turn over", "screen down", "pause", "motion",
        ),
        section = SECTION_PLAYER,
    ),
    SettingsSearchEntry(
        rowId = ROW_PLAYER_GESTURES, pageId = PAGE_ID, title = "Resume when face-up",
        keywords = listOf("face up", "flip back", "turn over", "resume", "continue playing"),
        section = SECTION_PLAYER,
    ),
    SettingsSearchEntry(
        rowId = ROW_SWIPE_PAGES, pageId = PAGE_ID, title = "Swipe between pages",
        keywords = listOf(
            "navigation", "swipe left", "swipe right", "tabs", "home", "library", "search", "stats",
            "page swipe",
        ),
        section = SECTION_MOVING,
    ),
    SettingsSearchEntry(
        rowId = ROW_FOLDER_BACK, pageId = PAGE_ID, title = "Back gesture steps through folders",
        keywords = listOf(
            "back gesture controls folders", "folders", "system back", "back button", "folder stack",
            "folders tab",
        ),
        section = SECTION_MOVING,
    ),
    SettingsSearchEntry(
        rowId = ROW_HAPTICS, pageId = PAGE_ID, title = "Haptics",
        keywords = listOf(
            "vibration", "vibrate", "haptic feedback", "buzz", "off", "subtle", "full", "strong",
            "touch feedback",
        ),
        section = SECTION_HAPTICS,
    ),
    SettingsSearchEntry(
        rowId = ROW_HAPTICS, pageId = PAGE_ID, title = "Seek ticks",
        keywords = listOf("scrub", "seek bar", "tick", "vibration while seeking", "haptics"),
        section = SECTION_HAPTICS,
    ),
)

@Composable
fun ControlsSettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState

    SettingsGroup(title = stringResource(R.string.settings2_controls_in_player)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_controls_tap_background),
            subtitle = stringResource(R.string.settings2_controls_tap_background_desc),
            checked = uiState.tapBackgroundClosesPlayer,
            onCheckedChange = { ctx.settingsViewModel.setTapBackgroundClosesPlayer(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_touch_app_24) },
            modifier = Modifier.settingsRow(ctx, ROW_TAP_BACKGROUND),
        )
        // Double-tap to like, shake for next song (+ sensitivity), face-down to pause, resume
        // when face-up and the note about motion gestures: the existing section, as it is.
        SettingsRow(ctx, ROW_PLAYER_GESTURES) {
            GestureSettingsSection()
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_controls_moving_around)) {
        SettingsRow(ctx, ROW_SWIPE_PAGES) {
            SwipeBetweenPagesSetting()
        }
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_controls_folder_back),
            subtitle = stringResource(R.string.settings2_controls_folder_back_desc),
            checked = uiState.folderBackGestureNavigation,
            onCheckedChange = { ctx.settingsViewModel.setFolderBackGestureNavigation(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_touch_app_24) },
            modifier = Modifier.settingsRow(ctx, ROW_FOLDER_BACK),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_controls_haptics)) {
        // Level (Off / Subtle / Full / Strong) and seek ticks. Off also clears the legacy
        // haptics switch.
        SettingsRow(ctx, ROW_HAPTICS) {
            HapticsSettingsSection()
        }
    }
}
