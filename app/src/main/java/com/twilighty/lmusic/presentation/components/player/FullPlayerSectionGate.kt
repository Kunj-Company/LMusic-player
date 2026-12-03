package com.twilighty.lmusic.presentation.components.player

import android.app.ActivityManager
import android.content.Context

/**
 * Rules for the four full player sections (cover, title, progress, controls).
 *
 * Two things are decided separately:
 *  - **shown**: the "gate". While it is closed the section shows its placeholder; when it opens the
 *    real content fades in. Settings › Experimental › Player loading experiments picks when.
 *  - **composed**: building the real content is the expensive part. It used to happen when the gate
 *    opened, which is on the first frames of the expand animation. Now it happens once, while the
 *    sheet rests collapsed, one section at a time, and the result is kept (hidden) while a song is
 *    loaded. Opening the gate then only starts a fade.
 */

/** Wait after the sheet came to rest before the first section is composed. */
internal const val SECTION_PRECOMPOSE_FIRST_DELAY_MS = 120L

/** Gap between two sections, so each one gets frames of its own. */
internal const val SECTION_PRECOMPOSE_STAGGER_MS = 90L

/** Order in which the sections are composed ahead of time. */
internal const val SECTION_ORDER_ALBUM = 0
internal const val SECTION_ORDER_METADATA = 1
internal const val SECTION_ORDER_PROGRESS = 2
internal const val SECTION_ORDER_CONTROLS = 3

internal fun sectionPrecomposeDelayMs(order: Int): Long =
    SECTION_PRECOMPOSE_FIRST_DELAY_MS + order.coerceAtLeast(0) * SECTION_PRECOMPOSE_STAGGER_MS

/**
 * True while the sheet rests collapsed with no finger on it: the only time a hidden section may be
 * composed, because nothing is moving that the work could delay.
 */
internal fun canPrecomposeSection(
    expansionFraction: Float,
    isSheetExpanded: Boolean,
    isSheetDragActive: Boolean
): Boolean = !isSheetExpanded && !isSheetDragActive && expansionFraction <= 0.001f

/** The real content is in the composition when it is shown, or was composed ahead of time. */
internal fun shouldComposeSectionContent(isGateOpen: Boolean, isPrecomposed: Boolean): Boolean =
    isGateOpen || isPrecomposed

/**
 * The gate for the "Threshold" trigger: the next value after a frame of the sheet's motion.
 *
 * @param fraction the sheet's expansion now, [previousFraction] on the frame before (both 0..1)
 * @param appearThreshold expansion at which the content appears while opening
 * @param closeThreshold expansion at which the placeholder returns while closing (only with
 *   [applyPlaceholderDelayOnClose])
 */
internal fun nextThresholdGateOpen(
    isOpen: Boolean,
    fraction: Float,
    previousFraction: Float,
    isSheetExpanded: Boolean,
    appearThreshold: Float,
    closeThreshold: Float,
    applyPlaceholderDelayOnClose: Boolean
): Boolean {
    val effectiveFraction = if (isSheetExpanded && fraction >= 0.985f) 1f else fraction
    val isCollapsing = fraction < previousFraction - 0.001f
    val isExpanding = fraction > previousFraction + 0.001f
    return when {
        effectiveFraction <= 0.001f && !isSheetExpanded -> false
        isSheetExpanded && effectiveFraction >= 0.985f -> true
        isOpen -> !(applyPlaceholderDelayOnClose && isCollapsing && effectiveFraction <= closeThreshold)
        else -> effectiveFraction >= appearThreshold &&
            (!applyPlaceholderDelayOnClose || isExpanding || isSheetExpanded)
    }
}

/** Devices that report low RAM skip composing ahead of time and keep the sections lazy. */
internal fun isLowRamDevice(context: Context): Boolean =
    (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
