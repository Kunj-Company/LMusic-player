package com.twilighty.lmusic.data.crash

/**
 * Removes secrets and personal data from text before it leaves the device (issue links, copied
 * and shared reports). Pure Kotlin, no Android calls, safe on any thread and never throws.
 *
 * What it removes:
 * - cookie / authorization style headers, Bearer tokens, and `name=value` pairs whose name looks
 *   like a secret (SAPISID, SID, token, key, password, …)
 * - URL query strings and fragments (googlevideo / saavncdn signed URLs keep only host + path),
 *   and user:password@ in URLs
 * - `content://` URIs (scheme + authority only) and `file://` URIs (file name only)
 * - Android storage paths (`/storage/emulated/0/Music/a.mp3` → `…/a.mp3`)
 * - e-mail addresses and IP addresses (loopback kept: the stream proxies run on 127.0.0.1)
 */
object Redactor {
    const val REDACTED = "[redacted]"

    private val SECRET_NAMES = listOf(
        "__Secure-[0-9A-Za-z_-]+", "__Host-[0-9A-Za-z_-]+",
        "SAPISID[0-9A-Za-z_-]*", "APISID", "HSID", "SSID", "SID[A-Z0-9_]*", "LSID", "LOGIN_INFO",
        "SIDCC", "VISITOR_INFO1_LIVE", "VISITOR_PRIVACY_METADATA", "visitorData", "dataSyncId",
        "poToken", "po_token",
        "access_token", "refresh_token", "id_token", "auth_token", "authToken", "token",
        "api[_-]?key", "apikey", "key", "password", "passwd", "pwd", "secret", "client_secret",
        "sessionid", "session_id", "session_token", "jsessionid", "sig", "signature", "lsig",
        "otp", "pin",
    ).joinToString("|")

    private val HEADER = Regex(
        """(?im)\b(cookie|set-cookie|authorization|proxy-authorization|x-goog-authuser|x-goog-visitor-id|x-youtube-identity-token|x-api-key)(\s*[:=]\s*)([^\r\n]*)"""
    )
    private val BEARER = Regex("""(?i)\b(bearer|basic)\s+[A-Za-z0-9._~+/=-]{6,}""")
    private val SECRET_PAIR = Regex(
        """(?<![A-Za-z0-9_-])($SECRET_NAMES)("?\s*[:=]\s*"?)([^\s&;,"'}\]<>]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val CONTENT_URI = Regex("""\bcontent://([^/\s"'<>]+)[^\s"'<>]*""")
    private val FILE_URI = Regex("""\bfile://[^\s"'<>]*""")
    private val WEB_URL = Regex(
        """\b([A-Za-z][A-Za-z0-9+.-]{1,15})://(?:[^\s/?#@"'<>]+@)?([^\s/?#"'<>]+)([^\s?#"'<>]*)(?:[?#][^\s"'<>]*)?"""
    )

    private val STORAGE_PATH = Regex(
        """(?:/storage/emulated/\d+|/storage/self/primary|/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}|/sdcard|/mnt/sdcard|/mnt/media_rw/[^/\s]+|/mnt/user/\d+(?:/[^/\s]+)?|/data/user/\d+|/data/data)(?:/[^/\r\n"'<>|:]*)*/"""
    )
    private val BARE_STORAGE_ROOT = Regex("""/storage/emulated/\d+\b""")

    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val IPV4 = Regex("""(?<![\d.])(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})(?![\d.]*\d)""")
    private val IPV6_FULL = Regex("""(?<![0-9A-Fa-f:])(?:[0-9A-Fa-f]{1,4}:){7}[0-9A-Fa-f]{1,4}(?![0-9A-Fa-f:])""")
    private val IPV6_SHORT = Regex("""(?<![0-9A-Za-z:])(?:[0-9A-Fa-f]{1,4}:){1,6}:(?:[0-9A-Fa-f]{1,4}(?::[0-9A-Fa-f]{1,4}){0,5})?(?![0-9A-Za-z:])""")

    /** [text] with every secret and personal detail listed above removed. */
    fun redact(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        return try {
            var out: String = text
            out = HEADER.replace(out) { m -> m.groupValues[1] + m.groupValues[2] + REDACTED }
            out = BEARER.replace(out) { m -> m.groupValues[1] + " " + REDACTED }
            out = CONTENT_URI.replace(out) { m -> "content://" + m.groupValues[1] + "/…" }
            out = FILE_URI.replace(out) { m -> "file://…/" + fileName(m.value) }
            out = WEB_URL.replace(out) { m -> m.groupValues[1] + "://" + m.groupValues[2] + m.groupValues[3] }
            out = STORAGE_PATH.replace(out, "…/")
            out = BARE_STORAGE_ROOT.replace(out, "…")
            out = EMAIL.replace(out, "[email]")
            out = SECRET_PAIR.replace(out) { m -> m.groupValues[1] + m.groupValues[2] + REDACTED }
            out = IPV4.replace(out) { m -> if (isKeptIpv4(m)) m.value else "[ip]" }
            out = IPV6_FULL.replace(out, "[ip]")
            out = IPV6_SHORT.replace(out) { m -> if (m.value == "::1") m.value else "[ip]" }
            out
        } catch (_: Throwable) {
            // Never leak the original if something unexpected happens.
            "[report text removed: redaction failed]"
        }
    }

    /** Only the scheme of [uri], e.g. `ytmusic` or `content`; never the rest. */
    fun schemeOnly(uri: String?): String =
        uri?.substringBefore("://", missingDelimiterValue = "")?.lowercase()?.takeIf { it.isNotBlank() && it.length <= 16 } ?: "none"

    private fun fileName(uri: String): String =
        uri.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')

    private fun isKeptIpv4(m: MatchResult): Boolean {
        val parts = m.groupValues.drop(1).map { it.toIntOrNull() ?: 999 }
        if (parts.any { it > 255 }) return true // not an address (e.g. a long version number)
        return parts[0] == 127 || parts.all { it == 0 }
    }
}
