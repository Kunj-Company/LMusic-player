package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.playback.SmartShuffleSetting
import com.twilighty.lmusic.presentation.screens.BackgroundPlaybackBatteryItems
import com.twilighty.lmusic.presentation.screens.SliderSettingsItem
import com.twilighty.lmusic.presentation.screens.SmartCrossfadeSettingItem
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsRowIds
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.settingsRow
import kotlin.math.roundToInt

// Owner: page agent B2. Page: SettingsPage.PLAYBACK.
// Playback: transitions, shuffle and queue, background play, devices.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "playback"

private const val ROW_CROSSFADE_LENGTH = "crossfade_duration"
private const val ROW_SMART_CROSSFADE = "smart_crossfade"
private const val ROW_SMART_SHUFFLE = "smart_shuffle_enabled"
private const val ROW_REMEMBER_SHUFFLE = "persistent_shuffle_enabled"
private const val ROW_QUEUE_HISTORY = "show_queue_history"
private const val ROW_KEEP_PLAYING = "keep_playing_in_background"
private const val ROW_BATTERY = "battery_optimization"
private const val ROW_HEADPHONES_RESUME = "resume_on_headset_reconnect"
private const val ROW_CAST_AUTOPLAY = "disable_cast_autoplay"

private const val SECTION_TRANSITIONS = "Transitions"
private const val SECTION_SHUFFLE_QUEUE = "Shuffle and queue"
private const val SECTION_BACKGROUND = "In the background"
private const val SECTION_DEVICES = "Devices"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val playbackSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = SettingsRowIds.CROSSFADE, pageId = PAGE_ID, title = "Crossfade",
        keywords = listOf(
            "fade", "blend", "smooth transition", "transitions", "mix songs", "overlap",
            "gapless", "queue and transitions",
        ),
        section = SECTION_TRANSITIONS,
    ),
    SettingsSearchEntry(
        rowId = ROW_CROSSFADE_LENGTH, pageId = PAGE_ID, title = "Crossfade length",
        keywords = listOf("crossfade duration", "fade time", "seconds", "how long"),
        section = SECTION_TRANSITIONS,
    ),
    SettingsSearchEntry(
        rowId = ROW_SMART_CROSSFADE, pageId = PAGE_ID, title = "Smart crossfade",
        keywords = listOf("adaptive crossfade", "intro", "ending", "outro", "automatic fade"),
        section = SECTION_TRANSITIONS,
    ),
    SettingsSearchEntry(
        rowId = ROW_SMART_SHUFFLE, pageId = PAGE_ID, title = "Smart shuffle",
        keywords = listOf("random", "shuffle mode", "spread out artists", "repeat songs less"),
        section = SECTION_SHUFFLE_QUEUE,
    ),
    SettingsSearchEntry(
        rowId = ROW_REMEMBER_SHUFFLE, pageId = PAGE_ID, title = "Remember shuffle",
        keywords = listOf("persistent shuffle", "keep shuffle on", "shuffle after restart", "random"),
        section = SECTION_SHUFFLE_QUEUE,
    ),
    SettingsSearchEntry(
        rowId = ROW_QUEUE_HISTORY, pageId = PAGE_ID, title = "Show queue history",
        keywords = listOf("previously played", "played songs", "previous songs", "up next", "queue"),
        section = SECTION_SHUFFLE_QUEUE,
    ),
    SettingsSearchEntry(
        rowId = ROW_KEEP_PLAYING, pageId = PAGE_ID, title = "Keep playing after closing",
        keywords = listOf(
            "background playback", "background play", "stop when closed", "recents",
            "swipe away", "close app",
        ),
        section = SECTION_BACKGROUND,
    ),
    SettingsSearchEntry(
        rowId = ROW_BATTERY, pageId = PAGE_ID, title = "Battery optimization",
        keywords = listOf(
            "battery optimisation", "battery saver", "music stops", "killed in background",
            "doze", "power saving", "unrestricted battery",
        ),
        section = SECTION_BACKGROUND,
    ),
    SettingsSearchEntry(
        rowId = ROW_HEADPHONES_RESUME, pageId = PAGE_ID, title = "Resume when headphones reconnect",
        keywords = listOf(
            "headphones", "headset", "earbuds", "bluetooth", "auto resume", "reconnect",
            "auto play headphones",
        ),
        section = SECTION_DEVICES,
    ),
    SettingsSearchEntry(
        rowId = ROW_CAST_AUTOPLAY, pageId = PAGE_ID, title = "Start playing when casting connects",
        keywords = listOf(
            "cast", "chromecast", "auto-play on cast connect/disconnect", "autoplay", "auto play",
            "tv", "speaker",
        ),
        section = SECTION_DEVICES,
    ),
)

