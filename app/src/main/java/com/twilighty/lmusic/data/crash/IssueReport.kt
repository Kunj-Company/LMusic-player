package com.twilighty.lmusic.data.crash

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Song source" options of `.github/ISSUE_TEMPLATE/bug.yml`; [label] must match the form exactly. */
enum class ReportSource(val label: String) {
    LOCAL("Local file"),
    YOUTUBE_MUSIC("YouTube Music"),
    JIOSAAVN("JioSaavn"),
    NOT_PLAYBACK("Not related to playback"),
}

/** "Where" options of `bug.yml`; [label] must match the form exactly. */
enum class ReportPlatform(val label: String) {
    PHONE("Phone"),
    WATCH("Watch"),
    HANDOFF("Handoff between phone and watch"),
}

/** What the person typed and chose, plus what the app attaches. Nothing here is redacted yet. */
data class IssueReportInput(
    val description: String = "",
    val steps: String = "",
    val expected: String = "",
    val source: ReportSource? = null,
    val platform: ReportPlatform? = ReportPlatform.PHONE,
    /** Always sent: the form requires it and it holds nothing personal. */
    val appVersion: String = "",
    /** Null when diagnostics are switched off. */
    val device: String? = null,
    /** [Diagnostics.toText], or null when switched off. */
    val diagnostics: String? = null,
    val crash: CrashReport? = null,
    val problems: List<ProblemEntry> = emptyList(),
    /** [RecentLogBuffer] dump, or null when switched off. */
    val logTail: String? = null,
    val safeMode: Boolean = false,
)

/**
 * A GitHub issue for the bug form: the prefilled "new issue" [url] (kept under
 * [BugReportConfig.MAX_URL_LENGTH]) and the complete [fullText] for the clipboard / share sheet.
 * Every field is redacted with [Redactor].
 */
