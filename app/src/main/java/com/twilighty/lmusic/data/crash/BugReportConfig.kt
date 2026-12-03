package com.twilighty.lmusic.data.crash

/**
 * The one place that names LMusic's GitHub repository. Issue links, the update check and the
 * About screen all read from here, so a repository move only changes these two constants.
 */
object BugReportConfig {
    const val OWNER = "Kunj-Company"
    const val REPO = "LMusic-player"

    const val REPO_URL = "https://github.com/$OWNER/$REPO"
    const val ISSUES_URL = "$REPO_URL/issues"
    const val NEW_ISSUE_URL = "$ISSUES_URL/new"
    const val RELEASES_URL = "$REPO_URL/releases"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    /** `.github/ISSUE_TEMPLATE/bug.yml`. Its field ids are mapped in [IssueReport]. */
    const val BUG_TEMPLATE = "bug.yml"
    const val BUG_LABEL = "bug"

    /** GitHub (and some browsers) reject much longer "new issue" URLs. */
    const val MAX_URL_LENGTH = 7000
}
