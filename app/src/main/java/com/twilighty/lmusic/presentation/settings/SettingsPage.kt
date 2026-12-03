package com.twilighty.lmusic.presentation.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.twilighty.lmusic.R

/**
 * Every page of the redesigned Settings. [id] is the `pageId` route argument
 * (`settings_page/{pageId}`), so it must never change once shipped.
 *
 * Exactly one of [icon] / [iconRes] is set. [parent] is set for sub-pages, which are reached
 * from their parent page and not from the Settings home.
 */
enum class SettingsPage(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector? = null,
    @DrawableRes val iconRes: Int? = null,
    val parent: SettingsPage? = null,
) {
    LIBRARY(
        id = "library",
        titleRes = R.string.settings2_page_library_title,
        subtitleRes = R.string.settings2_page_library_subtitle,
        icon = Icons.Rounded.LibraryMusic,
    ),
    PLAYBACK(
        id = "playback",
        titleRes = R.string.settings2_page_playback_title,
        subtitleRes = R.string.settings2_page_playback_subtitle,
        icon = Icons.Rounded.MusicNote,
    ),
    AUDIO(
        id = "audio",
        titleRes = R.string.settings2_page_audio_title,
        subtitleRes = R.string.settings2_page_audio_subtitle,
        icon = Icons.Rounded.GraphicEq,
    ),
    APPEARANCE(
        id = "appearance",
        titleRes = R.string.settings2_page_appearance_title,
        subtitleRes = R.string.settings2_page_appearance_subtitle,
        icon = Icons.Rounded.Palette,
    ),
    APPEARANCE_PLAYER(
        id = "appearance_player",
        titleRes = R.string.settings2_page_appearance_player_title,
        subtitleRes = R.string.settings2_page_appearance_player_subtitle,
        icon = Icons.Rounded.MusicNote,
        parent = APPEARANCE,
    ),
    APPEARANCE_NAVBAR(
        id = "appearance_navbar",
        titleRes = R.string.settings2_page_appearance_navbar_title,
        subtitleRes = R.string.settings2_page_appearance_navbar_subtitle,
        icon = Icons.Rounded.Tune,
        parent = APPEARANCE,
    ),
    APPEARANCE_SCREENSAVER(
        id = "appearance_screensaver",
        titleRes = R.string.settings2_page_appearance_screensaver_title,
        subtitleRes = R.string.settings2_page_appearance_screensaver_subtitle,
        icon = Icons.Rounded.Bedtime,
        parent = APPEARANCE,
    ),
    LYRICS(
        id = "lyrics",
        titleRes = R.string.settings2_page_lyrics_title,
        subtitleRes = R.string.settings2_page_lyrics_subtitle,
        iconRes = R.drawable.rounded_lyrics_24,
    ),
    CONTROLS(
        id = "controls",
        titleRes = R.string.settings2_page_controls_title,
        subtitleRes = R.string.settings2_page_controls_subtitle,
        iconRes = R.drawable.rounded_touch_app_24,
    ),
    SERVICES(
        id = "services",
        titleRes = R.string.settings2_page_services_title,
        subtitleRes = R.string.settings2_page_services_subtitle,
        icon = Icons.Rounded.AccountCircle,
    ),
    DATA(
        id = "data",
        titleRes = R.string.settings2_page_data_title,
        subtitleRes = R.string.settings2_page_data_subtitle,
        iconRes = R.drawable.rounded_upload_file_24,
    ),
    AI(
        id = "ai",
        titleRes = R.string.settings2_page_ai_title,
        subtitleRes = R.string.settings2_page_ai_subtitle,
        iconRes = R.drawable.gemini_ai,
    ),
    EXPERIMENTAL(
        id = "experimental",
        titleRes = R.string.settings2_page_experimental_title,
        subtitleRes = R.string.settings2_page_experimental_subtitle,
        icon = Icons.Rounded.Science,
    ),
    ABOUT(
        id = "about",
        titleRes = R.string.settings2_page_about_title,
        subtitleRes = R.string.settings2_page_about_subtitle,
        icon = Icons.Rounded.Info,
    );

    companion object {
        /** The eight group rows of the Settings home, in order. */
        val homeGroups: List<SettingsPage> =
            listOf(LIBRARY, PLAYBACK, AUDIO, APPEARANCE, LYRICS, CONTROLS, SERVICES, DATA)

        /** The "More" footer rows of the Settings home, in order. */
        val homeFooter: List<SettingsPage> = listOf(AI, EXPERIMENTAL, ABOUT)

        fun fromId(id: String?): SettingsPage? = entries.firstOrNull { it.id == id }

        /**
         * Maps an old `settings_category/{categoryId}` id to its new page. Returns null for
         * ids that are no longer pages: `equalizer` and `device_capabilities` are their own
         * screens (see [SettingsNav.legacyCategoryFallbackRoute]), and unknown ids.
         */
        fun fromLegacyCategoryId(id: String?): SettingsPage? = when (id) {
            "library" -> LIBRARY
            "appearance" -> APPEARANCE
            "playback" -> PLAYBACK
            "behavior" -> CONTROLS
            "ai" -> AI
            "backup_restore" -> DATA
            "developer" -> EXPERIMENTAL
            "about" -> ABOUT
            else -> null
        }
    }
}

/**
 * Row ids that more than one file refers to (the home screen, deep links and the seeded search
 * entries). The page that owns the row MUST tag it with exactly this id:
 * `SettingsRow(ctx, SettingsRowIds.CROSSFADE) { … }`.
 *
 * Other row ids are private to their page file. Convention: lower-case letters, digits and
 * underscores only (they travel in the route), unique within the page, the preference key
 * when the row has one.
 */
object SettingsRowIds {
    /** appearance: the Theme (light / dark / follow system) row. */
    const val THEME = "app_theme_mode"

    /** library: the Music folders row. */
    const val MUSIC_FOLDERS = "music_folders"

    /** playback: the Crossfade switch. */
    const val CROSSFADE = "is_crossfade_enabled"

    /** audio: the Equalizer row. */
    const val EQUALIZER = "equalizer"

    /** audio: Streaming quality › YouTube Music. */
    const val STREAM_QUALITY_YTMUSIC = "ytmusic_stream_quality"

    /** audio: Streaming quality › JioSaavn. */
    const val STREAM_QUALITY_JIOSAAVN = "jiosaavn_stream_quality"

    /** data: the Automatic backup row. */
    const val AUTO_BACKUP = "auto_backup"
}
