package com.twilighty.lmusic.presentation.components

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class PlayerSheetMotionLogicTest {

    @Test
    fun `the floating bar rounds its top corners over the first fifth of the sheet's travel`() {
        fun radius(fraction: Float) = navBarTopCornerRadiusTarget(
            isFullWidth = false,
            showPlayerContentArea = true,
            navBarCornerRadius = 32.dp,
            expansionFraction = fraction
        )

        assertThat(radius(0f)).isEqualTo(12.dp)
        assertThat(radius(0.1f).value).isWithin(1e-3f).of(19f)
        assertThat(radius(0.2f)).isEqualTo(26.dp)
        // From there on the bar only slides away: the radius no longer changes.
        assertThat(radius(0.6f)).isEqualTo(26.dp)
        assertThat(radius(1f)).isEqualTo(26.dp)
    }

    @Test
    fun `without a song the floating bar keeps the user's radius`() {
        val radius = navBarTopCornerRadiusTarget(
            isFullWidth = false,
            showPlayerContentArea = false,
            navBarCornerRadius = 32.dp,
            expansionFraction = 0.5f
        )
        assertThat(radius).isEqualTo(32.dp)
    }

    @Test
    fun `the full-width bar goes from the user's radius to the expanded one over the whole travel`() {
        fun radius(fraction: Float) = navBarTopCornerRadiusTarget(
            isFullWidth = true,
            showPlayerContentArea = true,
            navBarCornerRadius = 10.dp,
            expansionFraction = fraction
        )

        assertThat(radius(0f)).isEqualTo(10.dp)
        assertThat(radius(0.5f).value).isWithin(1e-3f).of(18f)
        assertThat(radius(1f)).isEqualTo(26.dp)
    }

    @Test
    fun `the full player is centred in the growing sheet area`() {
        // Sheet area smaller than the full player (while the sheet moves): centred, so negative.
        assertThat(fullPlayerCenteredOffsetPx(available = 1016, content = 1080)).isEqualTo(-32)
        assertThat(fullPlayerCenteredOffsetPx(available = 176, content = 2200)).isEqualTo(-1012)
        // Sheet open: same size, no offset.
        assertThat(fullPlayerCenteredOffsetPx(available = 1080, content = 1080)).isEqualTo(0)
        // Odd differences round towards zero, like the framework's own centring.
        assertThat(fullPlayerCenteredOffsetPx(available = 1075, content = 1080)).isEqualTo(-2)
    }

    @Test
    fun `the scrolling title starts when the sheet is open and stops when it is closed`() {
        assertThat(onDemandMarqueeSignal(1f)).isEqualTo(OnDemandMarqueeSignal.START)
        assertThat(onDemandMarqueeSignal(0f)).isEqualTo(OnDemandMarqueeSignal.STOP)
        // While the sheet moves nothing is swapped, in either direction.
        assertThat(onDemandMarqueeSignal(0.995f)).isEqualTo(OnDemandMarqueeSignal.HOLD)
        assertThat(onDemandMarqueeSignal(0.5f)).isEqualTo(OnDemandMarqueeSignal.HOLD)
        assertThat(onDemandMarqueeSignal(0.01f)).isEqualTo(OnDemandMarqueeSignal.HOLD)
    }
}
