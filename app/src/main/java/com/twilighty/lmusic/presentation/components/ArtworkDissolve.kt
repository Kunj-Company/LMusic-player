package com.twilighty.lmusic.presentation.components

/**
 * Pure rules for the full player's artwork blur dissolve (no Compose, no Android), so they run in
 * JVM tests. The drawing lives in `AlbumCarouselSelection.kt`.
 *
 * A song change that did not come from swiping the carousel jumps the pager to the new page and
 * dissolves between two layers inside each visible cover:
 *  - outgoing (the old cover): blur 0 → 24dp, alpha 1 → 0, scale 1 → 0.96
 *  - incoming (the new cover): blur 24dp → 0, alpha 0 → 1, scale 1.04 → 1, starting slightly later
 */
internal object ArtworkDissolveSpec {
    /** Time the outgoing cover takes to blur away. */
    const val OUTGOING_MS = 300
    /** The incoming cover starts this long after the outgoing one. */
    const val INCOMING_DELAY_MS = 70
    /** Time the incoming cover takes to sharpen. Delay + this = 420 ms in total. */
    const val INCOMING_MS = 350
    const val MAX_BLUR_DP = 24f
    const val OUTGOING_END_SCALE = 0.96f
    const val INCOMING_START_SCALE = 1.04f
    /** Longest wait for the incoming cover to load before dissolving to its placeholder. */
    const val IMAGE_WAIT_MS = 600L
}

// ---- Layer values. `progress` is the eased 0..1 progress of that layer. ----

internal fun outgoingArtworkAlpha(progress: Float): Float = 1f - progress.coerceIn(0f, 1f)

internal fun outgoingArtworkBlurDp(progress: Float): Float =
    ArtworkDissolveSpec.MAX_BLUR_DP * progress.coerceIn(0f, 1f)

internal fun outgoingArtworkScale(progress: Float): Float =
    1f + (ArtworkDissolveSpec.OUTGOING_END_SCALE - 1f) * progress.coerceIn(0f, 1f)

internal fun incomingArtworkAlpha(progress: Float): Float = progress.coerceIn(0f, 1f)

internal fun incomingArtworkBlurDp(progress: Float): Float =
    ArtworkDissolveSpec.MAX_BLUR_DP * (1f - progress.coerceIn(0f, 1f))

internal fun incomingArtworkScale(progress: Float): Float =
    ArtworkDissolveSpec.INCOMING_START_SCALE +
        (1f - ArtworkDissolveSpec.INCOMING_START_SCALE) * progress.coerceIn(0f, 1f)

// ---- How the pager catches up with the player ----

internal enum class ArtworkPageSync {
    /** The pager already shows the page (the user swiped there): no second animation. */
    NONE,
    /** Move to the page instantly. */
    JUMP,
    /** Move to the page instantly under a blur dissolve. */
    DISSOLVE
}

/**
 * @param sameSongMoved the playing song only moved to another queue index (reorder, shuffle).
 * @param visible the full player is on screen.
 * @param reduceMotion the system animator duration scale is 0.
 */
internal fun decideArtworkPageSync(
    currentPage: Int,
    targetPage: Int,
    sameSongMoved: Boolean,
    visible: Boolean,
    reduceMotion: Boolean
): ArtworkPageSync = when {
    currentPage == targetPage -> ArtworkPageSync.NONE
    sameSongMoved || !visible || reduceMotion -> ArtworkPageSync.JUMP
    else -> ArtworkPageSync.DISSOLVE
}

/**
 * True when a carousel settle should tell the player to play the settled page.
 *
 * Only a real scroll counts ([scrollObserved]), and only when it ended on a page the carousel was
 * not already put on ([lastSyncedPage]: the page of the last settle or programmatic jump). This
 * keeps a collector restart, or the wait for a cover to load, from sending the player back to the
 * old song while the pager has not caught up yet.
 */
internal fun settleSelectsSong(
    scrollObserved: Boolean,
    settledPage: Int,
    lastSyncedPage: Int,
    currentSongPage: Int
): Boolean = scrollObserved && settledPage != lastSyncedPage && settledPage != currentSongPage

// ---- Starting, and retargeting on rapid skips ----

internal data class ArtworkDissolveStart(
    /**
     * True: keep the cover that is already fading out as the outgoing layer and drop the half-shown
     * intermediate cover. False: whatever the pager shows now becomes the outgoing layer.
     */
    val keepOutgoing: Boolean,
    /** Progress the outgoing layer starts from. */
    val outgoingProgress: Float,
    val outgoingDurationMs: Int,
    val incomingDelayMs: Int
)

/**
 * Plans a dissolve to a new cover. Transitions never queue: when one is still running
 * ([inFlight]) it is replaced, and the outgoing layer is whichever cover is more visible at that
 * moment, continuing from its current look:
 *  - the old cover still dominates → it stays the outgoing layer where it is, and the intermediate
 *    cover (barely visible) is dropped;
 *  - the intermediate cover dominates → it becomes the outgoing layer at the alpha and blur it
 *    already has (outgoing progress = 1 - its incoming progress).
 */
internal fun planArtworkDissolve(
    inFlight: Boolean,
    outgoingProgress: Float,
    incomingProgress: Float
): ArtworkDissolveStart {
    if (!inFlight) {
        return ArtworkDissolveStart(
            keepOutgoing = false,
            outgoingProgress = 0f,
            outgoingDurationMs = ArtworkDissolveSpec.OUTGOING_MS,
            incomingDelayMs = ArtworkDissolveSpec.INCOMING_DELAY_MS
        )
    }
    val out = outgoingProgress.coerceIn(0f, 1f)
    val incoming = incomingProgress.coerceIn(0f, 1f)
    val keepOutgoing = outgoingArtworkAlpha(out) > incomingArtworkAlpha(incoming)
    val start = if (keepOutgoing) out else 1f - incoming
    return ArtworkDissolveStart(
        keepOutgoing = keepOutgoing,
        outgoingProgress = start,
        outgoingDurationMs = remainingOutgoingMs(start),
        // Something is already fading, so the new cover starts straight away.
        incomingDelayMs = 0
    )
}

internal fun remainingOutgoingMs(outgoingProgress: Float): Int =
    (ArtworkDissolveSpec.OUTGOING_MS * (1f - outgoingProgress.coerceIn(0f, 1f))).toInt().coerceAtLeast(1)

/**
 * The queue index whose cover fades out inside the item at [itemIndex]: the cover that sat in the
 * same slot before the pager jumped from [anchorPage] to [targetPage]. Peek styles show two or
 * three covers, and each one dissolves from the cover it replaces.
 */
internal fun outgoingArtworkIndex(itemIndex: Int, targetPage: Int, anchorPage: Int): Int =
    anchorPage + (itemIndex - targetPage)
