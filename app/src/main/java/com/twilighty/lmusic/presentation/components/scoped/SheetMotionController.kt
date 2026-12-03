package com.twilighty.lmusic.presentation.components.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.MutatorMutex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Centralizes sheet motion updates so animation/snap logic lives in one place.
 * This keeps behavior stable while enabling an incremental V2 rewrite.
 */
internal class SheetMotionController(
    private val translationY: Animatable<Float, AnimationVector1D>,
    private val expansionFraction: Animatable<Float, AnimationVector1D>,
    private val mutex: MutatorMutex,
    private val defaultAnimationSpec: AnimationSpec<Float>,
    private val expandedY: Float = 0f
) {
    /** The settle animation that is running now, if any (main thread only). */
    private var activeSettle: ActiveSettle? = null

    /**
     * Animates the sheet to its expanded or collapsed position.
     *
     * Returns true when nothing was started because a settle to the same position was already
     * running: the call then waits for that one. This is the drag release followed by the sheet
     * state change it causes. Restarting there replaced the release spring (which carries the
     * finger's velocity) with a tween from zero velocity, so the sheet stalled for a few frames
     * right after the finger lifted.
     */
    suspend fun animateTo(
        targetExpanded: Boolean,
        canExpand: Boolean,
        collapsedY: Float,
        animationSpec: AnimationSpec<Float> = defaultAnimationSpec,
        initialVelocity: Float = 0f
    ): Boolean {
        val targetFraction = if (canExpand && targetExpanded) 1f else 0f
        val targetY = if (targetExpanded) expandedY else collapsedY
        val velocityScale = (collapsedY - expandedY).coerceAtLeast(1f)

        if (
            translationY.value == targetY &&
            expansionFraction.value == targetFraction &&
            !translationY.isRunning &&
            !expansionFraction.isRunning
        ) {
            return false
        }

        val running = activeSettle
        if (
            running != null &&
            shouldJoinRunningSettle(
                runningTargetY = running.targetY,
                runningTargetFraction = running.targetFraction,
                requestedTargetY = targetY,
                requestedTargetFraction = targetFraction,
                requestUsesDefaultSpec = animationSpec === defaultAnimationSpec,
                requestInitialVelocity = initialVelocity
            )
        ) {
            // An interrupted settle ends this call the way an interrupted animation of its own
            // would: with a cancellation, so the caller's follow-up effects do not run.
            if (!running.finished.await()) {
                throw CancellationException("The sheet settle was interrupted")
            }
            return true
        }

        mutex.mutate {
            val settle = ActiveSettle(targetY = targetY, targetFraction = targetFraction)
            activeSettle = settle
            var ranToTheEnd = false
            try {
                coroutineScope {
                    launch {
                        translationY.animateTo(
                            targetValue = targetY,
                            initialVelocity = initialVelocity,
                            animationSpec = animationSpec
                        )
                    }
                    launch {
                        expansionFraction.animateTo(
                            targetValue = targetFraction,
                            initialVelocity = initialVelocity / velocityScale,
                            animationSpec = animationSpec
                        )
                    }
                }
                ranToTheEnd = true
            } finally {
                if (activeSettle === settle) activeSettle = null
                settle.finished.complete(ranToTheEnd)
            }
        }
        return false
    }

    suspend fun stop() {
        translationY.stop()
        expansionFraction.stop()
    }

    suspend fun snapTo(translationYValue: Float, expansionFractionValue: Float) {
        mutex.mutate {
            translationY.snapTo(translationYValue)
            expansionFraction.snapTo(expansionFractionValue)
        }
    }

    suspend fun snapCollapsed(collapsedY: Float) {
        snapTo(
            translationYValue = collapsedY,
            expansionFractionValue = 0f
        )
    }

    suspend fun syncToExpansion(collapsedY: Float) {
        val adjustedY = collapsedY + (expandedY - collapsedY) * expansionFraction.value
        if (translationY.value == adjustedY && !translationY.isRunning) return
        mutex.mutate {
            translationY.snapTo(adjustedY)
        }
    }
}

private class ActiveSettle(
    val targetY: Float,
    val targetFraction: Float
) {
    /** Completes with false when the settle was replaced before it finished. */
    val finished = CompletableDeferred<Boolean>()
}

/**
 * True when a request to settle the sheet should wait for the settle that is already running
 * instead of replacing it: same destination, and the request brings no spec or velocity of its own.
 */
internal fun shouldJoinRunningSettle(
    runningTargetY: Float,
    runningTargetFraction: Float,
    requestedTargetY: Float,
    requestedTargetFraction: Float,
    requestUsesDefaultSpec: Boolean,
    requestInitialVelocity: Float
): Boolean =
    requestUsesDefaultSpec &&
        requestInitialVelocity == 0f &&
        runningTargetY == requestedTargetY &&
        runningTargetFraction == requestedTargetFraction
