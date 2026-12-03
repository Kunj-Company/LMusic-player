package com.twilighty.lmusic.presentation.components

import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.preferences.FullPlayerLoadingTweaks
import com.twilighty.lmusic.presentation.components.player.FullPlayerContent
import com.twilighty.lmusic.presentation.components.scoped.FullPlayerVisualState
import com.twilighty.lmusic.presentation.components.scoped.rememberFullPlayerRuntimePolicy
import com.twilighty.lmusic.presentation.viewmodel.PlayerSheetState
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.viewmodel.StablePlayerState

@OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.UnifiedPlayerMiniAndFullLayers(
    currentSong: Song?,
    miniPlayerScheme: ColorScheme?,
    overallSheetTopCornerRadiusProvider: () -> Dp,
    infrequentPlayerState: StablePlayerState,
    isCastConnecting: Boolean,
    isPreparingPlayback: Boolean,
    playerContentExpansionFraction: Animatable<Float, AnimationVector1D>,
    albumColorScheme: ColorScheme,
    bottomSheetOpenFraction: Float,
    fullPlayerVisualState: FullPlayerVisualState,
    containerHeight: Dp,
    currentQueueSourceName: String,
    /** Read where it is needed, so the sheet state flipping does not recompose the full player. */
    currentSheetStateProvider: () -> PlayerSheetState,
    carouselStyle: String,
    fullPlayerLoadingTweaks: FullPlayerLoadingTweaks,
    /** Read where it is needed, so a drag starting or ending does not recompose the full player. */
    isSheetDragGestureActiveProvider: () -> Boolean = { false },
    /** Width of the whole sheet in px (0 = not known yet); see [fullPlayerAtFinalSize]. */
    sheetFullWidthPxProvider: () -> Int = { 0 },
    /** Horizontal skip-swipe offset for the mini player content (draw phase). */
    miniContentOffsetXProvider: () -> Float = { 0f },
    miniContentWidthPx: Float = 1f,
    playerViewModel: PlayerViewModel,
    currentPositionProvider: () -> Long,
    isFavorite: Boolean,
    shouldRenderFullPlayer: Boolean = true,
    onShowQueueClicked: () -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit,
    onShowCastClicked: () -> Unit,
    onShowSongOptions: (Song) -> Unit = {}
) {
    currentSong?.let { currentSongNonNull ->
        miniPlayerScheme?.let { readyScheme ->
            CompositionLocalProvider(
                LocalMaterialTheme provides readyScheme
            ) {
                val miniPlayerZIndex by remember {
                    derivedStateOf {
                        if (playerContentExpansionFraction.value < 0.5f) 1f else 0f
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            // Compute miniAlpha in the draw phase from the Animatable,
                            // avoiding per-frame recomposition during gestures.
                            val offsetX = miniContentOffsetXProvider()
                            val swipeFraction = (kotlin.math.abs(offsetX) / miniContentWidthPx.coerceAtLeast(1f))
                                .coerceIn(0f, 1f)
                            translationX = offsetX
                            alpha = (1f - playerContentExpansionFraction.value * 2f)
                                .coerceIn(0f, 1f) * (1f - swipeFraction * 0.9f)
                        }
                        .zIndexInPlacement { miniPlayerZIndex }
                ) {
                    MiniPlayerContentInternal(
                        song = currentSongNonNull,
                        // Unused by the mini player (its cover is a fixed 10dp). It used to be derived
                        // from the sheet's animated corner, which recomposed the mini player on every
                        // frame of a drag for nothing.
                        cornerRadiusAlb = MiniPlayerAlbumCornerRadius,
                        isPlaying = infrequentPlayerState.isPlaying,
                        isCastConnecting = isCastConnecting,
                        isPreparingPlayback = isPreparingPlayback,
                        onPlayPause = { playerViewModel.playPause() },
                        onPrevious = { playerViewModel.previousSong() },
                        onNext = { playerViewModel.nextSong() },
                        modifier = Modifier.miniPlayerContentInGrowingSheet()
                    )
                }
            }
        }

        if (shouldRenderFullPlayer) {
            CompositionLocalProvider(
                LocalMaterialTheme provides albumColorScheme
            ) {
                val fullPlayerScale by remember(bottomSheetOpenFraction) {
                    // Keep the depth effect, but avoid aggressive full-screen rescaling on every frame.
                    derivedStateOf { lerp(1f, 0.972f, bottomSheetOpenFraction) }
                }

                val fullPlayerZIndex by remember {
                    derivedStateOf {
                        if (playerContentExpansionFraction.value >= 0.5f) 1f else 0f
                    }
                }
                val fullPlayerOffset by remember {
                    derivedStateOf {
                        if (playerContentExpansionFraction.value <= 0.01f) IntOffset(0, 10000)
                        else IntOffset.Zero
                    }
                }
                val fullPlayerRuntimePolicy = rememberFullPlayerRuntimePolicy(
                    currentSheetStateProvider = currentSheetStateProvider,
                    expansionFraction = playerContentExpansionFraction,
                    bottomSheetOpenFraction = bottomSheetOpenFraction
                )
                // True while the lyrics sheet covers the player; see the layer below.
                val fullPlayerOverlayOpen = remember { mutableStateOf(false) }
                val onFullPlayerOverlayOpenChanged = remember {
                    { open: Boolean -> fullPlayerOverlayOpen.value = open }
                }

                // Scoped queue collection: only the FullPlayer subtree observes
                // the queue. Sibling MiniPlayer composable and the whole
                // UnifiedPlayerSheetV2 caller are insulated from queue churn.
                val currentPlaybackQueue by playerViewModel.queueFlow
                    .collectAsStateWithLifecycle()

                Box(
                    modifier = Modifier
                        .fullPlayerAtFinalSize(
                            containerHeight = containerHeight,
                            sheetFullWidthPxProvider = sheetFullWidthPxProvider
                        )
                        .graphicsLayer {
                            // Read from FullPlayerVisualState lazy getters in the draw phase;
                            // these read Animatable.value internally → re-draw only, no recomposition.
                            alpha = fullPlayerVisualState.contentAlpha
                            // The fade used to render the whole player into a full-screen offscreen
                            // buffer on every frame of the transition. Its parts (top bar, the four
                            // sections) do not overlap and each fades through a layer of its own, so
                            // passing the alpha down gives the same picture without that buffer.
                            // The lyrics sheet does lie over the sections: keep the buffer then.
                            compositingStrategy = if (fullPlayerOverlayOpen.value) {
                                CompositingStrategy.Auto
                            } else {
                                CompositingStrategy.ModulateAlpha
                            }
                            translationY = fullPlayerVisualState.translationY
                            scaleX = fullPlayerScale
                            scaleY = fullPlayerScale
                        }
                        .zIndexInPlacement { fullPlayerZIndex }
                        .offset { fullPlayerOffset }
                ) {
                    val latestInfrequentPlayerState = rememberUpdatedState(infrequentPlayerState)
                    val latestIsFavorite = rememberUpdatedState(isFavorite)
                    val expansionFractionProvider = remember(playerContentExpansionFraction) {
                        { playerContentExpansionFraction.value }
                    }
                    val isPlayingProvider = remember {
                        { latestInfrequentPlayerState.value.isPlaying }
                    }
                    val playWhenReadyProvider = remember {
                        { latestInfrequentPlayerState.value.playWhenReady }
                    }
                    val repeatModeProvider = remember {
                        { latestInfrequentPlayerState.value.repeatMode }
                    }
                    val isShuffleEnabledProvider = remember {
                        { latestInfrequentPlayerState.value.isShuffleEnabled }
                    }
                    val totalDurationProvider = remember {
                        { latestInfrequentPlayerState.value.totalDuration }
                    }
                    val lyricsProvider = remember {
                        { latestInfrequentPlayerState.value.lyrics }
                    }
                    val isFavoriteProvider = remember {
                        { latestIsFavorite.value }
                    }
                    val onPlayPause = remember(playerViewModel) { playerViewModel::playPause }
                    val onSeek = remember(playerViewModel) { playerViewModel::seekTo }
                    val onNext = remember(playerViewModel) { playerViewModel::nextSong }
                    val onPrevious = remember(playerViewModel) { playerViewModel::previousSong }
                    val onCollapse = remember(playerViewModel) {
                        { playerViewModel.collapsePlayerSheet() }
                    }
                    val onShuffleToggle = remember(playerViewModel) {
                        { playerViewModel.toggleShuffle() }
                    }
                    val onRepeatToggle = remember(playerViewModel) { playerViewModel::cycleRepeatMode }
                    val onFavoriteToggle = remember(playerViewModel) { playerViewModel::toggleFavorite }

                    FullPlayerContent(
                        currentSong = currentSongNonNull,
                        currentPlaybackQueue = currentPlaybackQueue,
                        currentQueueSourceName = currentQueueSourceName,
                        currentMediaItemIndex = infrequentPlayerState.currentMediaItemIndex,
                        isShuffleEnabled = infrequentPlayerState.isShuffleEnabled,
                        shuffleTransitionInProgress = infrequentPlayerState.isShuffleTransitionInProgress,
                        repeatMode = infrequentPlayerState.repeatMode,
                        allowRealtimeUpdatesProvider = fullPlayerRuntimePolicy.allowRealtimeUpdatesProvider,
                        expansionFractionProvider = expansionFractionProvider,
                        currentSheetStateProvider = currentSheetStateProvider,
                        carouselStyle = carouselStyle,
                        loadingTweaks = fullPlayerLoadingTweaks,
                        isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
                        onOverlayOpenChanged = onFullPlayerOverlayOpenChanged,
                        playerViewModel = playerViewModel,
                        currentPositionProvider = currentPositionProvider,
                        isPlayingProvider = isPlayingProvider,
                        playWhenReadyProvider = playWhenReadyProvider,
                        repeatModeProvider = repeatModeProvider,
                        isShuffleEnabledProvider = isShuffleEnabledProvider,
                        totalDurationProvider = totalDurationProvider,
                        lyricsProvider = lyricsProvider,
                        isCastConnecting = isCastConnecting,
                        isFavoriteProvider = isFavoriteProvider,
                        onPlayPause = onPlayPause,
                        onSeek = onSeek,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onCollapse = onCollapse,
                        onShowQueueClicked = onShowQueueClicked,
                        onQueueDragStart = onQueueDragStart,
                        onQueueDrag = onQueueDrag,
                        onQueueRelease = onQueueRelease,
                        onShowCastClicked = onShowCastClicked,
                        onShuffleToggle = onShuffleToggle,
                        onRepeatToggle = onRepeatToggle,
                        onFavoriteToggle = onFavoriteToggle,
                        onShowSongOptions = onShowSongOptions
                    )
                }
            }
        }
    }
}