@Composable
fun PlaybackSettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel

    // Slider draft: the thumb moves freely and the value is saved once, when the finger lifts.
    var crossfadeLengthDraft by remember(uiState.crossfadeDuration) {
        mutableFloatStateOf(uiState.crossfadeDuration.toFloat())
    }

    SettingsGroup(title = stringResource(R.string.settings2_playback_transitions)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_playback_crossfade),
            subtitle = stringResource(R.string.settings2_playback_crossfade_desc),
            checked = uiState.isCrossfadeEnabled,
            onCheckedChange = { settingsViewModel.setCrossfadeEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_align_justify_space_even_24) },
            modifier = Modifier.settingsRow(ctx, SettingsRowIds.CROSSFADE),
        )
        // The kit slider cannot be greyed out, so it is shown only while crossfade is on (as
        // before). The wrapper is always there for search to scroll to.
        SettingsRow(ctx, ROW_CROSSFADE_LENGTH) {
            AnimatedVisibility(
                visible = uiState.isCrossfadeEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                SliderSettingsItem(
                    label = stringResource(R.string.settings2_playback_crossfade_length),
                    value = crossfadeLengthDraft,
                    valueRange = 1000f..12000f,
                    steps = 10,
                    onValueChange = { crossfadeLengthDraft = it },
                    onValueChangeFinished = {
                        settingsViewModel.setCrossfadeDuration(crossfadeLengthDraft.roundToInt())
                    },
                    valueText = { value -> "${(value / 1000).roundToInt()} s" },
                )
            }
        }
        // Disables itself and says why while crossfade is off.
        SettingsRow(ctx, ROW_SMART_CROSSFADE) {
            SmartCrossfadeSettingItem()
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_playback_shuffle_queue)) {
        SettingsRow(ctx, ROW_SMART_SHUFFLE) {
            SmartShuffleSetting()
        }
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_playback_remember_shuffle),
            subtitle = stringResource(R.string.settings2_playback_remember_shuffle_desc),
            checked = uiState.persistentShuffleEnabled,
            onCheckedChange = { settingsViewModel.setPersistentShuffleEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_shuffle_24) },
            modifier = Modifier.settingsRow(ctx, ROW_REMEMBER_SHUFFLE),
        )
        // Shows the value collected from the repository (showQueueHistoryFlow).
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_playback_queue_history),
            subtitle = stringResource(R.string.settings2_playback_queue_history_desc),
            checked = uiState.showQueueHistory,
            onCheckedChange = { settingsViewModel.setShowQueueHistory(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_queue_music_24) },
            modifier = Modifier.settingsRow(ctx, ROW_QUEUE_HISTORY),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_playback_background)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_playback_keep_playing),
            subtitle = stringResource(R.string.settings2_playback_keep_playing_desc),
            checked = uiState.keepPlayingInBackground,
            onCheckedChange = { settingsViewModel.setKeepPlayingInBackground(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.MusicNote) },
            modifier = Modifier.settingsRow(ctx, ROW_KEEP_PLAYING),
        )
        // Battery optimisation with its real state, plus help for phone makers' battery managers.
        SettingsRow(ctx, ROW_BATTERY) {
            BackgroundPlaybackBatteryItems()
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_playback_devices)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_playback_headphones_resume),
            subtitle = stringResource(R.string.settings2_playback_headphones_resume_desc),
            checked = uiState.resumeOnHeadsetReconnect,
            onCheckedChange = { settingsViewModel.setResumeOnHeadsetReconnect(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_headphones_24) },
            modifier = Modifier.settingsRow(ctx, ROW_HEADPHONES_RESUME),
        )
        // Stored inverted as disable_cast_autoplay: switch ON = stored false.
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_playback_cast_autoplay),
            subtitle = stringResource(R.string.settings2_playback_cast_autoplay_desc),
            checked = !uiState.disableCastAutoplay,
            onCheckedChange = { startPlaying -> settingsViewModel.setDisableCastAutoplay(!startPlaying) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_cast_24) },
            modifier = Modifier.settingsRow(ctx, ROW_CAST_AUTOPLAY),
        )
    }
}
