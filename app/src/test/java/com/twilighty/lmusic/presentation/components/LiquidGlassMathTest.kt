package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class LiquidGlassMathTest {

    private val tolerance = 1e-4f

    // 4 tabs in a 400 x 64 row -> 100px slots; the plain bar's insets and cap.
    private val rowWidth = 400f
    private val rowHeight = 64f
    private val count = 4
    private val insetX = 4f
    private val insetY = 6f
    private val maxWidth = 96f

    private fun lens(
        centerX: Float = 150f,
        stretch: Float = 0f,
        squash: Float = 0.4f,
        lift: Float = 0f,
        growX: Float = 0f,
        growY: Float = 0f,
        width: Float = rowWidth,
        height: Float = rowHeight,
        items: Int = count
    ) = navBarLensGeometry(
        centerX = centerX,
        rowWidth = width,
        rowHeight = height,
        itemCount = items,
        insetX = insetX,
        insetY = insetY,
        maxWidth = maxWidth,
        stretch = stretch,
        squash = squash,
        lift = lift,
        liftGrowX = growX,
        liftGrowY = growY
    )

    @Nested
    inner class Stretch {
        @Test
        fun `a still lens does not stretch`() {
            assertThat(navBarLensStretch(0f)).isEqualTo(0f)
        }

        @Test
        fun `stretch grows with speed in either direction`() {
            assertThat(navBarLensStretch(900f)).isWithin(tolerance).of(0.1f)
            assertThat(navBarLensStretch(-900f)).isWithin(tolerance).of(0.1f)
            assertThat(navBarLensStretch(450f)).isLessThan(navBarLensStretch(900f))
        }

        @Test
        fun `stretch is capped`() {
            assertThat(navBarLensStretch(50_000f)).isEqualTo(0.14f)
            assertThat(navBarLensStretch(-50_000f, velocityPerUnit = 1000f, maxStretch = 0.26f)).isEqualTo(0.26f)
        }

        @Test
        fun `bad input means no stretch`() {
            assertThat(navBarLensStretch(Float.NaN)).isEqualTo(0f)
            assertThat(navBarLensStretch(Float.POSITIVE_INFINITY)).isEqualTo(0f)
            assertThat(navBarLensStretch(500f, velocityPerUnit = 0f)).isEqualTo(0f)
            assertThat(navBarLensStretch(500f, maxStretch = 0f)).isEqualTo(0f)
        }
    }

    @Nested
    inner class Geometry {
        @Test
        fun `resting lens is the slot minus its insets, centred in the row`() {
            val g = lens()!!
            assertThat(g.width).isWithin(tolerance).of(92f)
            assertThat(g.height).isWithin(tolerance).of(52f)
            assertThat(g.centerX).isEqualTo(150f)
            assertThat(g.centerY).isWithin(tolerance).of(32f)
            assertThat(g.left).isWithin(tolerance).of(104f)
            assertThat(g.right).isWithin(tolerance).of(196f)
            assertThat(g.top).isWithin(tolerance).of(6f)
            assertThat(g.bottom).isWithin(tolerance).of(58f)
            assertThat(g.radius).isWithin(tolerance).of(26f)
        }

        @Test
        fun `wide slots are capped at the maximum width`() {
            val g = lens(items = 2)!! // 200px slots
            assertThat(g.width).isWithin(tolerance).of(maxWidth)
        }

        @Test
        fun `stretch widens and flattens, as the plain bar always did`() {
            val g = lens(stretch = 0.14f)!!
            assertThat(g.width).isWithin(tolerance).of(92f * 1.14f)
            assertThat(g.height).isWithin(tolerance).of(52f * (1f - 0.14f * 0.4f))
            // Still centred: it grows evenly on both sides.
            assertThat((g.left + g.right) / 2f).isWithin(tolerance).of(150f)
            assertThat((g.top + g.bottom) / 2f).isWithin(tolerance).of(32f)
        }

        @Test
        fun `a stronger squash flattens more`() {
            val soft = lens(stretch = 0.2f, squash = 0.4f)!!
            val hard = lens(stretch = 0.2f, squash = 0.5f)!!
            assertThat(hard.height).isLessThan(soft.height)
            assertThat(hard.width).isWithin(tolerance).of(soft.width)
        }

        @Test
        fun `lift grows the lens on every side`() {
            val g = lens(lift = 1f, growX = 5f, growY = 5f)!!
            assertThat(g.width).isWithin(tolerance).of(102f)
            assertThat(g.height).isWithin(tolerance).of(62f)
        }

        @Test
        fun `a lifted lens never grows taller than the row`() {
            val g = lens(lift = 1.5f, growX = 5f, growY = 20f)!!
            assertThat(g.height).isWithin(tolerance).of(rowHeight)
        }

        @Test
        fun `a settle overshoot below zero shrinks it a little, within limits`() {
            val rest = lens(growX = 5f, growY = 5f)!!
            val under = lens(lift = -0.2f, growX = 5f, growY = 5f)!!
            val wayUnder = lens(lift = -40f, growX = 5f, growY = 5f)!!
            assertThat(under.width).isLessThan(rest.width)
            assertThat(under.height).isLessThan(rest.height)
            // Clamped at -0.5: 92 - 5 and 52 - 5.
            assertThat(wayUnder.width).isWithin(tolerance).of(87f)
            assertThat(wayUnder.height).isWithin(tolerance).of(47f)
        }

        @Test
        fun `nothing to draw returns null`() {
            assertThat(lens(items = 0)).isNull()
            assertThat(lens(width = 0f)).isNull()
            assertThat(lens(height = 0f)).isNull()
            assertThat(lens(width = Float.NaN)).isNull()
            assertThat(lens(centerX = Float.NaN)).isNull()
            // Insets swallow the whole row.
            assertThat(lens(height = 12f)).isNull()
            // Slots narrower than the horizontal insets.
            assertThat(lens(width = 24f)).isNull()
        }

        @Test
        fun `bad stretch and lift are ignored`() {
            val g = lens(stretch = Float.NaN, lift = Float.NaN, growX = 5f, growY = 5f)!!
            assertThat(g.width).isWithin(tolerance).of(92f)
            assertThat(g.height).isWithin(tolerance).of(52f)
        }
    }

    @Nested
    inner class Press {
        @Test
        fun `released bar is at rest`() {
            assertThat(liquidPressScale(0f, -0.045f)).isEqualTo(1f)
            assertThat(liquidPressScale(0f, 0.012f)).isEqualTo(1f)
        }

        @Test
        fun `a full press squashes one axis and bulges the other`() {
            assertThat(liquidPressScale(1f, -0.045f)).isWithin(tolerance).of(0.955f)
            assertThat(liquidPressScale(1f, 0.012f)).isWithin(tolerance).of(1.012f)
        }

        @Test
        fun `a release overshoot pushes the other way`() {
            assertThat(liquidPressScale(-0.2f, -0.045f)).isGreaterThan(1f)
            assertThat(liquidPressScale(-0.2f, 0.012f)).isLessThan(1f)
        }

        @Test
        fun `scale always stays close to one`() {
            assertThat(liquidPressScale(1000f, -1f)).isEqualTo(0.9f)
            assertThat(liquidPressScale(1000f, 1f)).isEqualTo(1.1f)
            assertThat(liquidPressScale(Float.NaN, -0.045f)).isEqualTo(1f)
            assertThat(liquidPressScale(1f, Float.NaN)).isEqualTo(1f)
        }

        @Test
        fun `lift is clamped`() {
            assertThat(clampLiquidLift(0.3f)).isEqualTo(0.3f)
            assertThat(clampLiquidLift(9f)).isEqualTo(1.5f)
            assertThat(clampLiquidLift(-9f)).isEqualTo(-0.5f)
            assertThat(clampLiquidLift(Float.NaN)).isEqualTo(0f)
        }
    }

    @Nested
    inner class CornerRadius {
        @Test
        fun `a radius that fits is kept`() {
            assertThat(clampLensCornerRadius(20f, 300f, 64f)).isEqualTo(20f)
        }

        @Test
        fun `a radius is limited to half the shorter side`() {
            assertThat(clampLensCornerRadius(80f, 300f, 64f)).isEqualTo(32f)
            assertThat(clampLensCornerRadius(80f, 40f, 64f)).isEqualTo(20f)
        }

        @Test
        fun `negative or bad input gives a square corner`() {
            assertThat(clampLensCornerRadius(-5f, 300f, 64f)).isEqualTo(0f)
            assertThat(clampLensCornerRadius(Float.NaN, 300f, 64f)).isEqualTo(0f)
            assertThat(clampLensCornerRadius(20f, 0f, 64f)).isEqualTo(0f)
        }
    }

    @Nested
    inner class RimProfile {
        @Test
        fun `full strength at the edge, none at the inner side of the band`() {
            assertThat(liquidRimProfile(0f, 18f)).isWithin(tolerance).of(1f)
            assertThat(liquidRimProfile(18f, 18f)).isWithin(tolerance).of(0f)
            assertThat(liquidRimProfile(60f, 18f)).isEqualTo(0f)
        }

        @Test
        fun `the centre of the glass is left alone and the bend falls off quickly`() {
            val halfway = liquidRimProfile(9f, 18f)
            // Quarter circle: 1 - sqrt(1 - 0.25)
            assertThat(halfway).isWithin(tolerance).of(0.1339746f)
            assertThat(halfway).isLessThan(0.5f)
        }

        @Test
        fun `it only ever decreases towards the centre`() {
            var previous = Float.MAX_VALUE
            for (depth in 0..24) {
                val value = liquidRimProfile(depth.toFloat(), 18f)
                assertThat(value).isAtMost(previous)
                assertThat(value).isAtLeast(0f)
                assertThat(value).isAtMost(1f)
                previous = value
            }
        }

        @Test
        fun `outside the glass counts as the edge`() {
            assertThat(liquidRimProfile(-5f, 18f)).isWithin(tolerance).of(1f)
        }

        @Test
        fun `no band means no bend`() {
            assertThat(liquidRimProfile(3f, 0f)).isEqualTo(0f)
            assertThat(liquidRimProfile(Float.NaN, 18f)).isEqualTo(0f)
        }
    }

    @Nested
    inner class RoundRectSdf {
        // A 200 x 60 capsule: half size 100 x 30, radius 30 everywhere.
        private fun capsule(x: Float, y: Float) = liquidRoundRectSdf(x, y, 100f, 30f, 30f, 30f, 30f, 30f)

        @Test
        fun `centre is as deep as the short half side`() {
            assertThat(capsule(0f, 0f)).isWithin(tolerance).of(-30f)
        }

        @Test
        fun `points on the outline are at zero`() {
            assertThat(capsule(0f, -30f)).isWithin(tolerance).of(0f)
            assertThat(capsule(0f, 30f)).isWithin(tolerance).of(0f)
            assertThat(capsule(100f, 0f)).isWithin(tolerance).of(0f)
            assertThat(capsule(-100f, 0f)).isWithin(tolerance).of(0f)
        }

        @Test
        fun `outside is positive and measures the gap`() {
            assertThat(capsule(0f, 40f)).isWithin(tolerance).of(10f)
            assertThat(capsule(112f, 0f)).isWithin(tolerance).of(12f)
        }

        @Test
        fun `the square corner of the bounding box is outside a rounded corner`() {
            // The arc's centre is 30 in from each side, so the box corner is 30 * sqrt(2) from it.
            assertThat(capsule(100f, 30f)).isWithin(1e-3f).of(30f * 1.41421356f - 30f)
        }

        @Test
        fun `each corner uses its own radius`() {
            // Top corners rounded by 20, bottom corners square: the full-width bar.
            fun bar(x: Float, y: Float) = liquidRoundRectSdf(x, y, 100f, 30f, 20f, 20f, 0f, 0f)
            assertThat(bar(100f, 30f)).isWithin(tolerance).of(0f) // bottom right: on the outline
            assertThat(bar(-100f, 30f)).isWithin(tolerance).of(0f) // bottom left
            assertThat(bar(100f, -30f)).isGreaterThan(0f) // top right: cut off by the arc
            assertThat(bar(-100f, -30f)).isGreaterThan(0f) // top left
        }

        @Test
        fun `it is symmetric for a symmetric shape`() {
            assertThat(capsule(63f, 11f)).isWithin(tolerance).of(capsule(-63f, -11f))
            assertThat(capsule(63f, 11f)).isWithin(tolerance).of(capsule(-63f, 11f))
        }
    }

    @Nested
    inner class LensBox {
        @Test
        fun `the floating pill uses its own bounds`() {
            assertThat(liquidLensBox(300f, 64f, fullWidth = false, overhang = 36f).toList())
                .containsExactly(0f, 0f, 300f, 64f)
                .inOrder()
        }

        @Test
        fun `the full width bar keeps only its top edge inside the lens`() {
            assertThat(liquidLensBox(300f, 64f, fullWidth = true, overhang = 36f).toList())
                .containsExactly(-36f, 0f, 336f, 100f)
                .inOrder()
        }

        @Test
        fun `bad sizes collapse to an empty box`() {
            assertThat(liquidLensBox(Float.NaN, -4f, fullWidth = false, overhang = 36f).toList())
                .containsExactly(0f, 0f, 0f, 0f)
                .inOrder()
            assertThat(liquidLensBox(300f, 64f, fullWidth = true, overhang = Float.NaN).toList())
                .containsExactly(0f, 0f, 300f, 64f)
                .inOrder()
        }
    }
}
