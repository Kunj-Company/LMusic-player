package com.twilighty.lmusic.data.crash

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RedactorTest {

    private fun r(text: String) = Redactor.redact(text)

    @Test
    fun `cookie and authorization headers lose their values`() {
        val out = r("Cookie: SAPISID=abc123; SID=def456\nAuthorization: SAPISIDHASH 999_xyz")
        assertEquals("Cookie: [redacted]\nAuthorization: [redacted]", out)
    }

    @Test
    fun `bearer tokens are removed`() {
        val out = r("sent Bearer ya29.a0AfH6SMBxyz-123 to server")
        assertEquals("sent Bearer [redacted] to server", out)
    }

    @Test
    fun `secret name value pairs are removed`() {
        assertEquals("api_key=[redacted] and password: [redacted]", r("api_key=AIzaSyABC123 and password: hunter2"))
        assertEquals("""{"token":"[redacted]"}""", r("""{"token":"abc123"}"""))
        assertEquals("SAPISID=[redacted]; __Secure-3PSID=[redacted]", r("SAPISID=abc; __Secure-3PSID=def"))
    }

    @Test
    fun `signed stream urls keep only host and path`() {
        assertEquals(
            "https://rr3---sn-abc.googlevideo.com/videoplayback",
            r("https://rr3---sn-abc.googlevideo.com/videoplayback?expire=1&sig=XYZ&ip=1.2.3.4"),
        )
        assertEquals(
            "https://aac.saavncdn.com/123/abc_320.mp4",
            r("https://aac.saavncdn.com/123/abc_320.mp4?Expires=1&Signature=abc#frag"),
        )
    }

    @Test
    fun `user info in urls is removed`() {
        assertEquals("https://example.com/path", r("https://user:pass@example.com/path?q=1"))
    }

    @Test
    fun `loopback proxy urls are kept`() {
        assertEquals("http://127.0.0.1:41234/ytmusic/abc", r("http://127.0.0.1:41234/ytmusic/abc"))
    }

    @Test
    fun `emails and ip addresses are removed`() {
        assertEquals("mail [email] from [ip] and [ip].", r("mail jane.doe@example.com from 192.168.1.20 and fe80::1ff:fe23:4567:890a."))
    }

    @Test
    fun `storage paths keep only the file name`() {
        assertEquals("…/song.mp3", r("/storage/emulated/0/Music/My Album/song.mp3"))
        assertEquals("Failed to open …/song.mp3: ENOENT", r("Failed to open /storage/emulated/0/Music/song.mp3: ENOENT"))
        assertEquals("…/a.flac", r("/sdcard/Download/a.flac"))
    }

    @Test
    fun `content and file uris are shortened`() {
        assertEquals("content://media/…", r("content://media/external/audio/media/42"))
        assertEquals("file://…/a.flac", r("file:///storage/emulated/0/Download/a.flac"))
    }

    @Test
    fun `stack traces and timestamps are left alone`() {
        val trace = "12:34:56.789 E/Player: boom\n\tat com.twilighty.lmusic.data.Foo.bar(Foo.kt:12)\nCaused by: java.io.IOException: closed"
        assertEquals(trace, r(trace))
    }

    @Test
    fun `nothing secret survives in a mixed log`() {
        val log = """
            I/Net: GET https://music.youtube.com/youtubei/v1/player?key=AIzaSECRET&prettyPrint=false
            W/Auth: cookie=LOGIN_INFO=topsecret
            E/Saavn: 403 for https://aac.saavncdn.com/1/x_160.mp4?Expires=99&Signature=sigsecret
            I/Me: user someone@gmail.com at 10.0.0.7 path /storage/emulated/0/Private Folder/file.m4a
        """.trimIndent()
        val out = r(log)
        listOf("AIzaSECRET", "topsecret", "sigsecret", "someone@gmail.com", "10.0.0.7", "Private Folder").forEach {
            assertFalse(out.contains(it), "leaked $it in:\n$out")
        }
        assertTrue(out.contains("https://music.youtube.com/youtubei/v1/player"))
        assertTrue(out.contains("file.m4a"))
    }

    @Test
    fun `null and empty give empty`() {
        assertEquals("", Redactor.redact(null))
        assertEquals("", Redactor.redact(""))
    }

    @Test
    fun `scheme only`() {
        assertEquals("ytmusic", Redactor.schemeOnly("ytmusic://track/abc"))
        assertEquals("none", Redactor.schemeOnly(null))
        assertEquals("none", Redactor.schemeOnly("/storage/emulated/0/a.mp3"))
    }
}
