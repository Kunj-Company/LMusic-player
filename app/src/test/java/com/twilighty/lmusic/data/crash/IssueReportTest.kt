package com.twilighty.lmusic.data.crash

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.net.URLDecoder

class IssueReportTest {

    private val base = BugReportConfig.NEW_ISSUE_URL

    private fun crash(traceLines: Int = 60): CrashReport {
        val trace = buildString {
            append("java.lang.IllegalStateException: boom\n")
            repeat(traceLines) { i -> append("\tat com.twilighty.lmusic.data.Foo.step$i(Foo.kt:$i)\n") }
        }.trimEnd()
        return CrashReport(
            timestamp = 1L, time = "2026-12-03 10:00:00 +0000", appVersion = "1.4 (14)",
            android = "16 (API 36)", device = "Google Pixel 8", thread = "main",
            stackTrace = trace, recentLog = "", fullText = trace,
        )
    }

    /** Query parameters of [url], decoded. */
    private fun params(url: String): Map<String, String> = url.substringAfter('?').split('&').associate {
        val (k, v) = it.split('=', limit = 2)
        URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
    }

    @Test
    fun `encode uses percent escapes and percent-20 for spaces`() {
        assertEquals("a%20b%26c%3Dd%2F%C3%A9%0A", IssueReport.encode("a b&c=d/é\n"))
    }

    @Test
    fun `fields map to bug form ids`() {
        val report = IssueReport.build(
            IssueReportInput(
                description = "Song stops",
                steps = "1. play",
                source = ReportSource.YOUTUBE_MUSIC,
                platform = ReportPlatform.PHONE,
                appVersion = "1.4 (14)",
                device = "Google Pixel 8, Android 16 (API 36)",
                diagnostics = "LMusic: 1.4 (14) release",
            )
        )
        assertFalse(report.trimmed)
        assertEquals("[Bug] Song stops", report.title)
        assertTrue(report.url.startsWith("$base?template=bug.yml&labels=bug&title=%5BBug%5D%20Song%20stops&"))
        assertTrue(report.url.contains("&source=YouTube%20Music"))
        assertTrue(report.url.contains("&platform=Phone"))
        val p = params(report.url)
        assertEquals("Song stops", p["what"])
        assertEquals("1. play", p["steps"])
        assertEquals("YouTube Music", p["source"])
        assertEquals("Phone", p["platform"])
        assertEquals("1.4 (14)", p["version"])
        assertEquals("Google Pixel 8, Android 16 (API 36)", p["device"])
        assertEquals("LMusic: 1.4 (14) release", p["diagnostics"])
        assertFalse(p.containsKey("logs"))
        assertEquals(report.fields, p - listOf("template", "labels", "title"))
    }

    @Test
    fun `user text is redacted`() {
        val report = IssueReport.build(IssueReportInput(description = "Mail me at jane@example.com", appVersion = "1.4"))
        assertEquals("Mail me at [email]", report.fields[IssueReport.FIELD_WHAT])
        assertFalse(report.url.contains("jane"))
        assertFalse(report.fullText.contains("jane"))
    }

    @Test
    fun `crash fills the title and logs`() {
        val report = IssueReport.build(IssueReportInput(appVersion = "1.4 (14)", crash = crash(traceLines = 5)))
        assertEquals("[Bug] Crash: IllegalStateException: boom", report.title)
        val logs = report.fields.getValue(IssueReport.FIELD_LOGS)
        assertTrue(logs.contains("java.lang.IllegalStateException: boom"))
        assertTrue(report.fields.getValue(IssueReport.FIELD_WHAT).contains("IllegalStateException"))
    }

    @Test
    fun `long reports are trimmed under the limit keeping the trace head`() {
        val log = (0 until 2000).joinToString("\n") { "12:00:00.000 I/Tag: log line $it with some text" }
        val problems = (0 until 30).map {
            ProblemEntry(key = "k$it", area = "Playback", type = "java.io.IOException", message = "failed $it", firstSeen = it.toLong(), lastSeen = it.toLong())
        }
        val report = IssueReport.build(
            IssueReportInput(
                description = "It crashed",
                appVersion = "1.4 (14)",
                diagnostics = "LMusic: 1.4",
                crash = crash(traceLines = 200),
                problems = problems,
                logTail = log,
            )
        )
        assertTrue(report.trimmed)
        assertTrue(report.url.length <= BugReportConfig.MAX_URL_LENGTH, "url length ${report.url.length}")
        val logs = report.fields.getValue(IssueReport.FIELD_LOGS)
        assertTrue(logs.startsWith(IssueReport.TRIMMED_NOTE))
        assertTrue(logs.contains("java.lang.IllegalStateException: boom"))
        assertTrue(logs.contains("Foo.step0("))
        // The full text keeps everything.
        assertTrue(report.fullText.contains("log line 1999"))
        assertTrue(report.fullText.contains("Foo.step199("))
        assertTrue(report.fullText.contains("failed 29"))
        assertEquals("It crashed", report.fields[IssueReport.FIELD_WHAT])
    }

    @Test
    fun `huge descriptions still fit`() {
        val report = IssueReport.build(IssueReportInput(description = "é".repeat(10_000), appVersion = "1.4"))
        assertTrue(report.trimmed)
        assertTrue(report.url.length <= BugReportConfig.MAX_URL_LENGTH)
    }

    @Test
    fun `code fences inside logs cannot break the block`() {
        val report = IssueReport.build(IssueReportInput(description = "x", appVersion = "1", logTail = "a ``` b"))
        assertFalse(report.fields.getValue(IssueReport.FIELD_LOGS).contains("```"))
    }

    @Test
    fun `labels and ids match the bug form`() {
        val form = listOf(File("../.github/ISSUE_TEMPLATE/bug.yml"), File(".github/ISSUE_TEMPLATE/bug.yml")).firstOrNull { it.isFile }
        assumeTrue(form != null, "bug.yml not found from the test working directory")
        val yml = form!!.readText()
        ReportSource.entries.forEach { assertTrue(yml.contains("- ${it.label}\n"), "source ${it.label}") }
        ReportPlatform.entries.forEach { assertTrue(yml.contains("- ${it.label}\n"), "platform ${it.label}") }
        listOf(
            IssueReport.FIELD_WHAT, IssueReport.FIELD_STEPS, IssueReport.FIELD_EXPECTED, IssueReport.FIELD_SOURCE,
            IssueReport.FIELD_PLATFORM, IssueReport.FIELD_VERSION, IssueReport.FIELD_DEVICE,
            IssueReport.FIELD_DIAGNOSTICS, IssueReport.FIELD_LOGS,
        ).forEach { assertTrue(yml.contains("id: $it\n"), "field $it") }
    }
}
