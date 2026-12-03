package com.twilighty.lmusic.presentation.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.preferences.AlbumArtQuality
import com.twilighty.lmusic.data.preferences.CarouselStyle
import com.twilighty.lmusic.data.preferences.ThemePreference
import com.twilighty.lmusic.presentation.components.player.LivingArtworkViewModel
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.settings.SettingsChoiceRow
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsSwitchRow
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.settingsRow

// Owner: page agent B3. Page: SettingsPage.APPEARANCE_PLAYER.
// Appearance › Now playing: player colours, artwork, file info, advanced.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "appearance_player"
private const val ROW_PLAYER_COLOURS = "player_theme_preference_v2"
private const val ROW_PALETTE_STYLE = "album_art_palette_style"
private const val ROW_CAROUSEL = "carousel_style"
private const val ROW_LIVING_ARTWORK = "living_artwork"
private const val ROW_FILE_INFO = "full_player_show_file_info"
private const val ROW_ART_RESOLUTION = "album_art_quality"
private const val ROW_LOADING_EXPERIMENTS = "player_loading_experiments"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val appearancePlayerSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_PLAYER_COLOURS, pageId = PAGE_ID, title = "Player colours",
        keywords = listOf(
            "player theme", "player colors", "album art", "system dynamic", "system colours",
            "system colors", "now playing colours",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_PALETTE_STYLE, pageId = PAGE_ID, title = "Palette style",
        keywords = listOf(
            "album art palette style", "tonal spot", "vibrant", "expressive", "fruit salad",
            "colour accuracy", "color accuracy", "album colours", "album colors",
        ),
    ),
    SettingsSearchEntry(
        rowId = ROW_CAROUSEL, pageId = PAGE_ID, title = "Artwork carousel",
        keywords = listOf(
            "carousel style", "no peek", "one peek", "one cover", "peek at next cover",
            "album carousel", "cover", "swipe covers", "zoom", "blur", "zoom and blur",
            "song change animation", "transition", "iphone", "next song animation",
        ),
        section = "Artwork",
    ),
    SettingsSearchEntry(
        rowId = ROW_LIVING_ARTWORK, pageId = PAGE_ID, title = "Living artwork",
        keywords = listOf("breathing cover", "cover animation", "pulse", "beat", "album art motion"),
        section = "Artwork",
    ),
    SettingsSearchEntry(
        rowId = ROW_FILE_INFO, pageId = PAGE_ID, title = "Show file info",
        keywords = listOf(
            "show player file info", "codec", "bitrate", "kbps", "sample rate", "khz", "format",
        ),
        section = "Artwork",
    ),
    SettingsSearchEntry(
        rowId = ROW_ART_RESOLUTION, pageId = PAGE_ID, title = "Album art resolution",
        keywords = listOf(
            "album art quality", "cover quality", "cover size", "256px", "512px", "800px",
            "original", "low", "medium", "high",
        ),
        section = "Advanced",
    ),
    SettingsSearchEntry(
        rowId = ROW_LOADING_EXPERIMENTS, pageId = PAGE_ID, title = "Player loading experiments",
        keywords = listOf(
            "experimental", "player ui loading tweaks", "delay", "loading tweaks", "placeholders",
            "player performance",
        ),
        section = "Advanced",
    ),
)

