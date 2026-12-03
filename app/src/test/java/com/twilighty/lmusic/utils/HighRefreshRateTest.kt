package com.twilighty.lmusic.utils

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class HighRefreshRateTest {

    private val fhd60 = DisplayModeSpec(id = 1, width = 1080, height = 2400, refreshRate = 60f)
    private val fhd90 = DisplayModeSpec(id = 2, width = 1080, height = 2400, refreshRate = 90f)
    private val fhd120 = DisplayModeSpec(id = 3, width = 1080, height = 2400, refreshRate = 120f)
    private val qhd60 = DisplayModeSpec(id = 4, width = 1440, height = 3200, refreshRate = 60f)
    private val qhd120 = DisplayModeSpec(id = 5, width = 1440, height = 3200, refreshRate = 120f)
    private val qhd144 = DisplayModeSpec(id = 6, width = 1440, height = 3200, refreshRate = 144f)

    @Test
    fun `picks the fastest mode at the current resolution`() {
        val modes = listOf(fhd60, fhd90, fhd120)

        assertThat(pickHighestRefreshRateMode(modes, currentModeId = 1)).isEqualTo(fhd120)
        assertThat(pickHighestRefreshRateMode(modes, currentModeId = 2)).isEqualTo(fhd120)
    }

    @Test
    fun `never changes the resolution to get a faster mode`() {
        val modes = listOf(fhd60, fhd120, qhd60, qhd120, qhd144)

        assertThat(pickHighestRefreshRateMode(modes, currentModeId = 1)).isEqualTo(fhd120)
        assertThat(pickHighestRefreshRateMode(modes, currentModeId = 4)).isEqualTo(qhd144)
    }

    @Test
    fun `keeps the current mode when it is already the fastest`() {
        val twin120 = DisplayModeSpec(id = 9, width = 1080, height = 2400, refreshRate = 120.004f)
        val modes = listOf(fhd60, fhd120, twin120)

        assertThat(pickHighestRefreshRateMode(modes, currentModeId = 3)).isEqualTo(fhd120)
        assertThat(pickHighestRefreshRateMode(modes, currentModeId = 9)).isEqualTo(twin120)
    }

    @Test
    fun `no mode is picked when the current mode is unknown or there are no modes`() {
        assertThat(pickHighestRefreshRateMode(listOf(fhd60, fhd120), currentModeId = 42)).isNull()
        assertThat(pickHighestRefreshRateMode(emptyList(), currentModeId = 1)).isNull()
    }

    @Test
    fun `a display is high refresh only above 60 Hz at the current resolution`() {
        val almost60 = DisplayModeSpec(id = 7, width = 1080, height = 2400, refreshRate = 60.000004f)

        assertThat(supportsHighRefreshRate(listOf(fhd60, fhd90), currentModeId = 1)).isTrue()
        assertThat(supportsHighRefreshRate(listOf(fhd60, almost60), currentModeId = 1)).isFalse()
        assertThat(supportsHighRefreshRate(listOf(fhd60, qhd120), currentModeId = 1)).isFalse()
        assertThat(supportsHighRefreshRate(emptyList(), currentModeId = 1)).isFalse()
    }

    @Test
    fun `the fastest mode is requested when the setting is on`() {
        val modes = listOf(fhd60, fhd90, fhd120)

        assertThat(
            resolvePreferredDisplayModeId(
                enabled = true,
                powerSaveMode = false,
                modes = modes,
                currentModeId = 1
            )
        ).isEqualTo(3)
    }

    @Test
    fun `nothing is requested with the setting off or in battery saver`() {
        val modes = listOf(fhd60, fhd120)

        assertThat(
            resolvePreferredDisplayModeId(
                enabled = false,
                powerSaveMode = false,
                modes = modes,
                currentModeId = 1
            )
        ).isEqualTo(0)
        assertThat(
            resolvePreferredDisplayModeId(
                enabled = true,
                powerSaveMode = true,
                modes = modes,
                currentModeId = 1
            )
        ).isEqualTo(0)
    }

    @Test
    fun `nothing is requested on a 60 Hz display`() {
        assertThat(
            resolvePreferredDisplayModeId(
                enabled = true,
                powerSaveMode = false,
                modes = listOf(fhd60),
                currentModeId = 1
            )
        ).isEqualTo(0)
        assertThat(
            resolvePreferredDisplayModeId(
                enabled = true,
                powerSaveMode = false,
                modes = listOf(fhd60, fhd120),
                currentModeId = 99
            )
        ).isEqualTo(0)
    }
}
