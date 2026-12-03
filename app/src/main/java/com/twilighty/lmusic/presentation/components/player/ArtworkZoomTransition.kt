package com.twilighty.lmusic.presentation.components.player

import kotlin.math.abs

/**
 * Pure rules for the full player's zoom-and-blur song change (`CarouselStyle.ZOOM_BLUR`): no
 * Compose, no Android, so they run in JVM tests. The drawing is in `ZoomBlurArtwork.kt`.
 *
 * Like an iPhone app closing and opening: on a song change the old cover shrinks, blurs and fades
 * out, and the new one grows from slightly smaller, going from blurred to sharp. The direction
 * (+1 next, -1 previous) only adds a small sideways drift. Blur exists only while a transition or
 * a drag runs; at rest the cover has no render effect.
 *
 * Swiping the cover sideways drags it (damped) and starts blurring it; past
 * [ZoomBlurSpec.SWIPE_COMMIT_FRACTION] of the cover width, or with a fast enough fling, it changes
 * the song through the same next/previous path as the buttons (so shuffle and repeat apply);
 * otherwise it springs back.
 */
internal object ZoomBlurSpec {
    const val OUT_MS = 280
    const val IN_DELAY_MS = 60
    const val IN_MS = 380
    const val OUT_END_SCALE = 0.86f
    const val IN_START_SCALE = 0.9f
    const val MAX_BLUR_DP = 28f
    /** Sideways drift of each layer, as a fraction of the cover width. */
    const val DRIFT_FRACTION = 0.08f

    /** The cover moves this fraction of the finger's distance. */
    const val DRAG_RESISTANCE = 0.55f
    /** Finger distance (fraction of the cover width) that changes the song on release. */
    const val SWIPE_COMMIT_FRACTION = 0.28f
    /** Fling speed, in cover widths per second, that changes the song whatever the distance. */
    const val SWIPE_COMMIT_VELOCITY = 1.6f
    /** While dragging, the cover shrinks and blurs up to these at the commit distance. */
    const val DRAG_MIN_SCALE = 0.94f
    const val DRAG_MAX_BLUR_DP = 10f

    /** How long a committed swipe waits for the song to change before springing back. */
    const val COMMIT_WAIT_MS = 900L

    /** Title and artist: blur and scale used for their in/out. */
    const val TEXT_MAX_BLUR_DP = 12f
    const val TEXT_OUT_SCALE = 0.94f
    const val TEXT_IN_SCALE = 0.96f
}

private fun clamp01(value: Float) = value.coerceIn(0f, 1f)

// ---- Song-change layers. `progress` is that layer's eased 0..1 progress. ----

internal fun zoomOutgoingScale(progress: Float): Float =
    1f + (ZoomBlurSpec.OUT_END_SCALE - 1f) * clamp01(progress)

internal fun zoomOutgoingAlpha(progress: Float): Float = 1f - clamp01(progress)

internal fun zoomOutgoingBlurDp(progress: Float): Float = ZoomBlurSpec.MAX_BLUR_DP * clamp01(progress)

/** Sideways drift of the old cover in widths: it leaves against the direction of travel. */
internal fun zoomOutgoingDrift(progress: Float, direction: Int): Float =
    -direction.sign() * ZoomBlurSpec.DRIFT_FRACTION * clamp01(progress)

internal fun zoomIncomingScale(progress: Float): Float =
    ZoomBlurSpec.IN_START_SCALE + (1f - ZoomBlurSpec.IN_START_SCALE) * clamp01(progress)

internal fun zoomIncomingAlpha(progress: Float): Float = clamp01(progress)

internal fun zoomIncomingBlurDp(progress: Float): Float =
    ZoomBlurSpec.MAX_BLUR_DP * (1f - clamp01(progress))

/** Sideways drift of the new cover in widths: it arrives from the side the song came from. */
internal fun zoomIncomingDrift(progress: Float, direction: Int): Float =
    direction.sign() * ZoomBlurSpec.DRIFT_FRACTION * (1f - clamp01(progress))

private fun Int.sign(): Float = when {
    this > 0 -> 1f
    this < 0 -> -1f
    else -> 0f
}

// ---- Swipe ----

/** How far a drag of [dragPx] is towards changing the song (0..1). */
internal fun swipeProgress(dragPx: Float, coverWidthPx: Float): Float {
    if (coverWidthPx <= 0f) return 0f
    return clamp01(abs(dragPx) / (coverWidthPx * ZoomBlurSpec.SWIPE_COMMIT_FRACTION))
}

internal fun swipeDragScale(progress: Float): Float =
    1f + (ZoomBlurSpec.DRAG_MIN_SCALE - 1f) * clamp01(progress)

internal fun swipeDragBlurDp(progress: Float): Float = ZoomBlurSpec.DRAG_MAX_BLUR_DP * clamp01(progress)

/**
 * What a released swipe does: +1 next song (finger moved left), -1 previous (moved right),
 * 0 spring back. A fling against the drag direction cancels it.
 *
 * @param dragPx finger travel, negative to the left.
 * @param velocityPxPerSec release speed, negative to the left.
 */
internal fun swipeReleaseDirection(dragPx: Float, velocityPxPerSec: Float, coverWidthPx: Float): Int {
    if (coverWidthPx <= 0f) return 0
    val farEnough = abs(dragPx) >= coverWidthPx * ZoomBlurSpec.SWIPE_COMMIT_FRACTION
    val fastEnough = abs(velocityPxPerSec) >= coverWidthPx * ZoomBlurSpec.SWIPE_COMMIT_VELOCITY
    val flungBack = velocityPxPerSec != 0f && dragPx != 0f &&
        (velocityPxPerSec > 0f) != (dragPx > 0f) &&
        abs(velocityPxPerSec) >= coverWidthPx * ZoomBlurSpec.SWIPE_COMMIT_VELOCITY / 2f
    val towards = when {
        fastEnough -> velocityPxPerSec
        farEnough && !flungBack -> dragPx
        else -> 0f
    }
    return when {
        towards < 0f -> 1
        towards > 0f -> -1
        else -> 0
    }
}

// ---- Direction of a song change ----

/**
 * Which way the song moved in the queue: +1 forwards (next), -1 backwards, 0 unknown (first song,
 * a jump, a new queue). Wrapping from the last song to the first (repeat all) counts as forwards and
 * the other way round as backwards. The queue is kept in play order (shuffle reorders it), so these
 * are the player's real neighbours.
 */
internal fun songChangeDirection(fromIndex: Int, toIndex: Int, queueSize: Int): Int {
    if (queueSize <= 1 || fromIndex !in 0 until queueSize || toIndex !in 0 until queueSize) return 0
    if (fromIndex == toIndex) return 0
    if (queueSize > 2) {
        if (fromIndex == queueSize - 1 && toIndex == 0) return 1
        if (fromIndex == 0 && toIndex == queueSize - 1) return -1
    }
    return when (toIndex - fromIndex) {
        1 -> 1
        -1 -> -1
        else -> 0
    }
}
