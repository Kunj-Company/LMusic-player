package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.media3.common.util.UnstableApi
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.LyricsSourcePreference
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.settings.SettingsChoiceRow
import com.twilighty.lmusic.presentation.settings.SettingsConfirmDialog
import com.twilighty.lmusic.presentation.settings.SettingsCost
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.costNote
import com.twilighty.lmusic.presentation.settings.settingsRow

// Owner: page agent B1. Page: SettingsPage.LYRICS.
// Lyrics: finding lyrics, the lyrics screen, and Reset imported lyrics.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "lyrics"

private const val ROW_FIND_ONLINE = "find_synced_lyrics_online"
private const val ROW_SOURCE_ORDER = "lyrics_source_preference"
private const val ROW_IMMERSIVE = "immersive_lyrics_enabled"
private const val ROW_HIDE_CONTROLS_AFTER = "immersive_lyrics_timeout"
private const val ROW_ANIMATED = "use_animated_lyrics"
private const val ROW_BLUR = "animated_lyrics_blur_enabled"
private const val ROW_BLUR_STRENGTH = "animated_lyrics_blur_strength"
private const val ROW_RESET_LYRICS = "reset_imported_lyrics"

private const val SECTION_FINDING = "Finding lyrics"
private const val SECTION_SCREEN = "Lyrics screen"

/** The blur strength slider's range. The stored default (2.5) is outside it. */
private const val BLUR_STRENGTH_MIN = 0.1f
private const val BLUR_STRENGTH_MAX = 2.0f

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val lyricsSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_FIND_ONLINE, pageId = PAGE_ID, title = "Find synced lyrics online",
        keywords = listOf(
            "lrclib", "timed lyrics", "download lyrics", "fetch lyrics", "internet", "online",
            "data", "karaoke",
        ),
        section = SECTION_FINDING,
    ),
    SettingsSearchEntry(
        rowId = ROW_SOURCE_ORDER, pageId = PAGE_ID, title = "Source order",
        keywords = listOf(
            "lyrics source priority", "lyrics source", "embedded first", "online first",
            "local first", "lrc", "priority",
        ),
        section = SECTION_FINDING,
    ),
    SettingsSearchEntry(
        rowId = ROW_AUTO_SCAN_LRC_FILES, pageId = PAGE_ID, title = "Scan .lrc files with the library",
        keywords = listOf(
            "auto-scan .lrc files", "lrc", "lyrics files", "local lyrics", "synced lyrics",
            "sidecar",
        ),
        section = SECTION_FINDING,
    ),
    SettingsSearchEntry(
        rowId = ROW_IMMERSIVE, pageId = PAGE_ID, title = "Immersive lyrics",
        keywords = listOf(
            "auto-hide controls", "hide controls", "full screen lyrics", "large text",
            "bigger lyrics", "enlarge text",
        ),
        section = SECTION_SCREEN,
    ),
    SettingsSearchEntry(
        rowId = ROW_HIDE_CONTROLS_AFTER, pageId = PAGE_ID, title = "Hide controls after",
        keywords = listOf("auto-hide delay", "timeout", "seconds", "immersive lyrics", "delay"),
        section = SECTION_SCREEN,
    ),
    SettingsSearchEntry(
        rowId = ROW_ANIMATED, pageId = PAGE_ID, title = "Animated lyrics",
        keywords = listOf(
            "animated lyrics (high-end devices)", "spring animations", "lyrics animation",
            "motion", "visual effects", "battery", "frame drops", "lag",
        ),
        section = SECTION_SCREEN,
    ),
    SettingsSearchEntry(
        rowId = ROW_BLUR, pageId = PAGE_ID, title = "Blur",
        keywords = listOf("lyric blur effect", "lyrics blur", "depth of field", "inactive lyrics"),
        section = SECTION_SCREEN,
    ),
    SettingsSearchEntry(
        rowId = ROW_BLUR_STRENGTH, pageId = PAGE_ID, title = "Blur strength",
        keywords = listOf("blur intensity", "lyrics blur", "blur amount"),
        section = SECTION_SCREEN,
    ),
    SettingsSearchEntry(
        rowId = ROW_RESET_LYRICS, pageId = PAGE_ID, title = "Reset imported lyrics",
        keywords = listOf(
            "clear lyrics", "delete lyrics", "remove lyrics", "wrong lyrics", "lyrics database",
        ),
    ),
)