@Composable
fun AppearancePlayerSettingsPage(ctx: SettingsPageContext) {
    val uiState = ctx.uiState
    val settingsViewModel = ctx.settingsViewModel
    val livingArtworkSettings: LivingArtworkViewModel = hiltViewModel()
    val livingArtworkEnabled by livingArtworkSettings.enabled.collectAsStateWithLifecycle()

    SettingsGroup {
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_player_colours),
            subtitle = stringResource(R.string.settings2_player_colours_desc),
            options = mapOf(
                ThemePreference.ALBUM_ART to stringResource(R.string.settings2_player_colours_album_art),
                ThemePreference.DYNAMIC to stringResource(R.string.settings2_player_colours_system),
            ),
            selected = uiState.playerThemePreference,
            onSelected = { settingsViewModel.setPlayerThemePreference(it) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.PlayCircle) },
            modifier = Modifier.settingsRow(ctx, ROW_PLAYER_COLOURS),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_player_palette_style),
            subtitle = stringResource(R.string.settings2_player_palette_style_desc),
            value = uiState.albumArtPaletteStyle.label,
            onClick = { ctx.openRoute(Screen.PaletteStyle.route) },
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Style) },
            modifier = Modifier.settingsRow(ctx, ROW_PALETTE_STYLE),
        )
    }

    SettingsGroup(title = stringResource(R.string.settings2_player_artwork)) {
        // The old row offered these two. "Two covers" is listed only while it is the stored
        // value, so the row never shows a raw key.
        val offeredCarouselOptions = mapOf(
            CarouselStyle.ZOOM_BLUR to stringResource(R.string.settings2_player_carousel_zoom_blur),
            CarouselStyle.NO_PEEK to stringResource(R.string.settings2_player_carousel_one_cover),
            CarouselStyle.ONE_PEEK to stringResource(R.string.settings2_player_carousel_peek_next),
        )
        val twoCoversLabel = stringResource(R.string.settings2_player_carousel_peek_two)
        val carouselOptions = if (uiState.carouselStyle == CarouselStyle.TWO_PEEK) {
            offeredCarouselOptions + (CarouselStyle.TWO_PEEK to twoCoversLabel)
        } else {
            offeredCarouselOptions
        }
        SettingsChoiceRow(
            title = stringResource(R.string.settings2_player_carousel),
            subtitle = stringResource(R.string.settings2_player_carousel_desc),
            options = carouselOptions,
            selected = uiState.carouselStyle,
            onSelected = { settingsViewModel.setCarouselStyle(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_view_carousel_24) },
            valueBelow = true,
            modifier = Modifier.settingsRow(ctx, ROW_CAROUSEL),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_player_living_artwork),
            subtitle = stringResource(R.string.settings2_player_living_artwork_desc),
            checked = livingArtworkEnabled,
            onCheckedChange = { livingArtworkSettings.setEnabled(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_album_24) },
            modifier = Modifier.settingsRow(ctx, ROW_LIVING_ARTWORK),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings2_player_file_info),
            subtitle = stringResource(R.string.settings2_player_file_info_desc),
            checked = uiState.showPlayerFileInfo,
            onCheckedChange = { settingsViewModel.setShowPlayerFileInfo(it) },
            leadingIcon = { SettingsLeadingIcon(R.drawable.rounded_attach_file_24) },
            modifier = Modifier.settingsRow(ctx, ROW_FILE_INFO),
        )
    }

    // Two rows only, so a plain header and not the Advanced fold.
    SettingsGroup(
        title = stringResource(R.string.settings2_advanced_title),
        addBottomSpace = false,
    ) {
        SettingsRow(ctx, ROW_ART_RESOLUTION) {
            PlayerAlbumArtResolutionControl(
                selected = uiState.albumArtQuality,
                onSelected = { settingsViewModel.setAlbumArtQuality(it) },
            )
        }
        SettingsValueRow(
            title = stringResource(R.string.settings2_player_loading_experiments),
            subtitle = stringResource(R.string.settings2_player_loading_experiments_desc),
            value = null,
            onClick = { ctx.openRoute(Screen.Experimental.route) },
            leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Science) },
            modifier = Modifier.settingsRow(ctx, ROW_LOADING_EXPERIMENTS),
        )
    }
}

/**
 * The "Album Art Resolution" picker of ExperimentalSettingsScreen: one line per
 * [AlbumArtQuality], applied on tap. Here it sits in a settings row surface with a title, and
 * each line is a radio button for screen readers.
 */
@Composable
private fun PlayerAlbumArtResolutionControl(
    selected: AlbumArtQuality,
    onSelected: (AlbumArtQuality) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings2_player_art_resolution),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.settings2_player_art_resolution_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(
                modifier = Modifier
                    .padding(start = 8.dp, end = 8.dp, top = 12.dp)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AlbumArtQuality.entries.forEach { quality ->
                    val isSelected = quality == selected
                    val qualityLine = playerAlbumArtQualityLine(quality)
                    val optionShape = RoundedCornerShape(12.dp)
                    Surface(
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = optionShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(optionShape)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelected(quality) }
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qualityLine.substringBefore(" - "),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                qualityLine.substringAfter(" - ", "").takeIf { it.isNotEmpty() }?.let { desc ->
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun playerAlbumArtQualityLine(quality: AlbumArtQuality): String =
    stringResource(
        when (quality) {
            AlbumArtQuality.LOW -> R.string.presentation_batch_f_album_art_quality_low_line
            AlbumArtQuality.MEDIUM -> R.string.presentation_batch_f_album_art_quality_medium_line
            AlbumArtQuality.HIGH -> R.string.presentation_batch_f_album_art_quality_high_line
            AlbumArtQuality.ORIGINAL -> R.string.presentation_batch_f_album_art_quality_original_line
        }
    )