private val MiniPlayerAlbumCornerRadius = 10.dp

/**
 * Lays the mini player row out at its own height and centres it in the sheet's growing content
 * area, which is where `fillMaxSize()` plus the row's centred children put it before.
 *
 * With `fillMaxSize()` the row's height constraint changed on every frame of the drag, so the row
 * and its two marquee texts (`SubcomposeLayout`s) were measured again each frame, also while the
 * mini player was already fully faded out. Now the row's constraints stay the same and only its
 * position changes.
 */
private fun Modifier.miniPlayerContentInGrowingSheet(): Modifier = layout { measurable, constraints ->
    val rowHeight = if (constraints.hasBoundedHeight) {
        minOf(MiniPlayerHeight.roundToPx(), constraints.maxHeight)
    } else {
        MiniPlayerHeight.roundToPx()
    }
    val placeable = measurable.measure(
        constraints.copy(minHeight = rowHeight, maxHeight = rowHeight)
    )
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
    layout(placeable.width, height) {
        placeable.placeRelative(0, (height - placeable.height) / 2)
    }
}

/**
 * `Modifier.zIndex` with the value read while placing. The mini and the full player swap their
 * order when the sheet is half open; read in composition, that recomposed both layers on a frame
 * in the middle of the animation.
 */
private fun Modifier.zIndexInPlacement(zIndexProvider: () -> Float): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.place(0, 0, zIndex = zIndexProvider())
        }
    }

