package com.twilighty.lmusic.presentation.components.scoped

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.sqrt

class SheetSettleMotionTest {

    @Test
    fun `the sheet expands as it moves up, so the two velocities have opposite signs`() {
        // Fling down (collapsing): the expansion must shrink.
        assertThat(expansionVelocityForTranslationVelocity(translationVelocity = 3000f, travelPx = 2000f))
            .isWithin(1e-6f).of(-1.5f)
        // Fling up (expanding): the expansion must grow.
        assertThat(expansionVelocityForTranslationVelocity(translationVelocity = -1000f, travelPx = 2000f))
            .isWithin(1e-6f).of(0.5f)
        assertThat(expansionVelocityForTranslationVelocity(translationVelocity = 0f, travelPx = 2000f))
            .isEqualTo(0f)
    }

    @Test
    fun `a sheet with no travel does not divide by zero`() {
        assertThat(expansionVelocityForTranslationVelocity(translationVelocity = 500f, travelPx = 0f))
            .isWithin(1e-6f).of(-500f)
    }

    @Test
    fun `both springs of a settle stop at the same point of the motion`() {
        val travelPx = 2000f
        val thresholds = sheetSettleSpringThresholds(travelPx)

        // The fraction's threshold is the position's threshold expressed as a share of the travel.
        assertThat(thresholds.fraction * travelPx).isWithin(1e-4f).of(thresholds.translationPx)
        // Under a pixel: the final snap cannot be seen (the default left 1 % of the travel).
        assertThat(thresholds.translationPx).isAtMost(1f)
        assertThat(thresholds.fraction).isLessThan(0.01f)
    }

    @Test
    fun `thresholds stay finite when the travel is not known yet`() {
        val thresholds = sheetSettleSpringThresholds(travelPx = 0f)
        assertThat(thresholds.fraction).isWithin(1e-6f).of(thresholds.translationPx)
    }

    @Test
    fun `an expand release keeps the finger's upward speed`() {
        val stiffness = EXPAND_RELEASE_SPRING_STIFFNESS
        assertThat(expandReleaseVelocity(fingerVelocity = -500f, remainingPx = 800f, stiffness = stiffness))
            .isEqualTo(-500f)
    }

    @Test
    fun `an expand release is capped where the spring would pass the top`() {
        val stiffness = EXPAND_RELEASE_SPRING_STIFFNESS
        val cap = -sqrt(stiffness) * 100f

        val velocity = expandReleaseVelocity(fingerVelocity = -9000f, remainingPx = 100f, stiffness = stiffness)

        assertThat(velocity).isWithin(1e-3f).of(cap)
        assertThat(velocity).isGreaterThan(-9000f)
    }

    @Test
    fun `an expand release ignores a finger that moves away from the target`() {
        val stiffness = EXPAND_RELEASE_SPRING_STIFFNESS
        // Moving down, already at (or dragged past) the top, or standing still.
        assertThat(expandReleaseVelocity(fingerVelocity = 700f, remainingPx = 400f, stiffness = stiffness))
            .isEqualTo(0f)
        assertThat(expandReleaseVelocity(fingerVelocity = -700f, remainingPx = 0f, stiffness = stiffness))
            .isEqualTo(0f)
        assertThat(expandReleaseVelocity(fingerVelocity = -700f, remainingPx = -30f, stiffness = stiffness))
            .isEqualTo(0f)
        assertThat(expandReleaseVelocity(fingerVelocity = 0f, remainingPx = 400f, stiffness = stiffness))
            .isEqualTo(0f)
    }
}
