package com.twilighty.lmusic.presentation.screens

/**
 * What the Library title row shows in compact navigation mode, where the tab pill sits in the
 * title row with the watch-sync chip and the Settings gear.
 *
 * Plain numbers (dp) in and out, so it can be unit tested without Compose.
 */
internal data class LibraryCompactHeaderLayout(
    /** The "Library" title is shown before the pill. Only when the pill also fits in full. */
    val showLibraryTitle: Boolean,
    /** The widest the pill may be. The tab name ellipsizes when its ideal width is larger. */
    val pillMaxWidthDp: Float
)

internal const val LIBRARY_HEADER_HORIZONTAL_PADDING_DP = 28f // start 16 + end 12
internal const val LIBRARY_HEADER_ITEM_GAP_DP = 8f
internal const val LIBRARY_HEADER_ACTION_SIZE_DP = 44f

/**
 * @param rowWidthDp full width of the title row, padding included.
 * @param pillIdealWidthDp width of the pill showing the longest tab name in full. Pass the
 *   longest name, not the current one, so the "Library" title does not jump in and out while
 *   swiping between tabs.
 * @param libraryTitleWidthDp width of the "Library" title text.
 * @param syncChipWidthDp width of the watch-sync chip, or 0 when it is hidden.
 */
internal fun resolveLibraryCompactHeaderLayout(
    rowWidthDp: Float,
    pillIdealWidthDp: Float,
    libraryTitleWidthDp: Float,
    syncChipWidthDp: Float
): LibraryCompactHeaderLayout {
    val gap = LIBRARY_HEADER_ITEM_GAP_DP
    // Always present: the row padding and the Settings gear (rightmost) with its gap.
    val fixed = LIBRARY_HEADER_HORIZONTAL_PADDING_DP + LIBRARY_HEADER_ACTION_SIZE_DP + gap
    val chip = if (syncChipWidthDp > 0f) syncChipWidthDp + gap else 0f
    val pillArea = rowWidthDp - fixed - chip

    val showLibraryTitle = pillArea - pillIdealWidthDp - gap >= libraryTitleWidthDp
    val pillMaxWidth = if (showLibraryTitle) pillIdealWidthDp else pillArea

    return LibraryCompactHeaderLayout(
        showLibraryTitle = showLibraryTitle,
        pillMaxWidthDp = pillMaxWidth.coerceAtLeast(0f)
    )
}