/**
 * Measures the full player at the size it has when the sheet is open (the whole sheet's width, the
 * container's height) and centres it in the sheet's growing content area.
 *
 * It used to fill that area's width, which changes on every frame of the transition because the
 * mini player's side margins shrink to zero. So the whole full player was measured again each frame
 * (every text, the carousel pager, the Scaffold's subcomposition), and its two `BoxWithConstraints`
 * were recomposed each frame because the artwork size is derived from the width. Now its
 * constraints never change while the sheet moves: a frame only places it.
 *
 * Vertically this is what `requiredHeight` did. Horizontally the content now has its final layout
 * from the start instead of being up to one side margin narrower while it fades in.
 */
private fun Modifier.fullPlayerAtFinalSize(
    containerHeight: Dp,
    sheetFullWidthPxProvider: () -> Int
): Modifier = layout { measurable, constraints ->
    val width = sheetFullWidthPxProvider().takeIf { it > 0 } ?: constraints.maxWidth
    val height = containerHeight.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(width, height))
    val reportedWidth = constraints.constrainWidth(width)
    val reportedHeight = constraints.constrainHeight(height)
    layout(reportedWidth, reportedHeight) {
        placeable.place(
            fullPlayerCenteredOffsetPx(available = reportedWidth, content = width),
            fullPlayerCenteredOffsetPx(available = reportedHeight, content = height)
        )
    }
}

/**
 * Offset that centres [content] in [available]; negative while the content is the larger one.
 * Rounds like the framework does for a child that does not fit its constraints (towards zero).
 */
internal fun fullPlayerCenteredOffsetPx(available: Int, content: Int): Int =
    (available - content) / 2

