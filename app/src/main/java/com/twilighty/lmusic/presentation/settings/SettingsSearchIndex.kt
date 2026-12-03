package com.twilighty.lmusic.presentation.settings

import android.content.Context
import com.twilighty.lmusic.presentation.settings.pages.aboutSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.aiSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.appearanceNavBarSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.appearancePlayerSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.appearanceScreensaverSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.appearanceSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.audioSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.controlsSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.dataSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.experimentalSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.librarySearchEntries
import com.twilighty.lmusic.presentation.settings.pages.lyricsSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.playbackSearchEntries
import com.twilighty.lmusic.presentation.settings.pages.servicesSearchEntries

/**
 * One entry per page, so every page can be found by its name and by what it holds even before
 * its rows are indexed. `rowId` is empty: the result opens the page without highlighting a row.
 *
 * Titles repeat the English page titles of strings_settings_v2.xml (the index is plain Kotlin).
 * Row-level matches from the page files rank above these, because these mostly match through
 * keywords.
 */
internal val settingsPageSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.LIBRARY.id, title = "Library",
        keywords = listOf(
            "music management", "music folders", "excluded subfolders", "scan", "rescan",
            "refresh library", "rebuild database", "artists", "library health",
            "minimum song duration", "minimum tracks per album",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.PLAYBACK.id, title = "Playback",
        keywords = listOf(
            "crossfade", "transitions", "shuffle", "smart shuffle", "queue history",
            "background play", "keep playing", "battery optimization", "headphones", "cast",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.AUDIO.id, title = "Sound",
        keywords = listOf(
            "audio", "equalizer", "eq", "volume levelling", "volume normalization", "replaygain",
            "streaming quality", "download quality", "bitrate", "kbps", "hi-fi", "hifi",
            "device capabilities", "device audio info",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.APPEARANCE.id, title = "Appearance",
        keywords = listOf(
            "theme", "dark mode", "light", "colours", "colors", "material you", "language",
            "home", "collage", "default tab", "start on", "library tabs", "smooth corners",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.APPEARANCE_PLAYER.id, title = "Now playing",
        keywords = listOf(
            "player", "player theme", "player colours", "palette style", "carousel",
            "living artwork", "file info", "codec", "album art resolution",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.APPEARANCE_NAVBAR.id, title = "Navigation bar",
        keywords = listOf(
            "navbar", "nav bar", "bottom bar", "compact mode", "corner radius", "liquid glass",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.APPEARANCE_SCREENSAVER.id, title = "Screensaver",
        keywords = listOf("clock", "weather", "burn-in", "charging", "screen saver", "daydream"),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.LYRICS.id, title = "Lyrics",
        keywords = listOf(
            "synced lyrics", "lrc", "lrclib", "lyrics source", "immersive lyrics",
            "animated lyrics", "blur", "reset imported lyrics",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.CONTROLS.id, title = "Gestures and haptics",
        keywords = listOf(
            "behavior", "behaviour", "shake", "flip", "face down", "double tap", "swipe",
            "back gesture", "vibration", "haptic feedback", "seek ticks",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.SERVICES.id, title = "Accounts and services",
        keywords = listOf(
            "accounts", "sign in", "login", "youtube music", "jiosaavn", "telegram", "netease",
            "qq music", "navidrome", "subsonic", "jellyfin", "search suggestions",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.DATA.id, title = "Backup and storage",
        keywords = listOf(
            "backup", "back up", "restore", "export", "import", "automatic backup", "cache",
            "album art cache", "storage",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.AI.id, title = "AI features (beta)",
        keywords = listOf(
            "ai integration", "gemini", "openai", "api key", "model", "system prompt", "tokens",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.EXPERIMENTAL.id, title = "Experimental",
        keywords = listOf(
            "developer options", "smart features", "daily mix", "rebuild stats",
            "album colours", "palette", "debug", "test crash",
        ),
    ),
    SettingsSearchEntry(
        rowId = "", pageId = SettingsPage.ABOUT.id, title = "About and updates",
        keywords = listOf(
            "version", "check for updates", "update", "crash report", "permissions",
            "notifications", "licence", "license", "credits",
        ),
    ),
)

/**
 * Every search entry: the page entries above, then each page file's `…SearchEntries` list.
 * Paths are not filled in yet; see [buildSettingsSearchIndex].
 */
fun allSettingsSearchEntries(): List<SettingsSearchEntry> =
    settingsPageSearchEntries +
        librarySearchEntries +
        playbackSearchEntries +
        audioSearchEntries +
        appearanceSearchEntries +
        appearancePlayerSearchEntries +
        appearanceNavBarSearchEntries +
        appearanceScreensaverSearchEntries +
        lyricsSearchEntries +
        controlsSearchEntries +
        servicesSearchEntries +
        dataSearchEntries +
        aiSearchEntries +
        experimentalSearchEntries +
        aboutSearchEntries

/**
 * Page id → where the page is, in words: "Playback", or "Appearance › Now playing" for a
 * sub-page. Built from the page titles the user sees.
 */
fun settingsPagePaths(context: Context): Map<String, String> =
    SettingsPage.entries.associate { page ->
        val own = context.getString(page.titleRes)
        val parent = page.parent
        page.id to if (parent != null) {
            context.getString(parent.titleRes) + SettingsSearch.PATH_SEPARATOR + own
        } else {
            own
        }
    }

/**
 * The ready-to-search list, with paths. A page entry (empty row id) gets the path of where the
 * page is reached from: "Settings" for top-level pages, the parent's title for sub-pages.
 */
fun buildSettingsSearchIndex(context: Context, settingsTitle: String): List<SettingsSearchEntry> {
    val pagePaths = settingsPagePaths(context)
    val entries = allSettingsSearchEntries().map { entry ->
        if (entry.rowId.isEmpty() && entry.path.isEmpty() && entry.section == null) {
            val parent = SettingsPage.fromId(entry.pageId)?.parent
            entry.copy(path = parent?.let { context.getString(it.titleRes) } ?: settingsTitle)
        } else {
            entry
        }
    }
    return SettingsSearch.withPaths(entries, pagePaths)
}
