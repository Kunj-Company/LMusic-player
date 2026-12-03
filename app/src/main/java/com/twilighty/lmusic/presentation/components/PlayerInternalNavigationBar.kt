package com.twilighty.lmusic.presentation.components

import com.twilighty.lmusic.presentation.navigation.navigateToTopLevelSafely

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.toSize
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twilighty.lmusic.BottomNavItem
import com.twilighty.lmusic.data.preferences.NavBarStyle
import com.twilighty.lmusic.presentation.components.scoped.CustomNavigationBarItem
import com.twilighty.lmusic.presentation.navigation.Screen
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val NavBarContentHeight = 64.dp // Icon + small label
internal val NavBarCompactContentHeight = 56.dp // Icons only
internal val NavBarContentHeightFullWidth = NavBarContentHeight // Altura del contenido de la barra de navegación en modo completo
// Some OEM freeform/floating-window modes can report a bottom inset close to the whole window height.
internal val MaxNavigationBarBottomInset = 96.dp

internal fun sanitizeNavigationBarBottomInset(systemNavBarInset: Dp): Dp {
    if (!systemNavBarInset.value.isFinite()) return 0.dp
    return systemNavBarInset.coerceIn(0.dp, MaxNavigationBarBottomInset)
}

internal fun calculatePlayerSheetCollapsedTargetY(
    containerHeightPx: Float,
    collapsedContentHeightPx: Float,
    bottomMarginPx: Float,
    bottomSpacerPx: Float
): Float {
    val safeContainerHeightPx = containerHeightPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeCollapsedContentHeightPx = collapsedContentHeightPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeBottomMarginPx = bottomMarginPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeBottomSpacerPx = bottomSpacerPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val maxTargetY = (safeContainerHeightPx - safeCollapsedContentHeightPx).coerceAtLeast(0f)

    return (safeContainerHeightPx - safeCollapsedContentHeightPx - safeBottomMarginPx - safeBottomSpacerPx)
        .coerceIn(0f, maxTargetY)
}

internal fun resolveNavBarContentHeight(compactMode: Boolean): Dp =
    if (compactMode) NavBarCompactContentHeight else NavBarContentHeight

internal fun resolveNavBarSurfaceHeight(
    navBarStyle: String,
    systemNavBarInset: Dp,
    compactMode: Boolean
): Dp {
    val contentHeight = resolveNavBarContentHeight(compactMode)
    return if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        contentHeight + systemNavBarInset
    } else {
        contentHeight
    }
}

internal fun resolveNavBarOccupiedHeight(
    systemNavBarInset: Dp,
    compactMode: Boolean
): Dp = resolveNavBarContentHeight(compactMode) + systemNavBarInset

// ---- Liquid glass ---------------------------------------------------------------------------

/** Blur applied to the content behind the bar. */
internal val LiquidGlassBlurRadius = 24.dp
/** Gap between the glass lens and its tab slot. */
internal val LiquidGlassLensInsetX = 4.dp
internal val LiquidGlassLensInsetY = 6.dp
internal val LiquidGlassLensMaxWidth = 96.dp
/** Shadow under the floating pill (none for the full-width bar). */
internal val LiquidGlassNavBarShadowElevation = 10.dp

@Immutable
internal data class LiquidGlassNavBarColors(
    /** Behind the blurred content, in case a screen leaves transparent areas. */
    val background: Color,
    /** Tint over the blurred content. */
    val tint: Color,
    /** Used instead of the blur when blur is unavailable. */
    val fallbackTint: Color,
    /** Top-lit rim: [borderTop] at the top edge fading to [borderBottom]. */
    val borderTop: Color,
    val borderBottom: Color,
    /** Soft sheen over the top half of the glass. */
    val innerHighlight: Color,
    val shadow: Color,
    val lensFill: Color,
    val lensBorderTop: Color,
    val lensBorderBottom: Color,
    val selectedContent: Color,
    val unselectedContent: Color,
)

