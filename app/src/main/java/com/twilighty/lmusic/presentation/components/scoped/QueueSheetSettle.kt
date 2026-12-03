package com.twilighty.lmusic.presentation.components.scoped

/** Upward release speed (px/s) that always opens the queue sheet. */
internal const val QUEUE_SHEET_FAST_UPWARD_VELOCITY = -520f

/** Downward release speed (px/s) that always closes the queue sheet. */
internal const val QUEUE_SHEET_FAST_DOWNWARD_VELOCITY = 700f

/** Share of the sheet's travel a slow downward drag must cover to close it. */
internal const val QUEUE_SHEET_DISMISS_TRAVEL_FRACTION = 0.12f

/**
 * Finger travel (px, downward) after which a slow drag closes the queue sheet.
 * Never smaller than the travel that opens it.
 */
internal fun queueSheetDismissTravelPx(hiddenOffset: Float, dragThresholdPx: Float): Float =
    (hiddenOffset * QUEUE_SHEET_DISMISS_TRAVEL_FRACTION).coerceAtLeast(dragThresholdPx)

/**
 * Decides where the queue sheet settles when a drag is released.
 * Returns true to open it fully, false to close it.
 *
 * Offsets are in px: 0 is fully open, [hiddenOffset] is fully closed.
 * [totalDrag] is the finger travel of the gesture and [velocity] its release speed (px/s);
 * both are negative upward.
 *
 * A fling wins. Otherwise the direction of travel decides, once it passes the open threshold
 * (upward) or the dismiss travel (downward). A drag too short for either settles on the
 * nearer end.
 */
internal fun shouldQueueSheetSettleExpanded(
    settledOffset: Float,
    hiddenOffset: Float,
    totalDrag: Float,
    velocity: Float,
    dragThresholdPx: Float
): Boolean {
    if (velocity < QUEUE_SHEET_FAST_UPWARD_VELOCITY) return true
    if (velocity > QUEUE_SHEET_FAST_DOWNWARD_VELOCITY) return false
    if (totalDrag < -dragThresholdPx) return true
    if (totalDrag > queueSheetDismissTravelPx(hiddenOffset, dragThresholdPx)) return false
    return settledOffset < hiddenOffset * 0.5f
}
