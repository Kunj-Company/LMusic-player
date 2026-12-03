package com.twilighty.lmusic.presentation.haptics

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

class HapticPatternsTest {

    private val playingLevels = HapticsLevel.entries.filter { it != HapticsLevel.OFF }

    @Test
    fun `every pattern starts at once with a crisp primitive`() {
        for (level in playingLevels) {
            for (event in HapticEvent.entries) {
                val pattern = HapticPatterns.primitivesFor(event, level)
                assertWithMessage("$event at $level has a pattern").that(pattern).isNotEmpty()
                val first = pattern.first()
                assertWithMessage("$event at $level starts without a delay").that(first.delayMs).isEqualTo(0)
                assertWithMessage("$event at $level does not open with a slow ramp")
                    .that(HapticPatterns.isSlowStart(first.id)).isFalse()
            }
        }
    }

    @Test
    fun `scales stay inside what a composition accepts`() {
        for (level in playingLevels) {
            for (event in HapticEvent.entries) {
                HapticPatterns.primitivesFor(event, level).forEach { primitive ->
                    assertWithMessage("$event at $level scale").that(primitive.scale).isAtLeast(0.05f)
                    assertWithMessage("$event at $level scale").that(primitive.scale).isAtMost(1f)
                    assertWithMessage("$event at $level delay").that(primitive.delayMs).isAtLeast(0)
                }
            }
        }
    }

    @Test
    fun `levels keep their order of strength for a plain tick`() {
        val subtle = HapticPatterns.primitivesFor(HapticEvent.SeekTick, HapticsLevel.SUBTLE).first().scale
        val full = HapticPatterns.primitivesFor(HapticEvent.SeekTick, HapticsLevel.FULL).first().scale
        val strong = HapticPatterns.primitivesFor(HapticEvent.SeekTick, HapticsLevel.STRONG).first().scale
        assertThat(subtle).isLessThan(full)
        assertThat(full).isLessThan(strong)
    }

    @Test
    fun `chime stays soft at every level`() {
        for (level in playingLevels) {
            HapticPatterns.primitivesFor(HapticEvent.Chime, level).forEach { primitive ->
                assertThat(primitive.scale).isAtMost(0.35f)
            }
        }
    }
}