@Composable
internal fun rememberLiquidGlassNavBarColors(): LiquidGlassNavBarColors {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    return remember(scheme.surface, scheme.surfaceContainer, scheme.onSurface, scheme.primary, isDark) {
        if (isDark) {
            LiquidGlassNavBarColors(
                background = scheme.surface,
                tint = scheme.surfaceContainer.copy(alpha = 0.6f),
                fallbackTint = scheme.surfaceContainer.copy(alpha = 0.94f),
                borderTop = Color.White.copy(alpha = 0.35f),
                borderBottom = Color.White.copy(alpha = 0.05f),
                innerHighlight = Color.White.copy(alpha = 0.07f),
                shadow = Color.Black.copy(alpha = 0.5f),
                lensFill = Color.White.copy(alpha = 0.12f),
                lensBorderTop = Color.White.copy(alpha = 0.32f),
                lensBorderBottom = Color.White.copy(alpha = 0.04f),
                selectedContent = scheme.primary,
                unselectedContent = scheme.onSurface.copy(alpha = 0.82f),
            )
        } else {
            LiquidGlassNavBarColors(
                background = scheme.surface,
                tint = scheme.surface.copy(alpha = 0.7f),
                fallbackTint = scheme.surface.copy(alpha = 0.96f),
                borderTop = Color.White.copy(alpha = 0.9f),
                borderBottom = Color.Black.copy(alpha = 0.06f),
                innerHighlight = Color.White.copy(alpha = 0.35f),
                shadow = Color.Black.copy(alpha = 0.22f),
                lensFill = scheme.onSurface.copy(alpha = 0.07f),
                lensBorderTop = Color.White.copy(alpha = 0.9f),
                lensBorderBottom = Color.Black.copy(alpha = 0.05f),
                selectedContent = scheme.primary,
                unselectedContent = scheme.onSurface.copy(alpha = 0.78f),
            )
        }
    }
}

/**
 * Apple-style "liquid glass" for the bottom bar: a soft shadow (floating pill only), the content
 * behind blurred through [hazeState] and tinted, a sheen over the top half and a 1dp top-lit rim.
 * The full-width bar only shows the rim along its top edge. Without [hazeState] (or where Haze can't
 * blur) it falls back to a nearly opaque tint.
 *
 * Nothing here animates on its own; it only redraws when the content behind it changes.
 */
internal fun Modifier.liquidGlassNavBar(
    shape: Shape,
    hazeState: HazeState?,
    colors: LiquidGlassNavBarColors,
    fullWidth: Boolean,
    shadowElevation: Dp = LiquidGlassNavBarShadowElevation,
    liquidGlass: LiquidGlassNavBarState? = null,
): Modifier {
    // Liquid glass effects: the bar squishes under a finger. The full-width bar squishes towards the
    // screen's bottom edge so no gap opens under it.
    val squished = if (liquidGlass != null && liquidGlass.motion) {
        graphicsLayer {
            transformOrigin = if (fullWidth) TransformOrigin(0.5f, 1f) else TransformOrigin.Center
            liquidGlass.applyBarSquish(this)
        }
    } else {
        this
    }
    // With liquid glass effects the refractive backdrop inside the bar (LiquidGlassNavBarBackdrop)
    // paints the blur and the sheen, so they are skipped here.
    val refractive = liquidGlass != null && hazeState != null
    val shadowed = if (!fullWidth && shadowElevation > 0.dp) {
        squished.shadow(
            elevation = shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = colors.shadow,
            spotColor = colors.shadow
        )
    } else {
        squished
    }
    val glass = if (refractive) {
        Modifier
    } else if (hazeState != null) {
        Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = colors.background,
                tints = listOf(HazeTint(colors.tint)),
                blurRadius = LiquidGlassBlurRadius,
                noiseFactor = 0.04f,
                fallbackTint = HazeTint(colors.fallbackTint)
            )
        )
    } else {
        Modifier.background(colors.fallbackTint)
    }
    return shadowed
        .clip(shape)
        .then(glass)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            // The stroke is centred on the outline and half of it is clipped, leaving 1dp inside.
            val stroke = Stroke(width = 2.dp.toPx())
            val rimBrush = if (fullWidth) {
                Brush.verticalGradient(
                    0f to colors.borderTop,
                    1f to Color.Transparent,
                    startY = 0f,
                    endY = minOf(size.height, 18.dp.toPx()).coerceAtLeast(1f)
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(colors.borderTop, colors.borderBottom),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f)
                )
            }
            val sheenBrush = Brush.verticalGradient(
                0f to colors.innerHighlight,
                1f to Color.Transparent,
                startY = 0f,
                endY = (size.height * 0.55f).coerceAtLeast(1f)
            )
            onDrawWithContent {
                if (!refractive) drawOutline(outline, sheenBrush)
                drawContent()
                drawOutline(outline, rimBrush, style = stroke)
            }
        }
}

