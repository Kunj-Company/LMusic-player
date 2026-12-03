package com.twilighty.lmusic.presentation.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.presentation.components.OptimizedAlbumArt
import com.twilighty.lmusic.presentation.components.awaitArtworkInMemory
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The full player's cover in the zoom-and-blur style (rules and numbers in ArtworkZoomTransition.kt).
 *
 * One cover, no pager. A song change (swipe, buttons, auto-advance, notification) draws the old
 * cover above the new one for one transition: the old one shrinks, blurs and fades, the new one
 * grows in from blurred to sharp. Every animated value is read in a graphicsLayer block, so the
 * transition and drags redraw without recomposing, and the blur render effect is removed as soon as
 * they end: steady playback has no effect and no animation.
 *
 * @param songChangeDirection +1 when [song] is the one after the previous song, -1 before, 0 other.
 * @param onSwipe asks for the next (+1) or previous (-1) song like the buttons do; returns false
 *   when no song change will follow (e.g. previous only restarts the song), so the cover springs back.
 * @param visibleProvider the full player is on screen; otherwise song changes swap instantly.
 * @param prefetchUris covers to decode ahead (the previous and next songs).
 */
@Composable
internal fun ZoomBlurArtwork(
    song: Song,
    songChangeDirection: Int,
    targetSize: Size,
    swipeEnabled: Boolean,
    onSwipe: (direction: Int) -> Boolean,
    onAlbumClick: (Song) -> Unit,
    onAlbumDoubleTap: ((Song) -> Unit)?,
    visibleProvider: () -> Boolean,
    prefetchActiveProvider: () -> Boolean,
    prefetchUris: List<String?>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalLMusicHaptics.current
    val scope = rememberCoroutineScope()
    val shape = remember { RoundedCornerShape(20.dp) } // Yuyu r20 artwork

    // Cover offset from the finger (already damped), in px. Written per drag event, read only in
    // the layer blocks below.
    var dragPx by remember { mutableFloatStateOf(0f) }
    var springBackJob by remember { mutableStateOf<Job?>(null) }

    // Song-change transition. At rest: no outgoing song, incoming progress 1.
    var outgoingSong by remember { mutableStateOf<Song?>(null) }
    var transitionDirection by remember { mutableIntStateOf(0) }
    // Drag offset the outgoing cover had when the song changed, so a committed swipe carries on
    // from where the finger left it.
    var outgoingStartDragPx by remember { mutableFloatStateOf(0f) }
    val outProgress = remember { Animatable(1f) }
    val inProgress = remember { Animatable(1f) }
    var reduceMotion by remember { mutableStateOf(isSystemAnimationOff(context)) }
    val shownSong = remember { arrayOf(song) }

    val latestVisible by rememberUpdatedState(visibleProvider)
    val latestDirection by rememberUpdatedState(songChangeDirection)
    val latestOnSwipe by rememberUpdatedState(onSwipe)

    LaunchedEffect(song.id) {
        val previous = shownSong[0]
        shownSong[0] = song
        springBackJob?.cancel()
        if (previous.id == song.id) return@LaunchedEffect
        reduceMotion = isSystemAnimationOff(context)
        val animateChange = latestVisible() && !reduceMotion
        if (!animateChange) {
            outgoingSong = null
            dragPx = 0f
            outProgress.snapTo(1f)
            inProgress.snapTo(1f)
            return@LaunchedEffect
        }
        // A quick second skip: the cover that was still arriving leaves from how far it got
        // instead of popping back to fully visible.
        val outStart = 1f - inProgress.value
        outgoingStartDragPx = dragPx
        dragPx = 0f
        transitionDirection = latestDirection
        outgoingSong = previous
        outProgress.snapTo(outStart)
        inProgress.snapTo(0f)
        try {
            coroutineScope {
                launch {
                    outProgress.animateTo(
                        1f,
                        tween(
                            (ZoomBlurSpec.OUT_MS * (1f - outStart)).toInt().coerceAtLeast(1),
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                launch {
                    inProgress.animateTo(
                        1f,
                        tween(
                            ZoomBlurSpec.IN_MS,
                            delayMillis = ZoomBlurSpec.IN_DELAY_MS,
                            easing = LinearOutSlowInEasing
                        )
                    )
                }
            }
        } finally {
            // A newer song restarts this effect; the next run replaces the outgoing cover.
            if (shownSong[0].id == song.id) outgoingSong = null
        }
    }

    // Decode the neighbours' covers ahead so the incoming cover is ready when the song changes.
    LaunchedEffect(prefetchUris) {
        androidx.compose.runtime.snapshotFlow { prefetchActiveProvider() }
            .collect { active ->
                if (active) prefetchUris.forEach { awaitArtworkInMemory(context, it, targetSize) }
            }
    }

    fun springBack() {
        springBackJob?.cancel()
        springBackJob = scope.launch {
            animate(
                initialValue = dragPx,
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { value, _ -> dragPx = value }
        }
    }

    val swipeModifier = if (swipeEnabled) {
        Modifier.pointerInput(Unit) {
            val tracker = VelocityTracker()
            var fingerPx = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    springBackJob?.cancel()
                    tracker.resetTracking()
                    fingerPx = dragPx / ZoomBlurSpec.DRAG_RESISTANCE
                },
                onDragEnd = {
                    val velocity = tracker.calculateVelocity().x
                    val direction = swipeReleaseDirection(fingerPx, velocity, size.width.toFloat())
                    if (direction != 0 && latestOnSwipe(direction)) {
                        haptics.skip()
                        // The song change takes the cover from here; if it never comes, return.
                        springBackJob = scope.launch {
                            delay(ZoomBlurSpec.COMMIT_WAIT_MS)
                            springBack()
                        }
                    } else {
                        springBack()
                    }
                },
                onDragCancel = { springBack() }
            ) { change, amount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                fingerPx += amount
                dragPx = fingerPx * ZoomBlurSpec.DRAG_RESISTANCE
            }
        }
    } else {
        Modifier
    }

    val tapModifier = if (onAlbumDoubleTap != null) {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { if (song.albumId != -1L) onAlbumClick(song) },
            onDoubleClick = { onAlbumDoubleTap(song) }
        )
    } else {
        Modifier.clickable(
            enabled = song.albumId != -1L,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { onAlbumClick(song) }
        )
    }

    Box(modifier.then(swipeModifier)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = inProgress.value
                    val drag = dragPx
                    val dragProgress = if (reduceMotion) 0f else swipeProgress(drag, size.width)
                    val scale = zoomIncomingScale(progress) * swipeDragScale(dragProgress)
                    scaleX = scale
                    scaleY = scale
                    alpha = zoomIncomingAlpha(progress)
                    translationX = drag +
                        zoomIncomingDrift(progress, transitionDirection) * size.width
                    applyBlur(zoomIncomingBlurDp(progress) + swipeDragBlurDp(dragProgress))
                    this.shape = shape
                    clip = true
                }
                .then(tapModifier)
        ) {
            CoverImage(song = song, targetSize = targetSize)
        }
        val outgoing = outgoingSong
        if (outgoing != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = outProgress.value
                        val startDrag = outgoingStartDragPx
                        val dragProgress = swipeProgress(startDrag, size.width)
                        val scale = swipeDragScale(dragProgress) * zoomOutgoingScale(progress)
                        scaleX = scale
                        scaleY = scale
                        alpha = zoomOutgoingAlpha(progress)
                        translationX = startDrag +
                            zoomOutgoingDrift(progress, transitionDirection) * size.width
                        applyBlur(
                            zoomOutgoingBlurDp(progress) +
                                swipeDragBlurDp(dragProgress) * (1f - progress)
                        )
                        this.shape = shape
                        clip = true
                    }
            ) {
                CoverImage(song = outgoing, targetSize = targetSize)
            }
        }
    }
}

/** Blur only while it is visible; at 0 the layer has no render effect at all. */
internal fun GraphicsLayerScope.applyBlur(blurDp: Float) {
    renderEffect = if (blurDp > 0.1f) {
        val radius = blurDp.dp.toPx()
        BlurEffect(radius, radius, TileMode.Decal)
    } else {
        null
    }
}

@Composable
private fun CoverImage(song: Song, targetSize: Size) {
    OptimizedAlbumArt(
        uri = song.albumArtUriString,
        title = song.title,
        modifier = Modifier.fillMaxSize(),
        targetSize = targetSize,
        placeholderModel = if (song.albumArtUriString?.startsWith("telegram_art") == true) {
            "${song.albumArtUriString}?quality=thumb"
        } else null
    )
}
