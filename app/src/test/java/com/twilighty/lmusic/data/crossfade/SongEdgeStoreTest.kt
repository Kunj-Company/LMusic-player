package com.twilighty.lmusic.data.crossfade

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SongEdgeStoreTest {
    private val dir: File = createTempDirectory("smart-crossfade-test").toFile()
    private val file = File(dir, "edges.jsonl")

    @AfterEach
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun record(id: String = "42", size: Long = 5_000_000L, modified: Long = 1_700_000_000_000L) = SongEdgeRecord(
        id = id,
        size = size,
        modified = modified,
        intro = IntroEdge(silenceMs = 350, loudnessDb = -15.5f, fadesIn = true),
        outro = OutroEdge(trailingSilenceMs = 1_200, ending = EndingKind.FADE_OUT, declineMs = 7_000, loudnessDb = -12f),
    )

    // ---------------------------------------------------------------- remembering

    @Test
    fun `a stored record comes back for the same file`() {
        val store = SongEdgeStore(file)
        store.put(record())
        assertThat(store.get(EdgeKey("42", 5_000_000L, 1_700_000_000_000L))).isEqualTo(record())
        assertThat(store.get(EdgeKey("43", 5_000_000L, 1_700_000_000_000L))).isNull()
    }

    @Test
    fun `records survive a restart`() {
        SongEdgeStore(file).put(record())
        val reopened = SongEdgeStore(file)
        assertThat(reopened.get(record().key)).isEqualTo(record())
        assertThat(reopened.size()).isEqualTo(1)
    }

    @Test
    fun `an unknown song is remembered as unknown`() {
        val unknown = SongEdgeRecord(id = "7", size = 10L, modified = 20L)
        SongEdgeStore(file).put(unknown)
        val back = SongEdgeStore(file).get(EdgeKey("7", 10L, 20L))!!
        assertThat(back.intro).isNull()
        assertThat(back.outro).isNull()
    }

    // ---------------------------------------------------------------- invalidation

    @Test
    fun `an edited file is not matched by its old record`() {
        val store = SongEdgeStore(file)
        store.put(record())
        assertThat(store.get(EdgeKey("42", 5_000_001L, 1_700_000_000_000L))).isNull()
        assertThat(store.get(EdgeKey("42", 5_000_000L, 1_700_000_000_001L))).isNull()
    }

    @Test
    fun `a record from an older analysis version is not used`() {
        SongEdgeStore(file).put(record().copy(version = SongEdgeRecord.ANALYSIS_VERSION - 1))
        assertThat(SongEdgeStore(file).get(record().key)).isNull()
        assertThat(record().copy(version = SongEdgeRecord.ANALYSIS_VERSION - 1).matches(record().key)).isFalse()
        assertThat(record().matches(record().key)).isTrue()
    }

    @Test
    fun `analysing the edited file replaces the old record`() {
        val store = SongEdgeStore(file)
        store.put(record())
        val edited = record(size = 6_000_000L).copy(outro = null)
        store.put(edited)
        assertThat(store.size()).isEqualTo(1)
        assertThat(store.get(record().key)).isNull()
        assertThat(SongEdgeStore(file).get(edited.key)).isEqualTo(edited)
    }

    // ---------------------------------------------------------------- the file

    @Test
    fun `a damaged line is skipped and the rest is kept`() {
        SongEdgeStore(file).put(record(id = "1"))
        file.appendText("{\"id\":\"2\",\"size\":\n")
        file.appendText("not json at all\n")
        SongEdgeStore(file).put(record(id = "3"))

        val reopened = SongEdgeStore(file)
        assertThat(reopened.get(record(id = "1").key)).isNotNull()
        assertThat(reopened.get(record(id = "3").key)).isNotNull()
        assertThat(reopened.size()).isEqualTo(2)
    }

    @Test
    fun `a missing file is an empty store`() {
        val store = SongEdgeStore(File(dir, "nested/never-written.jsonl"))
        assertThat(store.size()).isEqualTo(0)
        assertThat(store.get(record().key)).isNull()
        store.put(record())
        assertThat(store.get(record().key)).isNotNull()
    }

    @Test
    fun `rewriting the same song many times does not grow the file without bound`() {
        val store = SongEdgeStore(file)
        repeat(500) { i -> store.put(record().copy(goBacks = i)) }
        assertThat(file.readLines().size).isLessThan(100)
        assertThat(SongEdgeStore(file).get(record().key)!!.goBacks).isEqualTo(499)
    }

    @Test
    fun `the oldest records are dropped beyond the limit`() {
        val store = SongEdgeStore(file, maxEntries = 3)
        for (i in 1..5) store.put(record(id = "$i"))
        assertThat(store.size()).isEqualTo(3)
        assertThat(store.get(record(id = "1").key)).isNull()
        assertThat(store.get(record(id = "2").key)).isNull()
        assertThat(store.get(record(id = "5").key)).isNotNull()

        val reopened = SongEdgeStore(file, maxEntries = 3)
        assertThat(reopened.size()).isEqualTo(3)
        assertThat(reopened.get(record(id = "3").key)).isNotNull()
    }

    // ---------------------------------------------------------------- feedback

    @Test
    fun `going back shortens the overlap every second time, down to a floor`() {
        var r = record()
        r = EdgeFeedback.afterGoingBack(r)
        assertThat(r.goBacks).isEqualTo(1)
        assertThat(r.overlapScale).isEqualTo(1f)

        r = EdgeFeedback.afterGoingBack(r)
        assertThat(r.goBacks).isEqualTo(2)
        assertThat(r.overlapScale).isWithin(1e-4f).of(0.7f)

        r = EdgeFeedback.afterGoingBack(EdgeFeedback.afterGoingBack(r))
        assertThat(r.overlapScale).isWithin(1e-4f).of(0.49f)

        repeat(20) { r = EdgeFeedback.afterGoingBack(r) }
        assertThat(r.overlapScale).isWithin(1e-4f).of(CrossfadePlanner.MIN_OVERLAP_SCALE)
        // What was learned about the song itself is untouched.
        assertThat(r.intro).isEqualTo(record().intro)
        assertThat(r.outro).isEqualTo(record().outro)
    }

    @Test
    fun `feedback is stored with the song and only for the current file`() {
        val store = SongEdgeStore(file)
        store.put(record())
        store.update(record().key) { EdgeFeedback.afterGoingBack(it) }
        store.update(record().key) { EdgeFeedback.afterGoingBack(it) }
        assertThat(SongEdgeStore(file).get(record().key)!!.overlapScale).isWithin(1e-4f).of(0.7f)

        // No record for this version of the file: nothing to adjust.
        assertThat(store.update(EdgeKey("42", 1L, 1L)) { EdgeFeedback.afterGoingBack(it) }).isNull()
        assertThat(store.update(EdgeKey("99", 1L, 1L)) { EdgeFeedback.afterGoingBack(it) }).isNull()
    }
}
