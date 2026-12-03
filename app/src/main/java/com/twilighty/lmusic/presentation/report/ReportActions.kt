package com.twilighty.lmusic.presentation.report

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.crash.IssueReport

/**
 * Opens the prefilled GitHub issue. When the link could not hold everything, the full report is
 * copied to the clipboard first and the person is told to paste it.
 */
fun openGitHubIssue(context: Context, report: IssueReport) {
    if (report.trimmed) {
        copyToClipboard(context, report.fullText)
        toast(context, R.string.report_copied_trimmed, long = true)
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(report.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        toast(context, R.string.report_no_browser)
    } catch (_: Throwable) {
    }
}

/** Copies the full (redacted) report. */
fun copyReport(context: Context, report: IssueReport) {
    if (copyToClipboard(context, report.fullText)) toast(context, R.string.report_copied)
}

/** Shares the full (redacted) report as plain text. */
fun shareReport(context: Context, report: IssueReport) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.report_share_subject))
            putExtra(Intent.EXTRA_TEXT, report.fullText)
        }
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.report_share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun copyToClipboard(context: Context, text: String): Boolean = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.report_share_subject), text))
}.isSuccess

private fun toast(context: Context, res: Int, long: Boolean = false) {
    runCatching { Toast.makeText(context, res, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() }
}
