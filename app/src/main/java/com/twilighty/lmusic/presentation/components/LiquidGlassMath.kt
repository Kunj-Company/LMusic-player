package com.twilighty.lmusic.presentation.components

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * Pure maths for the bottom bar's glass lens (the capsule behind the selected tab) and for the
 * optional "Liquid glass effects" mode. No Android or Compose types, so it runs in JVM unit tests.
 *
 * The signed-distance and rim-profile functions mirror the AGSL in LiquidGlassNavBarEffects.kt; keep
 * the two in step.
 */

/** The lens capsule, in the pixel space of the tab row. */
internal data class NavBarLensGeometry(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float
) {
    val left: Float get() = centerX - width / 2f
    val top: Float get() = centerY - height / 2f
    val right: Float get() = centerX + width / 2f
    val bottom: Float get() = centerY + height / 2f
    val radius: Float get() = min(width, height) / 2f
}

/**
 * How much the lens stretches along its direction of travel: 0 at rest, growing with speed up to
 * [maxStretch]. [velocity] is px/s; a lens moving at [velocityPerUnit] px/s would stretch by 1 (100%)
 * if it were not capped.
 */
internal fun navBarLensStretch(
    velocity: Float,
    velocityPerUnit: Float = 9000f,
    maxStretch: Float = 0.14f
): Float {
    if (!velocity.isFinite() || !(velocityPerUnit > 0f) || !(maxStretch > 0f)) return 0f
    return (abs(velocity) / velocityPerUnit).coerceAtMost(maxStretch)
}

/**
 * The lens capsule centred on [centerX] in a row of [itemCount] equal slots.
 *
 * At rest it is the slot minus [insetX]/[insetY], no wider than [maxWidth]. [stretch] (see
 * [navBarLensStretch]) widens it and flattens it by [squash] × stretch. [lift] (0 = resting, 1 = finger
 * down; it may overshoot a little either way while a spring settles) grows it by [liftGrowX] /
 * [liftGrowY] on each side, never taller than the row.
 *
 * Returns null when there is nothing to draw.
 */
internal fun navBarLensGeometry(
    centerX: Float,
    rowWidth: Float,
    rowHeight: Float,
    itemCount: Int,
    insetX: Float,
    insetY: Float,
    maxWidth: Float,
    stretch: Float,
    squash: Float = 0.4f,
    lift: Float = 0f,
    liftGrowX: Float = 0f,
    liftGrowY: Float = 0f
): NavBarLensGeometry? {
    if (itemCount <= 0 || !(rowWidth > 0f) || !(rowHeight > 0f) || !centerX.isFinite()) return null
    val slotWidth = rowWidth / itemCount
    val baseWidth = min(max(slotWidth - insetX * 2f, 0f), max(maxWidth, 0f))
    val baseHeight = max(rowHeight - insetY * 2f, 0f)
    if (!(baseWidth > 0f) || !(baseHeight > 0f)) return null
    val safeStretch = if (stretch.isFinite()) stretch.coerceIn(0f, 1f) else 0f
    val safeLift = clampLiquidLift(lift)
    val width = max(baseWidth * (1f + safeStretch) + liftGrowX * 2f * safeLift, 0f)
    val height = min(max(baseHeight * (1f - safeStretch * squash) + liftGrowY * 2f * safeLift, 0f), rowHeight)
    if (!(width > 0f) || !(height > 0f)) return null
    return NavBarLensGeometry(
        centerX = centerX,
        centerY = rowHeight / 2f,
        width = width,
        height = height
    )
}

/** Keeps a press/lift spring value in a range where a settle overshoot still looks right. */
internal fun clampLiquidLift(lift: Float): Float =
    if (lift.isFinite()) lift.coerceIn(-0.5f, 1.5f) else 0f

/**
 * Scale of the bar along one axis for a press amount ([press] 0 = released, 1 = held). [delta] is the
 * change at a full press: negative squashes, positive bulges. A release spring that overshoots below 0
 * briefly pushes the other way, which is the wobble.
 */
internal fun liquidPressScale(press: Float, delta: Float): Float {
    if (!press.isFinite() || !delta.isFinite()) return 1f
    return (1f + delta * clampLiquidLift(press)).coerceIn(0.9f, 1.1f)
}

/** A corner radius that fits a [width] × [height] box. */
internal fun clampLensCornerRadius(radius: Float, width: Float, height: Float): Float {
    if (!radius.isFinite() || !(width > 0f) || !(height > 0f)) return 0f
    return radius.coerceIn(0f, min(width, height) / 2f)
}

/**
 * How strongly the glass bends light [depth] px inside its edge, for a rim [band] px wide: 1 at the
 * edge, falling quickly (a quarter-circle profile) to 0 at the inner side of the band and beyond.
 * Points outside the glass (negative depth) count as the edge.
 */
internal fun liquidRimProfile(depth: Float, band: Float): Float {
    if (!depth.isFinite() || !(band > 0f)) return 0f
    val t = (1f - depth / band).coerceIn(0f, 1f)
    return 1f - sqrt(1f - t * t)
}

/**
 * Signed distance from point ([px], [py]), measured from the box centre with y pointing down, to a
 * rounded rectangle with half-size ([halfWidth], [halfHeight]) and one radius per corner. Negative
 * inside, 0 on the outline, positive outside.
 */
internal fun liquidRoundRectSdf(
    px: Float,
    py: Float,
    halfWidth: Float,
    halfHeight: Float,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float
): Float {
    val radius = if (px > 0f) {
        if (py > 0f) bottomRight else topRight
    } else {
        if (py > 0f) bottomLeft else topLeft
    }
    val qx = abs(px) - halfWidth + radius
    val qy = abs(py) - halfHeight + radius
    val outsideX = max(qx, 0f)
    val outsideY = max(qy, 0f)
    return min(max(qx, qy), 0f) + sqrt(outsideX * outsideX + outsideY * outsideY) - radius
}

/**
 * The box the bar's lens is computed for, as left, top, right, bottom in the bar's own pixels.
 *
 * The floating pill bends light along its whole outline. The full-width bar touches the screen's
 * sides and bottom, where a rim would only smear the screen edge, so its box is pushed [overhang] px
 * past those three sides and only the top edge refracts.
 */
internal fun liquidLensBox(width: Float, height: Float, fullWidth: Boolean, overhang: Float): FloatArray {
    val safeWidth = if (width.isFinite()) max(width, 0f) else 0f
    val safeHeight = if (height.isFinite()) max(height, 0f) else 0f
    if (!fullWidth) return floatArrayOf(0f, 0f, safeWidth, safeHeight)
    val extra = if (overhang.isFinite()) max(overhang, 0f) else 0f
    // 0f - extra, not -extra: keeps the left edge at +0 when there is no overhang.
    return floatArrayOf(0f - extra, 0f, safeWidth + extra, safeHeight + extra)
}