/** Horizontal fling speed on the bar that steps one tab even without crossing into it. */
internal val NavBarFlingVelocityThreshold = 700.dp // per second

/**
 * State of the bar's glass lens (the capsule behind the selected tab) and of the drag gesture. The
 * lens position and alpha are [Animatable]s read in the draw phase; [active] and [hoverIndex] are
 * composition state that only change on start/end and when the finger crosses into another tab.
 * Outside a drag the lens springs to the selected tab ([syncToSelection]); during a drag it follows
 * the finger.
 */
@Stable
private class NavBarDragController(private val scope: CoroutineScope) {
    var active by mutableStateOf(false)
        private set
    var hoverIndex by mutableIntStateOf(-1)
        private set
    var startIndex: Int = -1
        private set
    val pillX = Animatable(0f)
    val pillAlpha = Animatable(0f)

    // Not state: only read in the draw phase, which always runs after layout.
    var containerCoordinates: LayoutCoordinates? = null
    var indicatorCoordinates: LayoutCoordinates? = null

    /** Whether a tab is selected; when false the lens fades out after a drag. Set from composition. */
    var hasSelection: Boolean = false

    /** Liquid glass effects with motion: looser springs, so the lens trails the finger and overshoots. */
    var liquidMotion: Boolean = false

    private var dragging = false
    private var lastSyncedWidth = -1f
    private var followJob: Job? = null
    private var settleJob: Job? = null
    private var alphaJob: Job? = null

    fun indicatorCenterY(): Float? {
        val container = containerCoordinates ?: return null
        val indicator = indicatorCoordinates ?: return null
        if (!container.isAttached || !indicator.isAttached) return null
        return runCatching {
            container.localPositionOf(indicator, Offset(0f, indicator.size.height / 2f)).y
        }.getOrNull()
    }

    fun start(startIndex: Int, startX: Float, fadeIn: Boolean) {
        dragging = true
        this.startIndex = startIndex
        hoverIndex = startIndex
        active = true
        settleJob?.cancel()
        followJob?.cancel()
        alphaJob?.cancel()
        // With a selection the lens is already on (or springing to) the selected tab: leave it there
        // and let the follow spring pick it up, so it never jumps.
        if (fadeIn || pillAlpha.value <= 0f) {
            followJob = scope.launch { pillX.snapTo(startX) }
        }
        alphaJob = scope.launch {
            if (fadeIn) pillAlpha.animateTo(1f, tween(120)) else pillAlpha.snapTo(1f)
        }
    }

    /**
     * Moves the lens to the selected tab's centre ([targetX], null = no selected tab). Springs between
     * tabs; snaps on first show and when the row width changes (rotation, style switch).
     */
    fun syncToSelection(targetX: Float?, rowWidth: Float) {
        if (dragging) return
        if (targetX == null) {
            if (!active) {
                alphaJob?.cancel()
                alphaJob = scope.launch { pillAlpha.animateTo(0f, tween(durationMillis = 160)) }
            }
            return
        }
        val snap = pillAlpha.value <= 0f || rowWidth != lastSyncedWidth
        lastSyncedWidth = rowWidth
        followJob?.cancel()
        settleJob?.cancel()
        settleJob = scope.launch {
            if (snap) pillX.snapTo(targetX) else pillX.animateTo(targetX, if (liquidMotion) LiquidSelectSpring else SelectSpring)
        }
        if (pillAlpha.value < 1f) {
            alphaJob?.cancel()
            alphaJob = scope.launch { pillAlpha.animateTo(1f, tween(durationMillis = 140)) }
        }
    }

