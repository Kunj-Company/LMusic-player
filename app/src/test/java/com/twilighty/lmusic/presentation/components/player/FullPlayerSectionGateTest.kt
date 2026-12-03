package com.twilighty.lmusic.presentation.components.player

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class FullPlayerSectionGateTest {

    private fun gate(
        isOpen: Boolean,
        fraction: Float,
        previousFraction: Float = fraction,
        isSheetExpanded: Boolean,
        appearThreshold: Float = 0.98f,
        closeThreshold: Float = 0.9f,
        applyPlaceholderDelayOnClose: Boolean = false
    ) = nextThresholdGateOpen(
        isOpen = isOpen,
        fraction = fraction,
        previousFraction = previousFraction,
        isSheetExpanded = isSheetExpanded,
        appearThreshold = appearThreshold,
        closeThreshold = closeThreshold,
        applyPlaceholderDelayOnClose = applyPlaceholderDelayOnClose
    )

    @Test
    fun `sections are composed one after the other`() {
        val delays = listOf(
            SECTION_ORDER_ALBUM,
            SECTION_ORDER_METADATA,
            SECTION_ORDER_PROGRESS,
            SECTION_ORDER_CONTROLS
        ).map(::sectionPrecomposeDelayMs)

        assertThat(delays).isInStrictOrder()
        assertThat(delays.first()).isEqualTo(SECTION_PRECOMPOSE_FIRST_DELAY_MS)
        assertThat(delays.zipWithNext { a, b -> b - a }.toSet())
            .containsExactly(SECTION_PRECOMPOSE_STAGGER_MS)
        // A bad order never composes earlier than the first section.
        assertThat(sectionPrecomposeDelayMs(-3)).isEqualTo(SECTION_PRECOMPOSE_FIRST_DELAY_MS)
    }

    @Test
    fun `a hidden section is only composed while the sheet rests collapsed`() {
        assertThat(canPrecomposeSection(0f, isSheetExpanded = false, isSheetDragActive = false)).isTrue()
        // Finger on the sheet, sheet on its way, or sheet open: not now.
        assertThat(canPrecomposeSection(0f, isSheetExpanded = false, isSheetDragActive = true)).isFalse()
        assertThat(canPrecomposeSection(0.02f, isSheetExpanded = false, isSheetDragActive = false)).isFalse()
        assertThat(canPrecomposeSection(0f, isSheetExpanded = true, isSheetDragActive = false)).isFalse()
    }

    @Test
    fun `content composed ahead of time stays composed while its gate is closed`() {
        assertThat(shouldComposeSectionContent(isGateOpen = false, isPrecomposed = true)).isTrue()
        assertThat(shouldComposeSectionContent(isGateOpen = true, isPrecomposed = false)).isTrue()
        // Low-RAM devices: nothing is composed until it is shown.
        assertThat(shouldComposeSectionContent(isGateOpen = false, isPrecomposed = false)).isFalse()
    }

    @Test
    fun `the gate is closed at rest and open when fully expanded`() {
        assertThat(gate(isOpen = true, fraction = 0f, isSheetExpanded = false)).isFalse()
        assertThat(gate(isOpen = false, fraction = 1f, isSheetExpanded = true)).isTrue()
        // The sheet state flips before the sheet has moved: the gate must not close then.
        assertThat(gate(isOpen = true, fraction = 0f, isSheetExpanded = true)).isTrue()
    }

    @Test
    fun `the gate opens at the appear threshold`() {
        assertThat(gate(isOpen = false, fraction = 0.5f, previousFraction = 0.4f, isSheetExpanded = true))
            .isFalse()
        assertThat(gate(isOpen = false, fraction = 0.98f, previousFraction = 0.9f, isSheetExpanded = false))
            .isTrue()
    }

    @Test
    fun `with apply on close a closed gate does not reopen on the way down`() {
        // Above the appear threshold but collapsing, and the sheet state is already "collapsed".
        assertThat(
            gate(
                isOpen = false,
                fraction = 0.985f,
                previousFraction = 0.995f,
                isSheetExpanded = false,
                applyPlaceholderDelayOnClose = true
            )
        ).isFalse()
        // The same position on the way up opens it.
        assertThat(
            gate(
                isOpen = false,
                fraction = 0.985f,
                previousFraction = 0.97f,
                isSheetExpanded = false,
                applyPlaceholderDelayOnClose = true
            )
        ).isTrue()
    }

    @Test
    fun `the gate closes at the close threshold only when apply on close is on`() {
        assertThat(
            gate(
                isOpen = true,
                fraction = 0.85f,
                previousFraction = 0.95f,
                isSheetExpanded = false,
                applyPlaceholderDelayOnClose = true
            )
        ).isFalse()
        assertThat(
            gate(
                isOpen = true,
                fraction = 0.85f,
                previousFraction = 0.95f,
                isSheetExpanded = false,
                applyPlaceholderDelayOnClose = false
            )
        ).isTrue()
        // Not yet at the threshold, or not moving down: stays open.
        assertThat(
            gate(
                isOpen = true,
                fraction = 0.95f,
                previousFraction = 0.99f,
                isSheetExpanded = false,
                applyPlaceholderDelayOnClose = true
            )
        ).isTrue()
        assertThat(
            gate(
                isOpen = true,
                fraction = 0.85f,
                previousFraction = 0.85f,
                isSheetExpanded = false,
                applyPlaceholderDelayOnClose = true
            )
        ).isTrue()
    }
}