data class IssueReport(
    val title: String,
    /** bug.yml field id → value, as put in the URL (possibly trimmed). */
    val fields: Map<String, String>,
    val url: String,
    /** Everything, untrimmed, as Markdown. */
    val fullText: String,
    /** True when the URL holds less than [fullText]: copy [fullText] to the clipboard first. */
    val trimmed: Boolean,
) {
    companion object {
        const val FIELD_WHAT = "what"
        const val FIELD_STEPS = "steps"
        const val FIELD_EXPECTED = "expected"
        const val FIELD_SOURCE = "source"
        const val FIELD_PLATFORM = "platform"
        const val FIELD_VERSION = "version"
        const val FIELD_DEVICE = "device"
        const val FIELD_DIAGNOSTICS = "diagnostics"
        const val FIELD_LOGS = "logs"

        const val TRIMMED_NOTE = "Full report copied to clipboard — paste it below."
        private const val TITLE_PREFIX = "[Bug] "
        private const val MAX_TITLE = 100
        private const val KEEP_TRACE_LINES = 8

        fun build(
            input: IssueReportInput,
            maxUrlLength: Int = BugReportConfig.MAX_URL_LENGTH,
            baseUrl: String = BugReportConfig.NEW_ISSUE_URL,
        ): IssueReport {
            val title = titleFor(input)
            val what = Redactor.redact(input.description.trim()).ifBlank { defaultWhat(input) }
            val steps = Redactor.redact(input.steps.trim())
            val expected = Redactor.redact(input.expected.trim())
            val diagnostics = input.diagnostics?.let { Redactor.redact(it).trim() }.orEmpty()
            val traceLines = input.crash?.let { Redactor.redact(it.stackTrace).lines() }.orEmpty()
            val problemLines = input.problems.map { problemLine(it) }
            val logLines = input.logTail?.let { Redactor.redact(it).trimEnd().lines().filter { l -> l.isNotBlank() } }.orEmpty()
            val crashHeader = input.crash?.let { crashHeader(it) }

            val fullText = fullText(
                title, what, steps, expected, input, diagnostics, crashHeader, traceLines, problemLines, logLines,
            )

            // Trim in this order until the URL fits: log tail (oldest first), problems, the
            // stack trace (its head is kept), diagnostics, then the person's own text.
            var logs = logLines
            var problems = problemLines
            var trace = traceLines
            var diag = diagnostics
            var whatText = what
            var stepsText = steps
            var trimmed = false

            fun fieldsNow(): LinkedHashMap<String, String> {
                val logsField = logsField(trimmed, crashHeader, trace, traceLines.size, problems, problemLines.size, logs)
                return linkedMapOf<String, String>().apply {
                    put(FIELD_WHAT, whatText)
                    if (stepsText.isNotBlank()) put(FIELD_STEPS, stepsText)
                    if (expected.isNotBlank()) put(FIELD_EXPECTED, expected)
                    input.source?.let { put(FIELD_SOURCE, it.label) }
                    input.platform?.let { put(FIELD_PLATFORM, it.label) }
                    if (input.appVersion.isNotBlank()) put(FIELD_VERSION, Redactor.redact(input.appVersion))
                    input.device?.takeIf { it.isNotBlank() }?.let { put(FIELD_DEVICE, Redactor.redact(it)) }
                    if (diag.isNotBlank()) put(FIELD_DIAGNOSTICS, diag)
                    if (logsField.isNotBlank()) put(FIELD_LOGS, logsField)
                }
            }

            var fields = fieldsNow()
            var url = buildUrl(baseUrl, title, fields)
            var guard = 0
            while (url.length > maxUrlLength && guard++ < 500) {
                trimmed = true
                when {
                    logs.isNotEmpty() -> logs = logs.drop(maxOf(1, logs.size / 4))
                    problems.isNotEmpty() -> problems = problems.dropLast(maxOf(1, problems.size / 4))
                    trace.size > KEEP_TRACE_LINES -> trace = trace.take(maxOf(KEEP_TRACE_LINES, trace.size * 3 / 4))
                    diag.length > 200 -> diag = diag.take(diag.length * 3 / 4).substringBeforeLast('\n')
                    trace.isNotEmpty() -> trace = trace.dropLast(1)
                    diag.isNotEmpty() -> diag = ""
                    stepsText.length > 200 -> stepsText = cut(stepsText)
                    whatText.length > 200 -> whatText = cut(whatText)
                    stepsText.isNotEmpty() -> stepsText = ""
                    else -> whatText = whatText.take(maxOf(0, whatText.length - 50))
                }
                fields = fieldsNow()
                url = buildUrl(baseUrl, title, fields)
            }
            return IssueReport(title = title, fields = fields, url = url, fullText = fullText, trimmed = trimmed)
        }

        /** `?template=bug.yml&labels=bug&title=…&<field>=…`, percent-encoded as UTF-8. */
        fun buildUrl(baseUrl: String, title: String, fields: Map<String, String>): String = buildString {
            append(baseUrl)
            append("?template=").append(encode(BugReportConfig.BUG_TEMPLATE))
            append("&labels=").append(encode(BugReportConfig.BUG_LABEL))
            append("&title=").append(encode(title))
            fields.forEach { (id, value) -> append('&').append(encode(id)).append('=').append(encode(value)) }
        }

        /** Query-string encoding: spaces as %20 (not '+'), everything outside A-Z a-z 0-9 - _ . * escaped. */
        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        private fun titleFor(input: IssueReportInput): String {
            val typed = Redactor.redact(input.description.trim().lineSequence().firstOrNull().orEmpty()).trim()
            val core = when {
                typed.isNotBlank() -> typed
                input.crash != null -> "Crash: ${input.crash.exceptionShortType}" +
                    (if (input.crash.message.isNotBlank()) ": ${Redactor.redact(input.crash.message)}" else "")
                input.safeMode -> "Repeated crashes on start (safe mode)"
                else -> "Problem report"
            }
            val text = if (core.length > MAX_TITLE) core.take(MAX_TITLE - 1).trimEnd() + "…" else core
            return TITLE_PREFIX + text
        }

        private fun defaultWhat(input: IssueReportInput): String = when {
            input.crash != null -> "LMusic closed unexpectedly (${input.crash.exceptionShortType})."
            input.safeMode -> "LMusic crashed repeatedly on start and turned on safe mode."
            else -> ""
        }

        private fun crashHeader(crash: CrashReport): String = buildString {
            append("Crash")
            val details = listOf(crash.time, crash.thread.takeIf { it.isNotBlank() }?.let { "thread $it" }, crash.appVersion.takeIf { it.isNotBlank() }?.let { "LMusic $it" })
                .filter { !it.isNullOrBlank() }
            if (details.isNotEmpty()) append(" (").append(details.joinToString(", ")).append(')')
            append(':')
        }.let(Redactor::redact)

        private fun problemLine(p: ProblemEntry): String {
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            return buildString {
                append("- ").append(p.summaryLine())
                append(" [last ").append(format.format(Date(p.lastSeen)))
                if (p.appVersion.isNotBlank()) append(", ").append(p.appVersion)
                append(']')
                if (p.extra.isNotEmpty()) append(" {").append(p.extra.entries.joinToString(", ") { "${it.key}=${it.value}" }).append('}')
                p.frames.firstOrNull()?.let { append("\n    at ").append(it) }
            }.let(Redactor::redact)
        }

        private fun logsField(
            trimmed: Boolean,
            crashHeader: String?,
            trace: List<String>,
            fullTraceSize: Int,
            problems: List<String>,
            fullProblemCount: Int,
            logs: List<String>,
        ): String = buildString {
            if (trimmed) append(TRIMMED_NOTE).append("\n\n")
            if (crashHeader != null && trace.isNotEmpty()) {
                append(crashHeader).append('\n')
                trace.forEach { append(it).append('\n') }
                if (trace.size < fullTraceSize) append("…(trace trimmed)\n")
                append('\n')
            }
            if (problems.isNotEmpty()) {
                append("Recent problems:\n")
                problems.forEach { append(it).append('\n') }
                if (problems.size < fullProblemCount) append("…(${fullProblemCount - problems.size} more)\n")
                append('\n')
            }
            if (logs.isNotEmpty()) {
                append("Recent log:\n")
                logs.forEach { append(it).append('\n') }
            }
        }.trimEnd().let(::noFences)

        private fun fullText(
            title: String,
            what: String,
            steps: String,
            expected: String,
            input: IssueReportInput,
            diagnostics: String,
            crashHeader: String?,
            trace: List<String>,
            problems: List<String>,
            logs: List<String>,
        ): String = buildString {
            append("## ").append(title).append("\n\n")
            append("### What happened\n").append(what.ifBlank { "_(not filled in)_" }).append("\n\n")
            if (steps.isNotBlank()) append("### Steps to reproduce\n").append(steps).append("\n\n")
            if (expected.isNotBlank()) append("### What should happen\n").append(expected).append("\n\n")
            input.source?.let { append("**Song source:** ").append(it.label).append('\n') }
            input.platform?.let { append("**Where:** ").append(it.label).append('\n') }
            if (input.appVersion.isNotBlank()) append("**LMusic version:** ").append(Redactor.redact(input.appVersion)).append('\n')
            input.device?.takeIf { it.isNotBlank() }?.let { append("**Device:** ").append(Redactor.redact(it)).append('\n') }
            append('\n')
            if (diagnostics.isNotBlank()) codeBlock("Diagnostics", diagnostics)
            if (crashHeader != null && trace.isNotEmpty()) codeBlock(crashHeader.removeSuffix(":"), trace.joinToString("\n"))
            if (problems.isNotEmpty()) codeBlock("Recent problems", problems.joinToString("\n"))
            if (logs.isNotEmpty()) codeBlock("Recent log", logs.joinToString("\n"))
        }.trimEnd() + "\n"

        private fun StringBuilder.codeBlock(heading: String, body: String) {
            append("### ").append(heading).append("\n```\n").append(noFences(body)).append("\n```\n\n")
        }

        /** A ``` inside a code block would end it early. */
        private fun noFences(text: String): String = text.replace("```", "'''")

        private fun cut(text: String): String = text.take(text.length * 3 / 4).trimEnd() + "…"
    }
}
