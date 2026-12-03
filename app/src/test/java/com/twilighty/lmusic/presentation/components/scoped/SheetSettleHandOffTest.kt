package com.twilighty.lmusic.presentation.components.scoped

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class SheetSettleHandOffTest {

    private val collapsedY = 1800f

    private fun join(
        runningTargetY: Float = collapsedY,
        runningTargetFraction: Float = 0f,
        requestedTargetY: Float = collapsedY,
        requestedTargetFraction: Float = 0f,
        requestUsesDefaultSpec: Boolean = true,
        requestInitialVelocity: Float = 0f
    ) = shouldJoinRunningSettle(
        runningTargetY = runningTargetY,
        runningTargetFraction = runningTargetFraction,
        requestedTargetY = requestedTargetY,
        requestedTargetFraction = requestedTargetFraction,
        requestUsesDefaultSpec = requestUsesDefaultSpec,
        requestInitialVelocity = requestInitialVelocity
    )

    @Test
    fun `the state change after a drag release keeps the release spring`() {
        // Release spring is heading to collapsed; the sheet state then asks for collapsed too.
        assertThat(join()).isTrue()
    }

    @Test
    fun `a request for the other position replaces the running settle`() {
        assertThat(join(requestedTargetY = 0f, requestedTargetFraction = 1f)).isFalse()
    }

    @Test
    fun `a new collapsed position replaces the running settle`() {
        assertThat(join(requestedTargetY = collapsedY - 120f)).isFalse()
    }

    @Test
    fun `a request that cannot expand is not the same settle as one that can`() {
        assertThat(
            join(
                runningTargetY = 0f,
                runningTargetFraction = 1f,
                requestedTargetY = 0f,
                requestedTargetFraction = 0f
            )
        ).isFalse()
    }

    @Test
    fun `a request with its own spec or velocity always starts`() {
        // The drag release itself: its spring must win over a tween that is already running.
        assertThat(join(requestUsesDefaultSpec = false, requestInitialVelocity = 2400f)).isFalse()
        assertThat(join(requestUsesDefaultSpec = false)).isFalse()
        assertThat(join(requestInitialVelocity = 2400f)).isFalse()
    }
}
