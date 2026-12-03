package com.twilighty.lmusic.data.ytmusic

import com.twilighty.lmusic.presentation.ytmusic.auth.browserUserAgent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class YouTubeMusicAuthTest {

    private val origin = "https://music.youtube.com"

    @Test
    fun `login cookie needs an api key cookie and a session cookie`() {
        assertFalse(YouTubeMusicAuth.hasLoginCookie("LOGIN_INFO=abc"))
        assertFalse(YouTubeMusicAuth.hasLoginCookie("LOGIN_INFO=abc; SAPISID=k"))
        assertFalse(YouTubeMusicAuth.hasLoginCookie("SID=s; HSID=1"))
        assertTrue(YouTubeMusicAuth.hasLoginCookie("SAPISID=k; SID=s"))
        assertTrue(YouTubeMusicAuth.hasLoginCookie("__Secure-3PAPISID=k; __Secure-3PSID=s"))
        assertTrue(YouTubeMusicAuth.hasLoginCookie("SAPISID=k; __Secure-3PSID=s"))
    }

    @Test
    fun `data sync id keeps only a brand account page id`() {
        assertEquals("", YouTubeMusicAuth.normalizeDataSyncId("1234567890||"))
        assertEquals("", YouTubeMusicAuth.normalizeDataSyncId(""))
        assertEquals("", YouTubeMusicAuth.normalizeDataSyncId(null))
        assertEquals("PAGE", YouTubeMusicAuth.normalizeDataSyncId("PAGE||USER"))
        assertEquals("PAGE", YouTubeMusicAuth.normalizeDataSyncId("PAGE"))
        // Idempotent, so saved and re-normalised values agree.
        assertEquals("PAGE", YouTubeMusicAuth.normalizeDataSyncId(YouTubeMusicAuth.normalizeDataSyncId("PAGE||USER")))
    }

    @Test
    fun `authorization header has one hash per api key cookie`() {
        val ts = 1_700_000_000L
        val cookie = "SAPISID=a; __Secure-1PAPISID=b; __Secure-3PAPISID=c; SID=s"
        val expected = "SAPISIDHASH ${ts}_${YouTubeMusicAuth.sha1Hex("$ts a $origin")} " +
            "SAPISID1PHASH ${ts}_${YouTubeMusicAuth.sha1Hex("$ts b $origin")} " +
            "SAPISID3PHASH ${ts}_${YouTubeMusicAuth.sha1Hex("$ts c $origin")}"
        assertEquals(expected, YouTubeMusicAuth.authorizationHeader(cookie, origin, ts))
    }

    @Test
    fun `authorization header skips missing cookies`() {
        val ts = 1_700_000_000L
        assertEquals(
            "SAPISIDHASH ${ts}_${YouTubeMusicAuth.sha1Hex("$ts a $origin")}",
            YouTubeMusicAuth.authorizationHeader("SAPISID=a", origin, ts),
        )
        assertNull(YouTubeMusicAuth.authorizationHeader("SID=s", origin, ts))
        // Known SHA-1, so the hash input format is pinned.
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", YouTubeMusicAuth.sha1Hex("abc"))
    }

    @Test
    fun `logged out tracking param is detected`() {
        val loggedOut = """{"responseContext":{"serviceTrackingParams":[{"service":"GFEEDBACK","params":[{"key":"logged_in","value":"0"}]}]}}"""
        val loggedIn = """{"responseContext":{"serviceTrackingParams":[{"service":"GFEEDBACK","params":[{"key":"logged_in","value":"1"}]}]}}"""
        assertTrue(YouTubeMusicAuth.reportsLoggedOut(loggedOut))
        assertFalse(YouTubeMusicAuth.reportsLoggedOut(loggedIn))
        assertFalse(YouTubeMusicAuth.reportsLoggedOut("{}"))
        assertFalse(YouTubeMusicAuth.reportsLoggedOut("not json"))
    }

    @Test
    fun `account menu header is parsed`() {
        val json = """
            {"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{"header":{"activeAccountHeaderRenderer":{
              "accountName":{"runs":[{"text":"Ada Lovelace"}]},
              "email":{"runs":[{"text":"ada@example.com"}]},
              "channelHandle":{"runs":[{"text":"@ada"}]},
              "accountPhoto":{"thumbnails":[{"url":"https://yt3.ggpht.com/small"},{"url":"https://yt3.ggpht.com/large"}]}
            }}}}}}]}
        """.trimIndent()
        val account = YouTubeMusicAuth.parseAccountMenu(json)!!
        assertEquals("Ada Lovelace", account.name)
        assertEquals("ada@example.com", account.email)
        assertEquals("@ada", account.handle)
        assertEquals("https://yt3.ggpht.com/large", account.photoUrl)
        assertNull(YouTubeMusicAuth.parseAccountMenu("""{"actions":[]}"""))
    }

    @Test
    fun `browser user agent drops the webview tokens`() {
        val webView = "Mozilla/5.0 (Linux; Android 15; Pixel 8a Build/AP4A; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/141.0.7390.122 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (Linux; Android 15; Pixel 8a Build/AP4A) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/141.0.7390.122 Mobile Safari/537.36",
            browserUserAgent(webView),
        )
    }
}
