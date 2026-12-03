package com.twilighty.lmusic.presentation.components.scoped

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class FullPlayerPoliciesTest {

    @Test
    fun `realtime updates run only when the player is open and uncovered`() {
        assertThat(allowsRealtimeUpdates(isSheetExpanded = true, expansionFraction = 1f, bottomSheetOpenFraction = 0f))
            .isTrue()
        // Still on its way up.
        assertThat(allowsRealtimeUpdates(isSheetExpanded = true, expansionFraction = 0.98f, bottomSheetOpenFraction = 0f))
            .isFalse()
        // Released towards collapsed: the sheet state says so before the sheet has moved.
        assertThat(allowsRealtimeUpdates(isSheetExpanded = false, expansionFraction = 1f, bottomSheetOpenFraction = 0f))
            .isFalse()
        // The queue or cast sheet covers the player.
        assertThat(allowsRealtimeUpdates(isSheetExpanded = true, expansionFraction = 1f, bottomSheetOpenFraction = 0.08f))
            .isFalse()
    }

    @Test
    fun `the full player stays composed for as long as a song is loaded`() {
        // Collapsed and at rest, but composed ahead of time: this is what makes opening cheap.
        assertThat(
            shouldRenderFullPlayer(hasSong = true, isSheetExpanded = false, expansionFraction = 0f, keepComposed = true)
        ).isTrue()
        // Not warmed up yet: composed as soon as the sheet moves or opens.
        assertThat(
            shouldRenderFullPlayer(hasSong = true, isSheetExpanded = false, expansionFraction = 0f, keepComposed = false)
        ).isFalse()
        assertThat(
            shouldRenderFullPlayer(hasSong = true, isSheetExpanded = false, expansionFraction = 0.02f, keepComposed = false)
        ).isTrue()
        assertThat(
            shouldRenderFullPlayer(hasSong = true, isSheetExpanded = true, expansionFraction = 0f, keepComposed = false)
        ).isTrue()
    }

    @Test
    fun `nothing is composed without a song`() {
        assertThat(
            shouldRenderFullPlayer(hasSong = false, isSheetExpanded = true, expansionFraction = 1f, keepComposed = true)
        ).isFalse()
    }

    @Test
    fun `back collapses the sheet only when it is open and not being dragged`() {
        assertThat(isPlayerSheetBackEnabled(showPlayerContentArea = true, isSheetExpanded = true, isDragging = false))
            .isTrue()
        assertThat(isPlayerSheetBackEnabled(showPlayerContentArea = true, isSheetExpanded = true, isDragging = true))
            .isFalse()
        assertThat(isPlayerSheetBackEnabled(showPlayerContentArea = true, isSheetExpanded = false, isDragging = false))
            .isFalse()
        assertThat(isPlayerSheetBackEnabled(showPlayerContentArea = false, isSheetExpanded = true, isDragging = false))
            .isFalse()
    }
}
