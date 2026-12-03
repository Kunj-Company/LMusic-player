package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.model.SyncedLine
import com.twilighty.lmusic.data.model.SyncedWord
import org.junit.jupiter.api.Test

class LyricsListStateTest {

    private val lines = listOf(
        SyncedLine(time = 1_000, line = "one"),
        SyncedLine(time = 3_000, line = ""),
        SyncedLine(time = 5_000, line = "three")
    )

    @Test
    fun `current line stays the same between two line starts`() {
        assertThat(resolveCurrentLineIndex(lines, 0L)).isEqualTo(-1)
        assertThat(resolveCurrentLineIndex(lines, 1_000L)).isEqualTo(0)
        assertThat(resolveCurrentLineIndex(lines, 2_999L)).isEqualTo(0)
        assertThat(resolveCurrentLineIndex(lines, 3_000L)).isEqualTo(1)
        assertThat(resolveCurrentLineIndex(lines, 900_000L)).isEqualTo(2)
    }

    @Test
    fun `a late last word keeps the later line current`() {
        val overlapping = listOf(
            SyncedLine(
                time = 1_000,
                line = "a b",
                words = listOf(SyncedWord(time = 1_000, word = "a"), SyncedWord(time = 2_500, word = "b"))
            ),
            SyncedLine(time = 2_000, line = "next")
        )

        assertThat(resolveCurrentLineIndex(overlapping, 2_200L)).isEqualTo(1)
    }

    @Test
    fun `keys are unique and do not use the row position`() {
        val keys = stableOccurrenceKeys(listOf("la", "chorus", "la", "la"))

        assertThat(keys).containsExactly("0:la", "0:chorus", "1:la", "2:la").inOrder()
        assertThat(keys.toSet()).hasSize(4)
    }

    @Test
    fun `text that looks like a repeat prefix cannot collide with a repeated line`() {
        val keys = stableOccurrenceKeys(listOf("la", "la", "1:la", "0:la"))

        assertThat(keys.toSet()).hasSize(4)
    }

    @Test
    fun `distance is not tracked when lyrics are not animated`() {
        assertThat(lyricLineDistanceCap(useAnimatedLyrics = false, blurEnabled = true, blurStrength = 2.5f))
            .isEqualTo(0)
        assertThat(cappedLyricLineDistance(currentLineIndex = 4, index = 9, cap = 0)).isEqualTo(0)
    }

    @Test
    fun `without blur the look stops changing two lines away`() {
        assertThat(lyricLineDistanceCap(useAnimatedLyrics = true, blurEnabled = false, blurStrength = 2.5f))
            .isEqualTo(2)
        assertThat(lyricLineDistanceCap(useAnimatedLyrics = true, blurEnabled = true, blurStrength = 0f))
            .isEqualTo(2)
    }

    @Test
    fun `with blur the cap is where the blur reaches ten dp`() {
        assertThat(lyricLineDistanceCap(useAnimatedLyrics = true, blurEnabled = true, blurStrength = 2.5f))
            .isEqualTo(4)
        assertThat(lyricLineDistanceCap(useAnimatedLyrics = true, blurEnabled = true, blurStrength = 1f))
            .isEqualTo(10)
        assertThat(lyricLineDistanceCap(useAnimatedLyrics = true, blurEnabled = true, blurStrength = 20f))
            .isEqualTo(2)
    }

    @Test
    fun `capped distance matches the real distance up to the cap`() {
        assertThat(cappedLyricLineDistance(currentLineIndex = 5, index = 5, cap = 4)).isEqualTo(0)
        assertThat(cappedLyricLineDistance(currentLineIndex = 5, index = 3, cap = 4)).isEqualTo(2)
        assertThat(cappedLyricLineDistance(currentLineIndex = 5, index = 30, cap = 4)).isEqualTo(4)
        assertThat(cappedLyricLineDistance(currentLineIndex = -1, index = 0, cap = 4)).isEqualTo(4)
    }
}
