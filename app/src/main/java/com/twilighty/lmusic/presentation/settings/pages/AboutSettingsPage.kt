package com.twilighty.lmusic.presentation.settings.pages

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Security
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.crash.LastCrashReportSetting
import com.twilighty.lmusic.presentation.navigation.Screen
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import com.twilighty.lmusic.presentation.settings.SettingsValueRow
import com.twilighty.lmusic.presentation.settings.settingsRow
import com.twilighty.lmusic.presentation.update.UpdateSettings

// Owner: page agent B4. Page: SettingsPage.ABOUT.
// About and updates: updates, last crash report, About LMusic, app permissions.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.

private const val PAGE_ID = "about"

/** The whole UpdateSettings block: check weekly, check now, skip this version. */
private const val ROW_UPDATES = "updates"
private const val ROW_REPORT = "report_problem"
private const val ROW_LAST_CRASH = "last_crash_report"
private const val ROW_ABOUT_LMUSIC = "about_lmusic"
private const val ROW_PERMISSIONS = "app_permissions"

private const val SECTION_UPDATES = "Updates"
private const val SECTION_APP = "App"

/**
 * Search entries for this page. The three update rows come from one reused composable, so they
 * share one row id.
 */
val aboutSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_UPDATES, pageId = PAGE_ID, title = "Check for updates",
        keywords = listOf(
            "update", "updates", "weekly", "new version", "automatic update check", "release",
        ),
        section = SECTION_UPDATES,
    ),
    SettingsSearchEntry(
        rowId = ROW_UPDATES, pageId = PAGE_ID, title = "Check now",
        keywords = listOf(
            "check for updates now", "update", "latest version", "installed version",
            "last checked",
        ),
        section = SECTION_UPDATES,
    ),
    SettingsSearchEntry(
        rowId = ROW_UPDATES, pageId = PAGE_ID, title = "Skip this version",
        keywords = listOf("skip update", "stop reminders", "ignore update", "update reminder"),
        section = SECTION_UPDATES,
    ),
    SettingsSearchEntry(
        rowId = ROW_REPORT, pageId = PAGE_ID, title = "Report a problem",
        keywords = listOf(
            "report", "bug", "bug report", "issue", "github", "feedback", "problem", "crash",
            "error", "not working", "help",
        ),
        section = SECTION_APP,
    ),
    SettingsSearchEntry(
        rowId = ROW_LAST_CRASH, pageId = PAGE_ID, title = "Last crash report",
        keywords = listOf("crash", "bug report", "error", "report a problem", "share crash", "log"),
        section = SECTION_APP,
    ),
    SettingsSearchEntry(
        rowId = ROW_ABOUT_LMUSIC, pageId = PAGE_ID, title = "About LMusic",
        keywords = listOf(
            "application", "app version", "version", "credits", "licence", "license", "author",
            "github", "open source",
        ),
        section = SECTION_APP,
    ),
    SettingsSearchEntry(
        rowId = ROW_PERMISSIONS, pageId = PAGE_ID, title = "App permissions",
        keywords = listOf(
            "permissions", "notifications", "music access", "media access", "storage access",
            "alarms", "app info", "system settings",
        ),
        section = SECTION_APP,
    ),
)

@Composable
fun AboutSettingsPage(ctx: SettingsPageContext) {
    val context = LocalContext.current

    SettingsGroup(title = stringResource(R.string.settings2_about_updates)) {
        // Check weekly, check now and (when an update is known) skip this version.
        SettingsRow(ctx, ROW_UPDATES) {
            UpdateSettings()
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_about_app)) {
        SettingsRow(ctx, ROW_REPORT) {
            SettingsValueRow(
                title = stringResource(R.string.report_settings_row),
                value = null,
                subtitle = stringResource(R.string.report_settings_row_desc),
                leadingIcon = { SettingsLeadingIcon(Icons.Outlined.BugReport) },
                onClick = { ctx.openRoute(Screen.ReportProblem.route) },
            )
        }
        // Shown only when a crash report is saved (view / share / clear).
        SettingsRow(ctx, ROW_LAST_CRASH) {
            LastCrashReportSetting()
        }
        SettingsValueRow(
            title = stringResource(R.string.settings2_about_lmusic),
            value = null,
            subtitle = stringResource(R.string.settings2_about_lmusic_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Info) },
            onClick = { ctx.openRoute(Screen.About.route) },
            modifier = Modifier.settingsRow(ctx, ROW_ABOUT_LMUSIC),
        )
        SettingsValueRow(
            title = stringResource(R.string.settings2_about_permissions),
            value = null,
            subtitle = stringResource(R.string.settings2_about_permissions_desc),
            leadingIcon = { SettingsLeadingIcon(Icons.Outlined.Security) },
            onClick = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier.settingsRow(ctx, ROW_PERMISSIONS),
        )
    }
}
