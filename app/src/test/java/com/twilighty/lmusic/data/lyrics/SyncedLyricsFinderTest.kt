package com.twilighty.lmusic.data.lyrics

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException

class SyncedLyricsFinderTest {

    private class FakeSource(
        override val name: String,
        private val handlesQuery: Boolean = true,
        private val answer: suspend () -> LyricsSourceResult?,
    ) : SyncedLyricsSource {
        var calls = 0
        override fun handles(query: LyricsQuery): Boolean = handlesQuery
        override suspend fun find(query: LyricsQuery): LyricsSourceResult? {
            calls++
            return answer()
        }
    }

    private val query = LyricsQuery("Song", "Artist", durationMs = 200_000L, youTubeVideoId = "dQw4w9WgXcQ")
    private fun timed(source: String) = LyricsSourceResult("[00:01.00]Line", "Line", source)
    private fun plain(source: String) = LyricsSourceResult(null, "Line", source)

    @Test
    fun `the first source with timed lyrics ends the search`() = runTest {
        val first = FakeSource("first") { timed("first") }
        val second = FakeSource("second") { timed("second") }

        val outcome = SyncedLyricsFinder(listOf(first, second)).find(query)

        assertThat(outcome.result!!.source).isEqualTo("first")
        assertThat(second.calls).isEqualTo(0)
        assertThat(outcome.asked).containsExactly("first")
    }

    @Test
    fun `a later source is asked only while no timed lyrics were found`() = runTest {
        val first = FakeSource("first") { plain("first") }
        val second = FakeSource("second") { timed("second") }

        val outcome = SyncedLyricsFinder(listOf(first, second)).find(query)

        val result = outcome.result!!
        assertThat(result.source).isEqualTo("second")
        assertThat(result.hasSynced).isTrue()
    }

    @Test
    fun `without timed lyrics anywhere the first plain ones are kept`() = runTest {
        val first = FakeSource("first") { null }
        val second = FakeSource("second") { plain("second") }
        val third = FakeSource("third") { plain("third") }

        val outcome = SyncedLyricsFinder(listOf(first, second, third)).find(query)

        assertThat(outcome.result!!.source).isEqualTo("second")
        assertThat(outcome.failed).isEmpty()
        assertThat(outcome.asked).containsExactly("first", "second", "third").inOrder()
    }

    @Test
    fun `a source that throws does not stop the next one`() = runTest {
        val broken = FakeSource("broken") { throw IOException("offline") }
        val working = FakeSource("working") { timed("working") }
        val failures = mutableListOf<String>()

        val outcome = SyncedLyricsFinder(listOf(broken, working)).find(query) { source, _ -> failures += source }

        assertThat(outcome.result!!.source).isEqualTo("working")
        assertThat(outcome.failed).containsExactly("broken")
        assertThat(failures).containsExactly("broken")
    }

    @Test
    fun `nothing found and a failure are told apart`() = runTest {
        val empty = SyncedLyricsFinder(listOf(FakeSource("a") { null })).find(query)
        val failed = SyncedLyricsFinder(listOf(FakeSource("a") { throw IllegalStateException("bad reply") })).find(query)

        assertThat(empty.result).isNull()
        assertThat(empty.failed).isEmpty()
        assertThat(failed.result).isNull()
        assertThat(failed.failed).containsExactly("a")
    }

    @Test
    fun `a source that does not handle the song is not asked`() = runTest {
        val other = FakeSource("other", handlesQuery = false) { timed("other") }

        val outcome = SyncedLyricsFinder(listOf(other)).find(query)

        assertThat(outcome.result).isNull()
        assertThat(outcome.asked).isEmpty()
        assertThat(other.calls).isEqualTo(0)
    }

    @Test
    fun `cancellation is passed on, not treated as a failed source`() = runTest {
        val cancelled = FakeSource("cancelled") { throw CancellationException("stop") }

        val thrown = runCatching { SyncedLyricsFinder(listOf(cancelled)).find(query) }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(CancellationException::class.java)
    }
}
