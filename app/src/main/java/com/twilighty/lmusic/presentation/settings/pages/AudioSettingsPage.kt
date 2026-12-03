package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.jiosaavn.JioSaavnAudioQuality
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicAudioQuality
import com.twilighty.lmusic.presentation.jiosaavn.JioSaavnSettingsViewModel
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.settings.SettingsChoiceRow
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsHomeViewModel
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRowIds
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.settingsRow
import com.twilighty.lmusic.presentation.ytmusic.YouTubeMusicSettingsViewModel

// Owner: page agent B2. Page: SettingsPage.AUDIO.
// Sound: equalizer, volume levelling, streaming and download quality, output.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "audio"

private const val ROW_VOLUME_LEVELLING = "replaygain_enabled"
private const val ROW_LEVEL_BY = "replaygain_use_album_gain"
private const val ROW_DOWNLOAD_QUALITY_YTMUSIC = "ytmusic_download_quality"
private const val ROW_DOWNLOAD_QUALITY_JIOSAAVN = "jiosaavn_download_quality"
private const val ROW_HIFI = "hi_fi_mode_enabled"
private const val ROW_DEVICE_INFO = "device_capabilities"

private const val SECTION_STREAMING = "Streaming quality"
private const val SECTION_DOWNLOAD = "Download quality"
private const val SECTION_OUTPUT = "Output"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val audioSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = SettingsRowIds.EQUALIZER, pageId = PAGE_ID, title = "Equalizer",
        keywords = listOf("eq", "bass", "treble", "presets", "bass boost", "sound effects", "tone"),
    ),
    SettingsSearchEntry(
        rowId = ROW_VOLUME_LEVELLING, pageId = PAGE_ID, title = "Volume levelling",
        keywords = listOf(
            "enable replaygain", "replaygain", "replay gain", "volume normalization",
            "volume normalisation", "normalise", "normalize", "leveling", "loudness",
            "same volume", "even volume",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_LEVEL_BY, pageId = PAGE_ID, title = "Level by",
        keywords = listOf(
            "gain mode", "track gain", "album gain", "replaygain", "normalise per album",
            "normalize per track",
        ),
    ),
    SettingsSearchEntry(
        rowId = SettingsRowIds.STREAM_QUALITY_YTMUSIC, pageId = PAGE_ID, title = "YouTube Music",
        keywords = listOf(
            "streaming quality", "youtube", "yt music", "audio quality", "bitrate", "kbps",
            "data", "mobile data", "data saver", "high", "normal",
        ),
        section = SECTION_STREAMING,
    ),
    SettingsSearchEntry(
        rowId = SettingsRowIds.STREAM_QUALITY_JIOSAAVN, pageId = PAGE_ID, title = "JioSaavn",
        keywords = listOf(
            "streaming quality", "saavn", "jio", "audio quality", "bitrate", "kbps", "320 kbps",
            "160 kbps", "96 kbps", "pro", "data", "mobile data", "data saver",
        ),
        section = SECTION_STREAMING,
    ),
    SettingsSearchEntry(
        rowId = ROW_DOWNLOAD_QUALITY_YTMUSIC, pageId = PAGE_ID, title = "YouTube Music",
        keywords = listOf(
            "download quality", "youtube", "yt music", "downloads", "opus", "offline",
            "bitrate", "kbps", "download folder", "storage",
        ),
        section = SECTION_DOWNLOAD,
    ),
    SettingsSearchEntry(
        rowId = ROW_DOWNLOAD_QUALITY_JIOSAAVN, pageId = PAGE_ID, title = "JioSaavn",
        keywords = listOf(
            "download quality", "saavn", "jio", "downloads", "m4a", "aac", "offline", "bitrate",
            "kbps", "320 kbps", "download folder", "storage",
        ),
        section = SECTION_DOWNLOAD,
    ),
    SettingsSearchEntry(
        rowId = ROW_HIFI, pageId = PAGE_ID, title = "Hi-Fi output",
        keywords = listOf(
            "hi-fi mode", "hifi", "high fidelity", "float", "32-bit", "32 bit", "pcm float",
            "audiophile", "lossless", "bit depth",
        ),
        section = SECTION_OUTPUT,
    ),
    SettingsSearchEntry(
        rowId = ROW_DEVICE_INFO, pageId = PAGE_ID, title = "Device audio info",
        keywords = listOf(
            "device capabilities", "codecs", "sample rate", "supported formats", "dac",
            "bluetooth codec", "audio output",
        ),
        section = SECTION_OUTPUT,
    ),
)