    fun move(trackX: Float, index: Int, haptics: LMusicHaptics) {
        if (!dragging) return
        if (index >= 0 && index != hoverIndex) {
            hoverIndex = index
            haptics.selection()
        }
        // animateTo cancels the previous follow animation, keeping one spring in flight.
        followJob = scope.launch { pillX.animateTo(trackX, if (liquidMotion) LiquidFollowSpring else FollowSpring) }
    }

    fun release(target: Int, targetX: Float) {
        dragging = false
        hoverIndex = target
        settle(targetX)
    }

    fun cancel(backX: Float?) {
        dragging = false
        hoverIndex = startIndex
        if (backX == null) {
            followJob?.cancel()
            finish()
        } else {
            settle(backX)
        }
    }

    private fun settle(targetX: Float) {
        followJob?.cancel()
        settleJob?.cancel()
        settleJob = scope.launch {
            try {
                pillX.animateTo(targetX, if (liquidMotion) LiquidSettleSpring else SettleSpring)
            } finally {
                if (!dragging) finish()
            }
        }
    }

    private fun finish() {
        active = false
        // The lens stays on the selected tab; only fade it when nothing is selected.
        if (!hasSelection) {
            alphaJob?.cancel()
            alphaJob = scope.launch { pillAlpha.animateTo(0f, tween(durationMillis = 180, delayMillis = 60)) }
        }
    }

    private companion object {
        val FollowSpring = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
        val SettleSpring = spring<Float>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
        // Slight overshoot so the lens reads as liquid when it moves between tabs.
        val SelectSpring = spring<Float>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
        // Liquid glass effects: a lazier follow builds up speed (and so stretch); a soft settle overshoots.
        val LiquidFollowSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 320f)
        val LiquidSettleSpring = spring<Float>(dampingRatio = 0.55f, stiffness = 260f)
        val LiquidSelectSpring = spring<Float>(dampingRatio = 0.58f, stiffness = 240f)
    }
}

/**
 * Waits for a horizontal drag on the bar. Taps and vertical movement are left untouched (nothing is
 * consumed until horizontal touch slop is passed), so item clicks, the Search double tap and any
 * vertical gesture above us keep working. Once horizontal, the moves are consumed, which cancels the
 * pending tap on the item under the finger.
 */
private suspend fun PointerInputScope.detectNavBarHorizontalDrag(
    enabled: () -> Boolean,
    onStart: (downX: Float, x: Float) -> Unit,
    onMove: (x: Float) -> Unit,
    onEnd: (velocityX: Float) -> Unit,
    onCancel: () -> Unit
) {
    awaitEachGesture {
        // Items consume the down for their click, so don't require it to be unconsumed.
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!enabled()) return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        val pointerId = down.id
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var totalX = 0f
        var totalY = 0f

        // Slop phase: decide between tap (up), vertical (leave alone) and horizontal drag.
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId } ?: return@awaitEachGesture
            if (!change.pressed || change.isConsumed) return@awaitEachGesture
            tracker.addPosition(change.uptimeMillis, change.position)
            val delta = change.positionChange()
            totalX += delta.x
            totalY += delta.y
            if (abs(totalY) > slop && abs(totalY) >= abs(totalX)) return@awaitEachGesture
            if (abs(totalX) > slop) {
                change.consume()
                onStart(down.position.x, change.position.x)
                break
            }
        }

        // Drag phase.
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId }
            if (change == null) {
                onCancel()
                return@awaitEachGesture
            }
            if (!change.pressed) {
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                val velocityX = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
                onEnd(velocityX)
                return@awaitEachGesture
            }
            if (change.isConsumed) {
                onCancel()
                return@awaitEachGesture
            }
            tracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            onMove(change.position.x)
        }
    }
}

