package com.twilighty.lmusic.data.lyrics

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Remembers online lyrics lookups that did not end with timed lyrics, so a streamed song does not
 * hit the network on every play: "nothing found" is kept for [NONE_TTL_MS], "only plain text found"
 * for [PLAIN_TTL_MS]. After that the song is looked up again, because lyrics databases keep growing.
 *
 * One small file per song (`<songId>.lookup`) next to the lyrics JSON cache, so clearing that
 * cache clears these too. A lookup that failed (no network) is never recorded.
 */
class LyricsLookupMemo(
    private val directory: () -> File?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    enum class Outcome { NONE, PLAIN }

    private class Entry(val outcome: Outcome, val atMs: Long)

    private val memory = ConcurrentHashMap<String, Entry>()

    /** True while the last lookup for the song is recent enough not to repeat it. */
    fun isFresh(songId: String): Boolean {
        val entry = memory[songId] ?: readFile(songId)?.also { memory[songId] = it } ?: return false
        val age = now() - entry.atMs
        val ttl = if (entry.outcome == Outcome.NONE) NONE_TTL_MS else PLAIN_TTL_MS
        return age in 0 until ttl
    }

    fun record(songId: String, outcome: Outcome) {
        val entry = Entry(outcome, now())
        memory[songId] = entry
        runCatching {
            val file = fileFor(songId) ?: return@runCatching
            file.parentFile?.mkdirs()
            file.writeText("${entry.outcome.name}|${entry.atMs}")
        }
    }

    fun clear(songId: String) {
        memory.remove(songId)
        runCatching { fileFor(songId)?.delete() }
    }

    /** Forgets what is held in memory; the files go when the lyrics cache directory is emptied. */
    fun clearMemory() = memory.clear()

    private fun readFile(songId: String): Entry? = runCatching {
        val file = fileFor(songId)?.takeIf { it.isFile } ?: return@runCatching null
        val parts = file.readText().trim().split('|')
        val outcome = Outcome.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return@runCatching null
        val atMs = parts.getOrNull(1)?.toLongOrNull() ?: return@runCatching null
        Entry(outcome, atMs)
    }.getOrNull()

    private fun fileFor(songId: String): File? {
        if (!SAFE_ID.matches(songId)) return null
        val dir = directory() ?: return null
        return File(dir, "$songId.lookup")
    }

    companion object {
        val NONE_TTL_MS: Long = TimeUnit.DAYS.toMillis(3)
        val PLAIN_TTL_MS: Long = TimeUnit.DAYS.toMillis(7)
        private val SAFE_ID = Regex("""[A-Za-z0-9_-]{1,64}""")
    }
}