@OptIn(UnstableApi::class)
@Composable
internal fun UnifiedPlayerPrewarmLayer(
    prewarmFullPlayer: Boolean,
    currentSong: Song?,
    containerHeight: Dp,
    albumColorScheme: ColorScheme,
    currentQueueSourceName: String,
    infrequentPlayerState: StablePlayerState,
    carouselStyle: String,
    fullPlayerLoadingTweaks: FullPlayerLoadingTweaks,
    playerViewModel: PlayerViewModel,
    currentPositionProvider: () -> Long,
    isCastConnecting: Boolean,
    isFavorite: Boolean,
    onShowQueueClicked: () -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit
) {
    if (prewarmFullPlayer && currentSong != null) {
        // Scoped queue collection: the prewarmed FullPlayer owns its own
        // subscription, keeping the queue out of the outer sheet's state.
        val currentPlaybackQueue by playerViewModel.queueFlow
            .collectAsStateWithLifecycle()
        CompositionLocalProvider(
            LocalMaterialTheme provides albumColorScheme
        ) {
            Box(
                modifier = Modifier
                    .height(containerHeight)
                    .fillMaxWidth()
                    .alpha(0f)
                    .clipToBounds()
            ) {
                // Memoize closures the same way the main layer does to avoid creating
                // new lambda instances on every recomposition.
                val latestInfrequentPlayerState = rememberUpdatedState(infrequentPlayerState)
                val latestIsFavorite = rememberUpdatedState(isFavorite)
                val isPlayingProvider = remember { { latestInfrequentPlayerState.value.isPlaying } }
                val playWhenReadyProvider = remember { { latestInfrequentPlayerState.value.playWhenReady } }
                val repeatModeProvider = remember { { latestInfrequentPlayerState.value.repeatMode } }
                val isShuffleEnabledProvider = remember { { latestInfrequentPlayerState.value.isShuffleEnabled } }
                val totalDurationProvider = remember { { latestInfrequentPlayerState.value.totalDuration } }
                val lyricsProvider = remember { { latestInfrequentPlayerState.value.lyrics } }
                val isFavoriteProvider = remember { { latestIsFavorite.value } }
                val onPlayPause = remember(playerViewModel) { playerViewModel::playPause }
                val onSeek = remember(playerViewModel) { playerViewModel::seekTo }
                val onNext = remember(playerViewModel) { playerViewModel::nextSong }
                val onPrevious = remember(playerViewModel) { playerViewModel::previousSong }
                val onShuffleToggle = remember(playerViewModel) { { playerViewModel.toggleShuffle() } }
                val onRepeatToggle = remember(playerViewModel) { playerViewModel::cycleRepeatMode }
                val onFavoriteToggle = remember(playerViewModel) { playerViewModel::toggleFavorite }

                FullPlayerContent(
                    currentSong = currentSong,
                    currentPlaybackQueue = currentPlaybackQueue,
                    currentQueueSourceName = currentQueueSourceName,
                    currentMediaItemIndex = infrequentPlayerState.currentMediaItemIndex,
                    isShuffleEnabled = infrequentPlayerState.isShuffleEnabled,
                    shuffleTransitionInProgress = infrequentPlayerState.isShuffleTransitionInProgress,
                    repeatMode = infrequentPlayerState.repeatMode,
                    allowRealtimeUpdatesProvider = { false },
                    expansionFractionProvider = { 1f },
                    currentSheetStateProvider = { PlayerSheetState.EXPANDED },
                    carouselStyle = carouselStyle,
                    loadingTweaks = fullPlayerLoadingTweaks,
                    playerViewModel = playerViewModel,
                    currentPositionProvider = currentPositionProvider,
                    isPlayingProvider = isPlayingProvider,
                    playWhenReadyProvider = playWhenReadyProvider,
                    repeatModeProvider = repeatModeProvider,
                    isShuffleEnabledProvider = isShuffleEnabledProvider,
                    totalDurationProvider = totalDurationProvider,
                    lyricsProvider = lyricsProvider,
                    isCastConnecting = isCastConnecting,
                    isFavoriteProvider = isFavoriteProvider,
                    onShowQueueClicked = onShowQueueClicked,
                    onQueueDragStart = onQueueDragStart,
                    onQueueDrag = onQueueDrag,
                    onQueueRelease = onQueueRelease,
                    onPlayPause = onPlayPause,
                    onSeek = onSeek,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onCollapse = {},
                    onShowCastClicked = {},
                    onShuffleToggle = onShuffleToggle,
                    onRepeatToggle = onRepeatToggle,
                    onFavoriteToggle = onFavoriteToggle
                )
            }
        }
    }
}
