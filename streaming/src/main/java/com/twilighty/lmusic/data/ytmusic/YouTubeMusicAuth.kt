package com.twilighty.lmusic.data.ytmusic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.MessageDigest

/** The signed-in account, read from `account/account_menu`. */
data class YouTubeMusicAccountInfo(
    val name: String,
    val handle: String = "",
    val email: String = "",
    val photoUrl: String = "",
)

/** YouTube answered a signed-in request as a guest: the saved cookie no longer works. */
class YouTubeMusicSessionExpiredException :
    IllegalStateException("Your YouTube Music session expired. Sign in again.")

object YouTubeMusicAuth {
    fun mergeCookies(vararg cookies: String): String {
        val merged = linkedMapOf<String, String>()
        cookies.forEach { cookie ->
            parseCookie(cookie).forEach { (key, value) ->
                if (key.isNotBlank() && value.isNotBlank()) merged[key] = value
            }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun parseCookie(cookie: String): Map<String, String> =
        cookie.split(";")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { part ->
                val split = part.indexOf('=')
                if (split <= 0) null
                else part.substring(0, split).trim() to part.substring(split + 1).trim()
            }
            .toMap()

    /**
     * A usable session needs the API key cookie (for the SAPISIDHASH) and the session cookie.
     * LOGIN_INFO alone is left behind by expired or half-finished sign-ins.
     */
    fun hasLoginCookie(cookie: String): Boolean {
        if (cookie.isBlank()) return false
        val parsed = parseCookie(cookie)
        val hasApiKey = !parsed["SAPISID"].isNullOrBlank() || !parsed["__Secure-3PAPISID"].isNullOrBlank()
        val hasSession = !parsed["SID"].isNullOrBlank() || !parsed["__Secure-3PSID"].isNullOrBlank()
        return hasApiKey && hasSession
    }

    fun sapisid(cookie: String): String? {
        val parsed = parseCookie(cookie)
        return parsed["SAPISID"] ?: parsed["__Secure-3PAPISID"]
    }

    /**
     * YouTube Music's DATASYNC_ID is "<id>||" for a personal account and "<pageId>||<userId>"
     * for a brand account. Only a brand account is sent as `onBehalfOfUser`, and only its page id.
     */
    fun normalizeDataSyncId(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        if (!value.contains("||")) return value
        if (value.substringAfter("||").isBlank()) return ""
        return value.substringBefore("||").trim()
    }

    fun sha1Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray())
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    /** "SAPISIDHASH ts_h SAPISID1PHASH ts_h1 SAPISID3PHASH ts_h3", each part only when its cookie is there. */
    fun authorizationHeader(cookie: String, origin: String, unixSeconds: Long): String? {
        val parsed = parseCookie(cookie)
        fun part(scheme: String, value: String?): String? =
            value?.takeIf { it.isNotBlank() }?.let { "$scheme ${unixSeconds}_${sha1Hex("$unixSeconds $it $origin")}" }
        val parts = listOfNotNull(
            part("SAPISIDHASH", parsed["SAPISID"] ?: parsed["__Secure-3PAPISID"]),
            part("SAPISID1PHASH", parsed["__Secure-1PAPISID"]),
            part("SAPISID3PHASH", parsed["__Secure-3PAPISID"]),
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    /** True when the response's tracking params say `logged_in` = 0. */
    fun reportsLoggedOut(responseJson: String): Boolean {
        val root = runCatching { JSON.parseToJsonElement(responseJson) as? JsonObject }.getOrNull() ?: return false
        val trackingParams = (root["responseContext"] as? JsonObject)?.get("serviceTrackingParams") as? JsonArray
            ?: return false
        return trackingParams.any { service ->
            ((service as? JsonObject)?.get("params") as? JsonArray).orEmpty().any { param ->
                val obj = param as? JsonObject
                obj != null && obj.string("key") == "logged_in" && obj.string("value") == "0"
            }
        }
    }

    /** The active account from an `account/account_menu` response, or null when it has none. */
    fun parseAccountMenu(responseJson: String): YouTubeMusicAccountInfo? {
        val root = runCatching { JSON.parseToJsonElement(responseJson) }.getOrNull() ?: return null
        val header = root.path("actions", 0, "openPopupAction", "popup", "multiPageMenuRenderer", "header", "activeAccountHeaderRenderer")
            as? JsonObject ?: return null
        val name = header.path("accountName", "runs", 0, "text").text()
            ?: header.path("accountName", "simpleText").text()
            ?: return null
        val photo = (header.path("accountPhoto", "thumbnails") as? JsonArray)
            ?.lastOrNull()?.path("url").text().orEmpty()
        return YouTubeMusicAccountInfo(
            name = name,
            handle = header.path("channelHandle", "runs", 0, "text").text().orEmpty(),
            email = header.path("email", "runs", 0, "text").text().orEmpty(),
            photoUrl = if (photo.startsWith("//")) "https:$photo" else photo,
        )
    }

    private val JSON = Json { ignoreUnknownKeys = true }

    private fun JsonElement?.path(vararg keys: Any): JsonElement? {
        var current = this
        for (key in keys) {
            current = when (key) {
                is String -> (current as? JsonObject)?.get(key)
                is Int -> (current as? JsonArray)?.getOrNull(key)
                else -> null
            } ?: return null
        }
        return current
    }

    private fun JsonElement?.text(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.content
}