@Composable
private fun PlayerInternalNavigationItemsRow(
    navController: NavHostController,
    navItems: ImmutableList<BottomNavItem>,
    currentRoute: String?,
    modifier: Modifier = Modifier,
    navBarStyle: String,
    compactMode: Boolean,
    bottomBarPadding: Dp,
    onSearchIconDoubleTap: () -> Unit,
    liquidGlass: LiquidGlassNavBarState? = null
) {
    val navBarInsetPadding = sanitizeNavigationBarBottomInset(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    )
    // Maintain invariant: bottomBarPadding + innerRowPadding = the sanitized system nav bar inset.
    // This prevents nav items from appearing behind the gesture bar during style transitions,
    // e.g. FULL_WIDTH→DEFAULT where bottomBarPadding starts at 0 and animates to systemNavBarInset.
    val innerRowPadding = (navBarInsetPadding - bottomBarPadding).coerceAtLeast(0.dp)
    val latestCurrentRoute by rememberUpdatedState(currentRoute)
    val latestOnSearchIconDoubleTap by rememberUpdatedState(onSearchIconDoubleTap)
    val latestNavigationEnabled by rememberUpdatedState(currentRoute != null)

    val haptics = LocalLMusicHaptics.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dragScope = rememberCoroutineScope()
    val drag = remember(dragScope) { NavBarDragController(dragScope) }
    val selectedIndex = navItems.indexOfFirst { currentRoute != null && it.screen.route == currentRoute }
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestNavItems by rememberUpdatedState(navItems)
    val latestNavController by rememberUpdatedState(navController)
    var lastSearchTapTimestamp by remember { mutableLongStateOf(0L) }
    val density = LocalDensity.current
    val glassColors = rememberLiquidGlassNavBarColors()
    val lensInsetXPx = with(density) { LiquidGlassLensInsetX.toPx() }
    val lensInsetYPx = with(density) { LiquidGlassLensInsetY.toPx() }
    val lensMaxWidthPx = with(density) { LiquidGlassLensMaxWidth.toPx() }
    val lensStrokePx = with(density) { 1.dp.toPx() }
    val itemCount = navItems.size
    var rowWidthPx by remember { mutableIntStateOf(0) }

    drag.hasSelection = selectedIndex >= 0
    val liquidMotion = liquidGlass != null && liquidGlass.motion
    drag.liquidMotion = liquidMotion
    if (liquidGlass != null) {
        // Hands the lens springs to the refractive backdrop, which bends the page inside the lens.
        DisposableEffect(liquidGlass, drag, itemCount) {
            liquidGlass.attachDroplet(drag.pillX, drag.pillAlpha, itemCount)
            onDispose { liquidGlass.detachDroplet(drag.pillX) }
        }
    }
    LaunchedEffect(selectedIndex, rowWidthPx, itemCount, isRtl) {
        val width = rowWidthPx.toFloat()
        if (width <= 0f || itemCount <= 0) return@LaunchedEffect
        val target = if (selectedIndex >= 0) navBarSlotCenterX(selectedIndex, width, itemCount, isRtl) else null
        drag.syncToSelection(target, width)
    }

    val rowModifier = if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        modifier
            .fillMaxWidth()
            .padding(top = 0.dp, bottom = innerRowPadding, start = 12.dp, end = 12.dp)
    } else {
        modifier
            .padding(start = 10.dp, end = 10.dp, bottom = innerRowPadding)
            .fillMaxWidth()
    }
    Row(
        modifier = rowModifier
            .onGloballyPositioned {
                drag.containerCoordinates = it
                if (liquidGlass != null) {
                    val bounds = Rect(it.positionInParent(), it.size.toSize())
                    if (bounds != liquidGlass.rowBounds) liquidGlass.rowBounds = bounds
                }
            }
            .onSizeChanged { rowWidthPx = it.width }
            // Glass lens behind the selected (or dragged-over) tab. Reads Animatables in the draw
            // phase only, so moving it never recomposes the bar (only crossing into a new tab does).
            .drawBehind {
                val alpha = drag.pillAlpha.value
                if (alpha <= 0f || itemCount <= 0) return@drawBehind
                val lens = if (liquidGlass != null) {
                    // Lifts under a finger and stretches more; the same geometry feeds the shader.
                    liquidGlass.dropletGeometry(
                        centerX = drag.pillX.value,
                        velocity = drag.pillX.velocity,
                        rowWidth = size.width,
                        rowHeight = size.height,
                        count = itemCount,
                        density = this
                    )
                } else {
                    navBarLensGeometry(
                        centerX = drag.pillX.value,
                        rowWidth = size.width,
                        rowHeight = size.height,
                        itemCount = itemCount,
                        insetX = lensInsetXPx,
                        insetY = lensInsetYPx,
                        maxWidth = lensMaxWidthPx,
                        // Stretch a little along the direction of travel while the lens moves.
                        stretch = navBarLensStretch(drag.pillX.velocity)
                    )
                }
                if (lens == null) return@drawBehind
                val lensWidth = lens.width
                val lensHeight = lens.height
                val left = lens.left
                val top = lens.top
                val radius = lensHeight / 2f
                drawRoundRect(
                    color = glassColors.lensFill,
                    topLeft = Offset(left, top),
                    size = Size(lensWidth, lensHeight),
                    cornerRadius = CornerRadius(radius, radius),
                    alpha = alpha
                )
                val inset = lensStrokePx / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(glassColors.lensBorderTop, glassColors.lensBorderBottom),
                        startY = top,
                        endY = top + lensHeight
                    ),
                    topLeft = Offset(left + inset, top + inset),
                    size = Size(lensWidth - lensStrokePx, lensHeight - lensStrokePx),
                    cornerRadius = CornerRadius(radius - inset, radius - inset),
                    alpha = alpha,
                    style = Stroke(width = lensStrokePx)
                )
            }
            .then(
                if (liquidGlass != null && liquidMotion) {
                    // Liquid glass effects: any finger on the bar squishes it and lifts the lens.
                    // Only observes; nothing is consumed, so taps and the drag below are untouched.
                    Modifier.pointerInput(liquidGlass) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            liquidGlass.onPress()
                            try {
                                do {
                                    val event = awaitPointerEvent()
                                } while (event.changes.any { it.pressed })
                            } finally {
                                liquidGlass.onRelease()
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
            .pointerInput(navItems.size, isRtl) {
                val count = navItems.size
                val flingThresholdPx = NavBarFlingVelocityThreshold.toPx()
                detectNavBarHorizontalDrag(
                    enabled = { latestNavigationEnabled && count > 0 },
                    onStart = { downX, x ->
                        val width = size.width.toFloat()
                        val start = latestSelectedIndex.takeIf { it >= 0 }
                            ?: navBarIndexAt(downX, width, count, isRtl)
                        val startX = if (latestSelectedIndex >= 0) {
                            navBarSlotCenterX(start, width, count, isRtl)
                        } else {
                            navBarPillTrackX(downX, width, count)
                        }
                        drag.start(startIndex = start, startX = startX, fadeIn = latestSelectedIndex < 0)
                        lastSearchTapTimestamp = 0L
                        drag.move(
                            navBarPillTrackX(x, width, count),
                            navBarIndexAt(x, width, count, isRtl),
                            haptics
                        )
                    },
                    onMove = { x ->
                        val width = size.width.toFloat()
                        drag.move(
                            navBarPillTrackX(x, width, count),
                            navBarIndexAt(x, width, count, isRtl),
                            haptics
                        )
                    },
                    onEnd = { velocityX ->
                        val width = size.width.toFloat()
                        val target = resolveNavBarDragTarget(
                            startIndex = drag.startIndex,
                            hoverIndex = drag.hoverIndex,
                            velocityX = velocityX,
                            flingThresholdPx = flingThresholdPx,
                            count = count,
                            isRtl = isRtl
                        )
                        if (target < 0) {
                            drag.cancel(navBarSlotCenterX(latestSelectedIndex.coerceAtLeast(0), width, count, isRtl))
                            return@detectNavBarHorizontalDrag
                        }
                        if (target != drag.hoverIndex) {
                            // A fling stepped to a tab the finger never reached: tick for it too.
                            haptics.selection()
                        }
                        drag.release(target, navBarSlotCenterX(target, width, count, isRtl))
                        lastSearchTapTimestamp = 0L
                        val items = latestNavItems
                        if (target != latestSelectedIndex && target in items.indices) {
                            latestNavController.navigateToTopLevelSafely(items[target].screen.route)
                        }
                    },
                    onCancel = {
                        val width = size.width.toFloat()
                        val back = latestSelectedIndex
                        if (back >= 0) {
                            drag.cancel(navBarSlotCenterX(back, width, count, isRtl))
                        } else {
                            drag.cancel(null)
                        }
                    }
                )
            },
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val scope = rememberCoroutineScope()
        val dragActive = drag.active
        val dragHover = drag.hoverIndex
        navItems.forEachIndexed { index, item ->
            val isSelected = currentRoute != null && currentRoute == item.screen.route
            // While dragging, the tab under the finger takes the selected look (changes per tab only).
            val isHighlighted = if (dragActive) index == dragHover else isSelected
            val selectedColor = glassColors.selectedContent
            val unselectedColor = glassColors.unselectedContent

            val iconPainterResId = if (isHighlighted && item.selectedIconResId != null && item.selectedIconResId != 0) {
                item.selectedIconResId
            } else {
                item.iconResId
            }
            val iconLambda: @Composable () -> Unit = remember(iconPainterResId, item.label) {
                {
                    Icon(
                        painter = painterResource(id = iconPainterResId),
                        contentDescription = item.label
                    )
                }
            }
            val selectedIconLambda: @Composable () -> Unit = remember(iconPainterResId, item.label) {
                {
                    Icon(
                        painter = painterResource(id = iconPainterResId),
                        contentDescription = item.label
                    )
                }
            }
            val labelLambda: (@Composable () -> Unit)? = if (compactMode) {
                null
            } else {
                remember(item.label) {
                    { Text(item.label) }
                }
            }
            val onClickLambda: () -> Unit = remember(item.screen.route, navController, scope) {
                click@{
                    if (!latestNavigationEnabled) {
                        lastSearchTapTimestamp = 0L
                        return@click
                    }

                    val itemRoute = item.screen.route
                    val isSearchTab = itemRoute == Screen.Search.route
                    val isAlreadySelected = latestCurrentRoute == itemRoute
                    if (!isAlreadySelected) {
                        com.twilighty.lmusic.presentation.haptics.LMusicHaptics.get().selection()
                    }

                    if (isSearchTab) {
                        val now = SystemClock.elapsedRealtime()
                        val isDoubleTap = now - lastSearchTapTimestamp <= 350L
                        lastSearchTapTimestamp = now

                        if (!isAlreadySelected) {
                            if (!navController.navigateToTopLevelSafely(itemRoute)) {
                                lastSearchTapTimestamp = 0L
                                return@click
                            }
                        }

                        if (isDoubleTap) {
                            lastSearchTapTimestamp = 0L
                            if (isAlreadySelected) {
                                latestOnSearchIconDoubleTap()
                            } else {
                                scope.launch {
                                    delay(160L)
                                    latestOnSearchIconDoubleTap()
                                }
                            }
                        }
                    } else if (!isAlreadySelected) {
                        lastSearchTapTimestamp = 0L
                        navController.navigateToTopLevelSafely(itemRoute)
                    } else {
                        lastSearchTapTimestamp = 0L
                    }
                }
            }
            val itemInteraction = remember { MutableInteractionSource() }
            val itemModifier = if (liquidMotion) {
                // Liquid glass effects: the icon dips under the finger and springs back.
                val itemPressed by itemInteraction.collectIsPressedAsState()
                val itemPressScale by animateFloatAsState(
                    targetValue = if (itemPressed) 0.86f else 1f,
                    animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
                    label = "NavItemPressScale"
                )
                Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = itemPressScale
                        scaleY = itemPressScale
                    }
            } else {
                Modifier.weight(1f)
            }
            CustomNavigationBarItem(
                modifier = itemModifier,
                interactionSource = itemInteraction,
                selected = isHighlighted,
                onClick = onClickLambda,
                enabled = currentRoute != null,
                compactMode = compactMode,
                icon = iconLambda,
                selectedIcon = selectedIconLambda,
                label = labelLambda,
                contentDescription = item.label,
                alwaysShowLabel = true,
                selectedIconColor = selectedColor,
                unselectedIconColor = unselectedColor,
                selectedTextColor = selectedColor,
                unselectedTextColor = unselectedColor,
                indicatorColor = Color.Transparent,
                // The bar's shared glass lens marks the selected tab instead of a per-item pill.
                showIndicator = false,
                onIndicatorPositioned = if (index == 0) {
                    { coords -> drag.indicatorCoordinates = coords }
                } else {
                    null
                }
            )
        }
    }
}

