package com.twilighty.lmusic.presentation.components.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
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

        // The sheet's position and its expansion are two animations of one motion. For a spring
        // they must also end together, see [sheetSettleSpringThresholds].
        val translationSpec: AnimationSpec<Float>
        val fractionSpec: AnimationSpec<Float>
        if (animationSpec is SpringSpec<Float>) {
            val thresholds = sheetSettleSpringThresholds(travelPx = velocityScale)
            translationSpec = spring(
                dampingRatio = animationSpec.dampingRatio,
                stiffness = animationSpec.stiffness,
                visibilityThreshold = thresholds.translationPx
            )
            fractionSpec = spring(
                dampingRatio = animationSpec.dampingRatio,
                stiffness = animationSpec.stiffness,
                visibilityThreshold = thresholds.fraction
            )
        } else {
            translationSpec = animationSpec
            fractionSpec = animationSpec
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
                            animationSpec = translationSpec
                        )
                    }
                    launch {
                        expansionFraction.animateTo(
                            targetValue = targetFraction,
                            initialVelocity = expansionVelocityForTranslationVelocity(
                                translationVelocity = initialVelocity,
                                travelPx = velocityScale
                            ),
                            animationSpec = fractionSpec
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

/**
 * The expansion fraction's velocity (1/s) for a sheet moving at [translationVelocity] (px/s).
 *
 * The sheet expands as it moves **up**, so the two have opposite signs. The fraction used to be
 * started with the same sign: after a fling down, the sheet's top moved down while its height,
 * corner radius, fade and the nav bar first ran the other way for a few frames.
 */
internal fun expansionVelocityForTranslationVelocity(
    translationVelocity: Float,
    travelPx: Float
): Float {
    if (translationVelocity == 0f) return 0f
    return -translationVelocity / travelPx.coerceAtLeast(1f)
}

internal data class SheetSettleSpringThresholds(
    val translationPx: Float,
    val fraction: Float
)

/**
 * Thresholds at which the two springs of a settle stop, chosen so that both stop on the same frame.
 *
 * A spring ends, and snaps to its target, once it is within its threshold. With the default (0.01
 * for both) the fraction spring ended while it was still 1 % away, which is several dp of sheet
 * height, corner radius and nav bar offset: a visible tick at the end of every fling. The position
 * spring went on for most of a second with nothing left to see. Now both stop half a pixel from
 * rest, which is the same point of the same curve.
 */
internal fun sheetSettleSpringThresholds(travelPx: Float): SheetSettleSpringThresholds {
    val safeTravelPx = travelPx.coerceAtLeast(1f)
    return SheetSettleSpringThresholds(
        translationPx = SHEET_SETTLE_THRESHOLD_PX,
        fraction = SHEET_SETTLE_THRESHOLD_PX / safeTravelPx
    )
}

private const val SHEET_SETTLE_THRESHOLD_PX = 0.5f

/**
 * The velocity (px/s) the sheet keeps when a drag is released towards "expanded": the finger's, as
 * long as it points at the target and is not so fast that the spring would shoot past it.
 *
 * The release used to start a tween from standstill, so a sheet that was moving with the finger
 * stopped dead and then accelerated again.
 *
 * A critically damped spring with natural frequency w, [remainingPx] away from its target, passes
 * the target only if it starts faster than `w * remainingPx` towards it. Overshooting would lift
 * the sheet above the top of the screen, so the velocity is capped there.
 *
 * @param fingerVelocity px/s, negative = upwards (towards expanded)
 * @param remainingPx distance still to travel, 0 or more
 */
internal fun expandReleaseVelocity(
    fingerVelocity: Float,
    remainingPx: Float,
    stiffness: Float
): Float {
    if (fingerVelocity >= 0f || remainingPx <= 0f || stiffness <= 0f) return 0f
    val naturalFrequency = kotlin.math.sqrt(stiffness)
    return fingerVelocity.coerceAtLeast(-naturalFrequency * remainingPx)
}
