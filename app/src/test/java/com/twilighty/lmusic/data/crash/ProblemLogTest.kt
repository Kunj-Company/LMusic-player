package com.twilighty.lmusic.data.crash

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class ProblemLogTest {

    // Each helper builds its exception on one line, so its top app frame is always the same.
    private fun stateError(message: String) = IllegalStateException(message)
    private fun ioError(message: String) = IOException(message)

    @Test
    fun `same exception type and frame is one problem with a count`() {
        val a = ProblemLog.entryFor(stateError("first"), "Playback", now = 100L)
        val b = ProblemLog.entryFor(stateError("second"), "Playback", now = 200L)
        assertEquals(a.key, b.key)

        val merged = ProblemLog.merge(ProblemLog.merge(emptyList(), a), b)
        assertEquals(1, merged.size)
        with(merged.single()) {
            assertEquals(2, count)
            assertEquals(100L, firstSeen)
            assertEquals(200L, lastSeen)
            assertEquals("second", message)
        }
    }

    @Test
    fun `different types are separate problems, most recent first`() {
        val a = ProblemLog.entryFor(stateError("x"), "Playback", now = 100L)
        val b = ProblemLog.entryFor(ioError("y"), "Network", now = 200L)
        assertNotEquals(a.key, b.key)
        val merged = ProblemLog.merge(ProblemLog.merge(emptyList(), a), b)
        assertEquals(listOf(b.key, a.key), merged.map { it.key })

        // A repeat of the older one moves it back to the front.
        val again = ProblemLog.merge(merged, ProblemLog.entryFor(stateError("x"), "Playback", now = 300L))
        assertEquals(listOf(a.key, b.key), again.map { it.key })
    }

    @Test
    fun `keeps at most the newest entries`() {
        var list = emptyList<ProblemEntry>()
        repeat(40) { i ->
            list = ProblemLog.merge(list, ProblemEntry(key = "k$i", area = "A", type = "T", firstSeen = i.toLong(), lastSeen = i.toLong()))
        }
        assertEquals(ProblemLog.MAX_ENTRIES, list.size)
        assertEquals("k39", list.first().key)
        assertEquals("k10", list.last().key)
    }

    @Test
    fun `entries are redacted and mention the root cause`() {
        val e = RuntimeException("failed for jane@example.com", IOException("disk full at /storage/emulated/0/Music/a.mp3"))
        val entry = ProblemLog.entryFor(e, "Library", mapOf("uri" to "https://x.googlevideo.com/videoplayback?sig=abc"))
        assertTrue(entry.message.contains("[email]"), entry.message)
        assertTrue(entry.message.contains("caused by IOException: disk full at …/a.mp3"), entry.message)
        assertEquals("https://x.googlevideo.com/videoplayback", entry.extra["uri"])
        assertTrue(entry.frames.isNotEmpty())
        assertTrue(entry.frames.first().startsWith("data.crash.ProblemLogTest"), entry.frames.first())
    }

    @Test
    fun `entries survive a json round trip`() {
        val entries = listOf(ProblemLog.entryFor(stateError("x"), "Playback", mapOf("scheme" to "ytmusic"), "1.4 (14)", now = 5L))
        val serializer = ListSerializer(ProblemEntry.serializer())
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        assertEquals(entries, json.decodeFromString(serializer, json.encodeToString(serializer, entries)))
    }

    @Test
    fun `summary line`() {
        val entry = ProblemEntry(key = "k", area = "Playback", type = "java.io.IOException", message = "closed", count = 3, firstSeen = 0, lastSeen = 0)
        assertEquals("3× IOException in Playback: closed", entry.summaryLine())
    }
}
