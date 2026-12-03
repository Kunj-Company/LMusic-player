package com.twilighty.lmusic.data.ytmusic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One lyric line and when it starts. */
data class YouTubeMusicTimedLine(val startMs: Long, val text: String)

/**
 * A song's lyrics from YouTube Music's mobile lyrics page.
 *
 * @property timedLines the lines with start times; empty when YouTube only has the text.
 * @property plainLines the same lyrics without times; always filled when there are lyrics.
 * @property source YouTube's credit line ("Source: Musixmatch").
 */
data class YouTubeMusicTimedLyrics(
    val timedLines: List<YouTubeMusicTimedLine>,
    val plainLines: List<String>,
    val source: String? = null,
) {
    val isTimed: Boolean get() = timedLines.isNotEmpty()

    /** The timed lines as LRC text (`[mm:ss.xx]line`), or null when there are none. */
    fun toLrc(): String? = timedLines.takeIf { it.isNotEmpty() }?.joinToString("\n") { line ->
        val hundredths = line.startMs.coerceAtLeast(0L) / 10
        val minutes = hundredths / 6000
        val seconds = (hundredths / 100) % 60
        String.format(Locale.ROOT, "[%02d:%02d.%02d]%s", minutes, seconds, hundredths % 100, line.text)
    }
}

object YouTubeMusicTimedLyricsParser {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Lyrics from a lyrics page (browse id MPLY…) fetched as the mobile client. The page lists
     * `timedLyricsData` lines, each with a `cueRange` when YouTube has timing for the song.
     * Null when the page has no lyrics.
     */
    fun parse(raw: String): YouTubeMusicTimedLyrics? {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return null
        val data = findObject(root, "lyricsData")
        val rows = (data?.get("timedLyricsData") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        if (rows.isEmpty()) return null

        val lines = rows.mapNotNull { row ->
            val text = row.str("lyricLine")?.trim() ?: return@mapNotNull null
            val startMs = (row["cueRange"] as? JsonObject)?.str("startTimeMilliseconds")?.toLongOrNull()
            startMs to text
        }
        if (lines.none { it.second.isNotBlank() && it.second != INSTRUMENTAL }) return null

        // Times are only usable when every line has one; a page without them is plain text.
        val timed = if (lines.all { it.first != null }) {
            lines.map { YouTubeMusicTimedLine(it.first!!, it.second) }.sortedBy { it.startMs }
        } else {
            emptyList()
        }
        return YouTubeMusicTimedLyrics(
            timedLines = timed,
            plainLines = lines.map { it.second }.filter { it != INSTRUMENTAL },
            source = data?.str("sourceMessage")?.takeIf { it.isNotBlank() },
        )
    }

    private fun findObject(element: JsonElement, key: String): JsonObject? = when (element) {
        is JsonObject -> (element[key] as? JsonObject)
            ?: element.values.firstNotNullOfOrNull { findObject(it, key) }
        is JsonArray -> element.firstNotNullOfOrNull { findObject(it, key) }
        else -> null
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** YouTube's marker for a stretch without singing. */
    private const val INSTRUMENTAL = "♪"
}

/**
 * Fetches a lyrics page the way the YouTube Music phone app does. The web client (WEB_REMIX) only
 * gets the text; the mobile client also gets the line times. It works signed out and sends no
 * cookie, so it never touches the user's account.
 */
class YouTubeMusicTimedLyricsApi(okHttpClient: OkHttpClient) {
    private val http = YouTubeMusicClients.http(okHttpClient).newBuilder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    /** The raw lyrics page for a browse id (MPLY…), for [YouTubeMusicTimedLyricsParser.parse]. */
    suspend fun lyricsPage(browseId: String, visitorData: String = ""): String = withContext(Dispatchers.IO) {
        val locale = Locale.getDefault()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", CLIENT.clientName)
                    put("clientVersion", CLIENT.clientVersion)
                    put("hl", locale.toLanguageTag().ifBlank { "en" })
                    put("gl", locale.country.ifBlank { "US" })
                    if (visitorData.isNotBlank()) put("visitorData", visitorData)
                }
            }
            put("browseId", browseId)
        }.toString()
        val request = Request.Builder()
            .url("${YouTubeMusicClients.API_URL}browse?prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("User-Agent", CLIENT.userAgent)
            .header("X-YouTube-Client-Name", CLIENT.clientId)
            .header("X-YouTube-Client-Version", CLIENT.clientVersion)
            .apply { if (visitorData.isNotBlank()) header("X-Goog-Visitor-Id", visitorData) }
            .post(body.toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) throw IOException("YouTube Music lyrics failed (${response.code})")
            text
        }
    }

    companion object {
        /** The phone app's client. Used for lyrics pages only, never for streams. */
        val CLIENT = YouTubeMusicClient(
            clientName = "ANDROID_MUSIC",
            clientVersion = "7.21.50",
            clientId = "21",
            userAgent = "com.google.android.apps.youtube.music/7.21.50 (Linux; U; Android 14) gzip",
        )
        private val JSON = "application/json".toMediaType()
    }
}
