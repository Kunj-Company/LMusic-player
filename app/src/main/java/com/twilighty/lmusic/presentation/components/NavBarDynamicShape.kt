package com.twilighty.lmusic.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.flow.collectLatest
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * The radius the bottom bar's top corners head for while the player sheet expands by
 * [expansionFraction] (0 = mini player, 1 = full player).
 *
 * The floating bar squares up to the mini player above it (12dp) and rounds to 26dp over the first
 * fifth of the sheet's travel; the full-width bar goes from the user's radius to 26dp over all of it.
 */
internal fun navBarTopCornerRadiusTarget(
    isFullWidth: Boolean,
    showPlayerContentArea: Boolean,
    navBarCornerRadius: Dp,
    expansionFraction: Float
): Dp {
    if (isFullWidth) return lerp(navBarCornerRadius, NavBarExpandedTopRadius, expansionFraction)
    if (!showPlayerContentArea) return navBarCornerRadius
    return if (expansionFraction < 0.2f) {
        lerp(NavBarUnderMiniPlayerTopRadius, NavBarExpandedTopRadius, (expansionFraction / 0.2f).coerceIn(0f, 1f))
    } else {
        NavBarExpandedTopRadius
    }
}

private val NavBarUnderMiniPlayerTopRadius = 12.dp
private val NavBarExpandedTopRadius = 26.dp

private val NavBarTopCornerRadiusSpring = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
    visibilityThreshold = Dp.VisibilityThreshold
)

/**
 * The bar's top corner radius, following [targetProvider] with the same spring as before, for
 * reading in the draw phase.
 *
 * This was an `animateDpAsState` whose target and value were both read in composition. While the
 * player sheet moved they changed on every frame, so the whole bottom bar was recomposed each frame
 * (a new shape, a new glass modifier chain, the tab row's parameters). Here the target is watched
 * from an effect and the value is only read where the shape is turned into an outline.
 */
@Composable
internal fun rememberNavBarTopCornerRadiusProvider(targetProvider: () -> Dp): () -> Dp {
    val latestTargetProvider by rememberUpdatedState(targetProvider)
    val radius = remember {
        Animatable(
            initialValue = Snapshot.withoutReadObservation { targetProvider() },
            typeConverter = Dp.VectorConverter,
            visibilityThreshold = Dp.VisibilityThreshold
        )
    }
    LaunchedEffect(radius) {
        snapshotFlow { latestTargetProvider() }
            .collectLatest { target ->
                if (target != radius.targetValue) {
                    radius.animateTo(target, NavBarTopCornerRadiusSpring)
                }
            }
    }
    return remember(radius) { { radius.value } }
}

/**
 * The bottom bar's smooth-cornered shape with radii read when the outline is built.
 *
 * `clip`, `shadow`, `background`, `Surface` and `drawWithCache` all build the outline inside an
 * observed block, so a radius that changes re-runs only that block: no recomposition, and the same
 * outline as an [AbsoluteSmoothCornerShape] created with those radii.
 */
internal class NavBarDynamicShape(
    private val topRadiusProvider: () -> Dp,
    private val bottomRadiusProvider: () -> Dp
) : Shape {
    // The bar asks for the same outline several times a frame (shadow, clip, surface, rim).
    private var cachedOutline: Outline? = null
    private var cachedTopRadius = Dp.Unspecified
    private var cachedBottomRadius = Dp.Unspecified
    private var cachedSize = Size.Unspecified
    private var cachedLayoutDirection: LayoutDirection? = null
    private var cachedDensity = Float.NaN
    private var cachedFontScale = Float.NaN

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val topRadius = topRadiusProvider().nonNegative()
        val bottomRadius = bottomRadiusProvider().nonNegative()
        cachedOutline?.let { cached ->
            if (
                topRadius == cachedTopRadius &&
                bottomRadius == cachedBottomRadius &&
                size == cachedSize &&
                layoutDirection == cachedLayoutDirection &&
                density.density == cachedDensity &&
                density.fontScale == cachedFontScale
            ) {
                return cached
            }
        }
        val outline = AbsoluteSmoothCornerShape(
            cornerRadiusTL = topRadius,
            smoothnessAsPercentBR = 60,
            cornerRadiusTR = topRadius,
            smoothnessAsPercentTL = 60,
            cornerRadiusBL = bottomRadius,
            smoothnessAsPercentTR = 60,
            cornerRadiusBR = bottomRadius,
            smoothnessAsPercentBL = 60
        ).createOutline(size, layoutDirection, density)
        cachedOutline = outline
        cachedTopRadius = topRadius
        cachedBottomRadius = bottomRadius
        cachedSize = size
        cachedLayoutDirection = layoutDirection
        cachedDensity = density.density
        cachedFontScale = density.fontScale
        return outline
    }
}

private fun Dp.nonNegative(): Dp = takeIf { it.value.isFinite() && it.value > 0f } ?: 0.dp
