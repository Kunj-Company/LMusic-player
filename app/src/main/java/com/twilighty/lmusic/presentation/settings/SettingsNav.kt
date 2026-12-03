package com.twilighty.lmusic.presentation.settings

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.twilighty.lmusic.presentation.navigation.Screen

/**
 * Routes of the redesigned Settings.
 *
 * - `settings` ([Screen.Settings]) is the home.
 * - `settings_page/{pageId}?highlight={rowId}` ([Screen.SettingsPage]) is every page.
 * - `settings_category/{categoryId}` ([Screen.SettingsCategory]) is the old route. It is kept so
 *   old callers and deep links still work: AppNavigation shows the mapped page in place
 *   ([SettingsPage.fromLegacyCategoryId]) or forwards to [legacyCategoryFallbackRoute].
 */
object SettingsNav {
    const val ARG_PAGE_ID = "pageId"
    const val ARG_HIGHLIGHT_ROW_ID = "rowId"

    /** The route pattern registered in the NavHost. */
    val PAGE_ROUTE: String = Screen.SettingsPage.route

    fun pageRoute(page: SettingsPage, highlightRowId: String? = null): String =
        Screen.SettingsPage.createRoute(page.id, highlightRowId)

    fun pageRoute(pageId: String, highlightRowId: String? = null): String =
        Screen.SettingsPage.createRoute(pageId, highlightRowId)

    /**
     * Where an old category id goes when it has no page of its own
     * ([SettingsPage.fromLegacyCategoryId] returned null).
     */
    fun legacyCategoryFallbackRoute(categoryId: String?): String = when (categoryId) {
        "equalizer" -> Screen.Equalizer.route
        "device_capabilities" -> Screen.DeviceCapabilities.route
        else -> Screen.Settings.route
    }
}

/**
 * Opens a settings page, optionally scrolling to and highlighting one row.
 *
 * Unlike `navigateSafely` this does NOT use `launchSingleTop`: every page shares one
 * destination, so single-top would replace the page under the user (Appearance → Now playing
 * would lose Appearance from the back stack). A second tap is ignored instead, because the
 * page being opened is already the current entry.
 *
 * @return false when nothing was opened (a transition is running, or the page is already open).
 */
fun NavController.openSettingsPage(page: SettingsPage, highlightRowId: String? = null): Boolean {
    val current = currentBackStackEntry ?: return false
    val started = runCatching {
        current.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }.getOrDefault(false)
    if (!started) return false
    val alreadyOpen = current.destination.route == SettingsNav.PAGE_ROUTE &&
        current.arguments?.getString(SettingsNav.ARG_PAGE_ID) == page.id
    if (alreadyOpen) return false
    navigate(SettingsNav.pageRoute(page, highlightRowId))
    return true
}

/** Same as [openSettingsPage] for a page id string; unknown ids are ignored. */
fun NavController.openSettingsPage(pageId: String, highlightRowId: String? = null): Boolean {
    val page = SettingsPage.fromId(pageId) ?: return false
    return openSettingsPage(page, highlightRowId)
}
