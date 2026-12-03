package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class LyricsLookupMemoTest {

    private var nowMs = 1_800_000_000_000L
    private val dir: File = Files.createTempDirectory("lmusic-lyrics-memo").toFile()

    private fun memo(directory: () -> File? = { dir }) = LyricsLookupMemo(directory, now = { nowMs })

    @Test
    fun `a song never looked up is not fresh`() {
        assertThat(memo().isFresh("-15000000000123")).isFalse()
    }

    @Test
    fun `nothing found is remembered for three days`() {
        val memo = memo()
        memo.record("-1", LyricsLookupMemo.Outcome.NONE)

        nowMs += TimeUnit.DAYS.toMillis(3) - 1
        assertThat(memo.isFresh("-1")).isTrue()
        nowMs += 1
        assertThat(memo.isFresh("-1")).isFalse()
    }

    @Test
    fun `plain only is remembered for seven days`() {
        val memo = memo()
        memo.record("-2", LyricsLookupMemo.Outcome.PLAIN)

        nowMs += TimeUnit.DAYS.toMillis(6)
        assertThat(memo.isFresh("-2")).isTrue()
        nowMs += TimeUnit.DAYS.toMillis(1)
        assertThat(memo.isFresh("-2")).isFalse()
    }

    @Test
    fun `a record survives a restart`() {
        memo().record("-3", LyricsLookupMemo.Outcome.NONE)

        assertThat(File(dir, "-3.lookup").isFile).isTrue()
        assertThat(memo().isFresh("-3")).isTrue()
    }

    @Test
    fun `clear forgets the song in memory and on disk`() {
        val memo = memo()
        memo.record("-4", LyricsLookupMemo.Outcome.NONE)
        memo.clear("-4")

        assertThat(memo.isFresh("-4")).isFalse()
        assertThat(File(dir, "-4.lookup").exists()).isFalse()
        assertThat(memo().isFresh("-4")).isFalse()
    }

    @Test
    fun `emptying the cache directory and the memory forgets everything`() {
        val memo = memo()
        memo.record("-5", LyricsLookupMemo.Outcome.PLAIN)
        dir.listFiles()?.forEach { it.delete() }
        memo.clearMemory()

        assertThat(memo.isFresh("-5")).isFalse()
    }

    @Test
    fun `without a directory it still remembers for the session`() {
        val memo = memo(directory = { null })
        memo.record("-6", LyricsLookupMemo.Outcome.NONE)

        assertThat(memo.isFresh("-6")).isTrue()
    }

    @Test
    fun `an id that is not a plain file name is never written to disk`() {
        val memo = memo()
        memo.record("../escape", LyricsLookupMemo.Outcome.NONE)

        assertThat(memo.isFresh("../escape")).isTrue()
        assertThat(dir.parentFile!!.listFiles()!!.none { it.name == "escape.lookup" }).isTrue()
    }

    @Test
    fun `a damaged file counts as no record`() {
        File(dir, "-7.lookup").writeText("garbage")

        assertThat(memo().isFresh("-7")).isFalse()
    }
}