@androidx.annotation.OptIn(UnstableApi::class) // PlayerViewModel.resetAllLyrics
@Composable
fun LyricsSettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel
    var showResetLyricsDialog by remember { mutableStateOf(false) }

    // Shown clamped into the slider's range, so an out-of-range stored value cannot break the
    // slider. Nothing is written until the slider is moved.
    val storedBlurStrength = uiState.animatedLyricsBlurStrength
        .coerceIn(BLUR_STRENGTH_MIN, BLUR_STRENGTH_MAX)
    // Slider draft: move freely, save once when the finger lifts.
    var blurStrengthDraft by remember(storedBlurStrength) { mutableStateOf(storedBlurStrength) }

    SettingsGroup(title = stringResource(R.string.settings2_lyrics_finding)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_lyrics_find_online_title),
            subtitle = stringResource(R.string.settings2_lyrics_find_online_subtitle),
            checked = uiState.findSyncedLyricsOnline,
            onCheckedChange = { settingsViewModel.setFindSyncedLyricsOnline(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Language) },
            modifier = Modifier.settingsRow(ctx, ROW_FIND_ONLINE),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_lyrics_source_order_title),
            subtitle = stringResource(R.string.settings2_lyrics_source_order_subtitle),
            options = mapOf(
                LyricsSourcePreference.EMBEDDED_FIRST to
                    stringResource(R.string.settings2_lyrics_source_embedded_first),
                LyricsSourcePreference.API_FIRST to
                    stringResource(R.string.settings2_lyrics_source_online_first),
                LyricsSourcePreference.LOCAL_FIRST to
                    stringResource(R.string.settings2_lyrics_source_local_first),
            ),
            selected = uiState.lyricsSourcePreference,
            onSelected = { settingsViewModel.setLyricsSourcePreference(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_lyrics_24) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_SOURCE_ORDER),
        )
        // The same stored value as Library › Advanced: a second way in.
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_library_scan_lrc_title),
            subtitle = stringResource(R.string.settings2_library_scan_lrc_subtitle),
            checked = uiState.autoScanLrcFiles,
            onCheckedChange = { settingsViewModel.setAutoScanLrcFiles(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Folder) },
            modifier = Modifier.settingsRow(ctx, ROW_AUTO_SCAN_LRC_FILES),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_lyrics_screen)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_lyrics_immersive_title),
            subtitle = stringResource(R.string.settings2_lyrics_immersive_subtitle),
            checked = uiState.immersiveLyricsEnabled,
            onCheckedChange = { settingsViewModel.setImmersiveLyricsEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_lyrics_24) },
            modifier = Modifier.settingsRow(ctx, ROW_IMMERSIVE),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_lyrics_hide_controls_title),
            subtitle = if (uiState.immersiveLyricsEnabled) {
                stringResource(R.string.settings2_lyrics_hide_controls_subtitle)
            } else {
                stringResource(R.string.settings2_lyrics_needs_immersive)
            },
            options = mapOf(
                3000L to stringResource(R.string.settings2_value_seconds, 3),
                4000L to stringResource(R.string.settings2_value_seconds, 4),
                5000L to stringResource(R.string.settings2_value_seconds, 5),
                6000L to stringResource(R.string.settings2_value_seconds, 6),
            ),
            selected = uiState.immersiveLyricsTimeout,
            onSelected = { settingsViewModel.setImmersiveLyricsTimeout(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Timer) },
            enabled = uiState.immersiveLyricsEnabled,
            modifier = Modifier.settingsRow(ctx, ROW_HIDE_CONTROLS_AFTER),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_lyrics_animated_title),
            subtitle = costNote(
                stringResource(R.string.settings2_lyrics_animated_subtitle),
                SettingsCost.BATTERY,
            ),
            checked = uiState.useAnimatedLyrics,
            onCheckedChange = settingsViewModel::setUseAnimatedLyrics,
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.MusicNote) },
            modifier = Modifier.settingsRow(ctx, ROW_ANIMATED),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_lyrics_blur_title),
            subtitle = stringResource(R.string.settings2_lyrics_blur_subtitle),
            checked = uiState.animatedLyricsBlurEnabled,
            onCheckedChange = settingsViewModel::setAnimatedLyricsBlurEnabled,
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.BlurOn) },
            enabled = uiState.useAnimatedLyrics,
            disabledReason = stringResource(R.string.settings2_lyrics_needs_animated),
            modifier = Modifier.settingsRow(ctx, ROW_BLUR),
        )
        val blurStrengthEnabled = uiState.useAnimatedLyrics && uiState.animatedLyricsBlurEnabled
        LibrarySliderRow(
            title = stringResource(R.string.settings2_lyrics_blur_strength_title),
            subtitle = when {
                blurStrengthEnabled -> stringResource(R.string.settings2_lyrics_blur_strength_subtitle)
                !uiState.useAnimatedLyrics -> stringResource(R.string.settings2_lyrics_needs_animated)
                else -> stringResource(R.string.settings2_lyrics_needs_blur)
            },
            value = blurStrengthDraft,
            valueText = stringResource(R.string.settings2_lyrics_blur_strength_value, blurStrengthDraft),
            valueRange = BLUR_STRENGTH_MIN..BLUR_STRENGTH_MAX,
            steps = 10,
            onValueChange = { blurStrengthDraft = it },
            onValueChangeFinished = {
                if (blurStrengthDraft != uiState.animatedLyricsBlurStrength) {
                    settingsViewModel.setAnimatedLyricsBlurStrength(blurStrengthDraft)
                }
            },
            enabled = blurStrengthEnabled,
            modifier = Modifier.settingsRow(ctx, ROW_BLUR_STRENGTH),
        )
    }

    // Destructive: last, and it asks first.
    SettingsGroup {
        SettingsValueRow(
            title = stringResource(R.string.settings2_lyrics_reset_title),
            value = null,
            subtitle = stringResource(R.string.settings2_lyrics_reset_subtitle),
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.ClearAll) },
            onClick = { showResetLyricsDialog = true },
            showChevron = false,
            modifier = Modifier.settingsRow(ctx, ROW_RESET_LYRICS),
        )
    }

    if (showResetLyricsDialog) {
        SettingsConfirmDialog(
            title = stringResource(R.string.settings2_lyrics_reset_dialog_title),
            text = stringResource(R.string.settings2_lyrics_reset_dialog_text),
            confirmLabel = stringResource(R.string.settings2_lyrics_reset_confirm),
            onConfirm = {
                LMusicHaptics.get().selection()
                showResetLyricsDialog = false
                ctx.playerViewModel.resetAllLyrics()
            },
            onDismiss = { showResetLyricsDialog = false },
        )
    }
}
