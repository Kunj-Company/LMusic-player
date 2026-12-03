package com.twilighty.lmusic.presentation.navigation

import androidx.compose.runtime.Immutable


@Immutable
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object Settings : Screen("settings")
    object Accounts : Screen("settings_accounts")
    object SettingsCategory : Screen("settings_category/{categoryId}") {
        fun createRoute(categoryId: String) = "settings_category/$categoryId"
    }
    /**
     * A page of the redesigned Settings (presentation/settings). `pageId` is a
     * `SettingsPage.id`; `rowId` optionally names the row to scroll to and highlight.
     * Build routes with `SettingsNav.pageRoute(...)` / `NavController.openSettingsPage(...)`.
     */
    object SettingsPage : Screen("settings_page/{pageId}?highlight={rowId}") {
        fun createRoute(pageId: String, highlightRowId: String? = null) =
            if (highlightRowId.isNullOrBlank()) "settings_page/$pageId"
            else "settings_page/$pageId?highlight=$highlightRowId"
    }
    object PaletteStyle : Screen("palette_style_settings")
    object Experimental : Screen("experimental_settings")
    object SmartFeatures : Screen("smart_features_settings")
    object NavBarCrRad : Screen("nav_bar_corner_radius")
    object PlaylistDetail : Screen("playlist_detail/{playlistId}") {
        fun createRoute(playlistId: String) = "playlist_detail/$playlistId"
    }

    object  DailyMixScreen : Screen("daily_mix")
    object RecentlyPlayed : Screen("recently_played")
    object Stats : Screen("stats")
    object GenreDetail : Screen("genre_detail/{genreId}") { // New screen
        fun createRoute(genreId: String) = "genre_detail/$genreId"
    }
    object DJSpace : Screen("dj_space")
    // La ruta base es "album_detail". La ruta completa con el argumento se define en AppNavigation.
    object AlbumDetail : Screen("album_detail/{albumId}") {
        // Función de ayuda para construir la ruta de navegación con el ID del álbum.
        fun createRoute(albumId: Long) = "album_detail/$albumId"
    }

    object ArtistDetail : Screen("artist_detail/{artistId}") {
        fun createRoute(artistId: Long) = "artist_detail/$artistId"
    }

    object EditTransition : Screen("edit_transition?playlistId={playlistId}") {
        fun createRoute(playlistId: String?) =
            if (playlistId != null) "edit_transition?playlistId=$playlistId" else "edit_transition"
    }

    object About : Screen("about")
    object EasterEgg : Screen("easter_egg")

    object ArtistSettings : Screen("artist_settings")
    object DelimiterConfig : Screen("delimiter_config")
    object WordDelimiterConfig : Screen("word_delimiter_config")
    object Equalizer : Screen("equalizer")
    object DeviceCapabilities : Screen("device_capabilities")
    object NeteaseDashboard : Screen("netease_dashboard")
    object QqMusicDashboard : Screen("qqmusic_dashboard")
    object NavidromeDashboard : Screen("navidrome_dashboard")
    object JellyfinDashboard : Screen("jellyfin_dashboard")
    object YouTubeMusicDashboard : Screen("ytmusic_dashboard")
    object JioSaavnDashboard : Screen("jiosaavn_dashboard")
    object LibraryHealth : Screen("library_health")
    object CoverStudio : Screen("cover_studio?mode={mode}") {
        fun createRoute(batch: Boolean = false) = if (batch) "cover_studio?mode=batch" else "cover_studio"
    }
    object Lofi : Screen("lofi")
    object Focus : Screen("focus")
    object Sleep : Screen("sleep")
    object Recap : Screen("recap/{period}") {
        fun createRoute(period: String) = "recap/$period"
    }
    object Party : Screen("party")
    object Garden : Screen("garden")
    object TasteMatch : Screen("taste_match")
    object ReportProblem : Screen("report_problem")

}