@Composable
fun AudioSettingsPage(ctx: SettingsPageContext) {
    // The equalizer's on/off flag, read the same way the Settings home reads it.
    val equalizerViewModel: SettingsHomeViewModel = hiltViewModel()
    val youTubeMusicViewModel: YouTubeMusicSettingsViewModel = hiltViewModel()
    val jioSaavnViewModel: JioSaavnSettingsViewModel = hiltViewModel()
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel

    val equalizerEnabled by equalizerViewModel.equalizerEnabled.collectAsStateWithLifecycle()
    val youTubeMusicStreamQuality by youTubeMusicViewModel.streamQuality.collectAsStateWithLifecycle()
    val youTubeMusicDownloadQuality by youTubeMusicViewModel.downloadQuality.collectAsStateWithLifecycle()
    val jioSaavnStreamQuality by jioSaavnViewModel.streamQuality.collectAsStateWithLifecycle()
    val jioSaavnDownloadQuality by jioSaavnViewModel.downloadQuality.collectAsStateWithLifecycle()

    val youTubeMusicOptions = YouTubeMusicAudioQuality.entries.associateWith { it.label }
    val jioSaavnOptions = mutableMapOf<JioSaavnAudioQuality, String>()
    JioSaavnAudioQuality.entries.forEach { quality ->
        jioSaavnOptions[quality] =
            stringResource(R.string.settings2_audio_quality_kbps, quality.label, quality.kbps)
    }

    val youTubeMusic = stringResource(R.string.settings2_audio_service_ytmusic)
    val jioSaavn = stringResource(R.string.settings2_audio_service_jiosaavn)

    SettingsGroup {
        SettingsValueRow(
            title = stringResource(R.string.settings2_audio_equalizer),
            value = stringResource(
                if (equalizerEnabled) R.string.settings2_value_on else R.string.settings2_value_off
            ),
            onClick = { ctx.openRoute(Screen.Equalizer.route) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.GraphicEq) },
            modifier = Modifier.settingsRow(ctx, SettingsRowIds.EQUALIZER),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_audio_volume_levelling),
            subtitle = stringResource(R.string.settings2_audio_volume_levelling_desc),
            checked = uiState.replayGainEnabled,
            onCheckedChange = { settingsViewModel.setReplayGainEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_volume_down_24) },
            modifier = Modifier.settingsRow(ctx, ROW_VOLUME_LEVELLING),
        )
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_audio_level_by),
            options = mapOf(
                "track" to stringResource(R.string.settings2_audio_level_by_track),
                "album" to stringResource(R.string.settings2_audio_level_by_album),
            ),
            selected = if (uiState.replayGainUseAlbumGain) "album" else "track",
            onSelected = { settingsViewModel.setReplayGainUseAlbumGain(it == "album") },
            subtitle = stringResource(
                if (uiState.replayGainEnabled) {
                    R.string.settings2_audio_level_by_desc
                } else {
                    R.string.settings2_audio_level_by_disabled
                }
            ),
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_volume_down_24) },
            enabled = uiState.replayGainEnabled,
            modifier = Modifier.settingsRow(ctx, ROW_LEVEL_BY),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_audio_streaming_quality)) {
        SettingsChoiceRow(
            title = youTubeMusic,
            options = youTubeMusicOptions,
            selected = youTubeMusicStreamQuality,
            onSelected = { youTubeMusicViewModel.setStreamQuality(it) },
            subtitle = stringResource(R.string.settings2_audio_ytmusic_stream_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.MusicNote) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, SettingsRowIds.STREAM_QUALITY_YTMUSIC),
        )
        SettingsChoiceRow(
            title = jioSaavn,
            options = jioSaavnOptions,
            selected = jioSaavnStreamQuality,
            onSelected = { jioSaavnViewModel.setStreamQuality(it) },
            subtitle = stringResource(R.string.settings2_audio_jiosaavn_stream_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.MusicNote) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, SettingsRowIds.STREAM_QUALITY_JIOSAAVN),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_audio_download_quality)) {
        SettingsChoiceRow(
            title = youTubeMusic,
            options = youTubeMusicOptions,
            selected = youTubeMusicDownloadQuality,
            onSelected = { youTubeMusicViewModel.setDownloadQuality(it) },
            subtitle = stringResource(R.string.settings2_audio_ytmusic_download_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Download) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_DOWNLOAD_QUALITY_YTMUSIC),
        )
        SettingsChoiceRow(
            title = jioSaavn,
            options = jioSaavnOptions,
            selected = jioSaavnDownloadQuality,
            onSelected = { jioSaavnViewModel.setDownloadQuality(it) },
            subtitle = stringResource(R.string.settings2_audio_jiosaavn_download_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Download) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_DOWNLOAD_QUALITY_JIOSAAVN),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_audio_output)) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_audio_hifi),
            subtitle = stringResource(R.string.settings2_audio_hifi_desc),
            checked = uiState.hiFiModeEnabled,
            onCheckedChange = { settingsViewModel.setHiFiModeEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.outline_high_quality_24) },
            enabled = uiState.hiFiModeDeviceSupported,
            disabledReason = stringResource(R.string.settings2_audio_hifi_unsupported),
            modifier = Modifier.settingsRow(ctx, ROW_HIFI),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_audio_device_info),
            value = null,
            subtitle = stringResource(R.string.settings2_audio_device_info_desc),
            onClick = { ctx.openRoute(Screen.DeviceCapabilities.route) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Memory) },
            modifier = Modifier.settingsRow(ctx, ROW_DEVICE_INFO),
        )
    }
}