/**
 * The bottom bar's tab row. With [liquidGlass] (Settings › Appearance › Liquid glass effects, see
 * LiquidGlassNavBarEffects.kt) and a [hazeState] it also draws the refractive backdrop behind the
 * tabs; [topCornerRadiusProvider] / [bottomCornerRadiusProvider] are the bar's corners, which shape
 * that lens. They are read in the lens layer's block, so a corner that animates (the player sheet
 * opening) does not recompose the tab row.
 * Without them it is the plain row and the caller's glass modifier paints the bar.
 */
@Composable
internal fun PlayerInternalNavigationBar(
    navController: NavHostController,
    navItems: ImmutableList<BottomNavItem>,
    currentRoute: String?,
    modifier: Modifier = Modifier,
    navBarStyle: String,
    compactMode: Boolean,
    bottomBarPadding: Dp = 0.dp,
    onSearchIconDoubleTap: () -> Unit = {},
    liquidGlass: LiquidGlassNavBarState? = null,
    hazeState: HazeState? = null,
    topCornerRadiusProvider: () -> Dp = { 0.dp },
    bottomCornerRadiusProvider: () -> Dp = { 0.dp }
) {
    if (liquidGlass != null && hazeState != null) {
        Box(modifier = modifier) {
            LiquidGlassNavBarBackdrop(
                state = liquidGlass,
                hazeState = hazeState,
                colors = rememberLiquidGlassNavBarColors(),
                fullWidth = navBarStyle == NavBarStyle.FULL_WIDTH,
                topCornerRadiusProvider = topCornerRadiusProvider,
                bottomCornerRadiusProvider = bottomCornerRadiusProvider,
                modifier = Modifier.matchParentSize()
            )
            PlayerInternalNavigationItemsRow(
                navController = navController,
                navItems = navItems,
                currentRoute = currentRoute,
                navBarStyle = navBarStyle,
                compactMode = compactMode,
                bottomBarPadding = bottomBarPadding,
                onSearchIconDoubleTap = onSearchIconDoubleTap,
                liquidGlass = liquidGlass,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        PlayerInternalNavigationItemsRow(
            navController = navController,
            navItems = navItems,
            currentRoute = currentRoute,
            navBarStyle = navBarStyle,
            compactMode = compactMode,
            bottomBarPadding = bottomBarPadding,
            onSearchIconDoubleTap = onSearchIconDoubleTap,
            modifier = modifier
        )
    }
}
