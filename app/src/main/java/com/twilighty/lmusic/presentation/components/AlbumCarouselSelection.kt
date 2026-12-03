package com.twilighty.lmusic.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import coil.size.Size
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.preferences.CarouselStyle
import com.twilighty.lmusic.presentation.components.player.isSystemAnimationOff
import com.twilighty.lmusic.presentation.components.scoped.PrefetchAlbumNeighbors
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

import com.twilighty.lmusic.data.preferences.AlbumArtQuality

// ====== TIPOS/STATE DEL CARRUSEL (wrapper para mantener compatibilidad) ======

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberRoundedParallaxCarouselState(
    initialPage: Int,
    pageCount: () -> Int
): CarouselState = rememberCarouselState(initialItem = initialPage, itemCount = pageCount)

// ====== TU SECCIÓN: ACOPLADA AL NUEVO API ======

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumCarouselSection(
    currentSong: Song?,
    queue: ImmutableList<Song>,
    expansionFraction: Float,
    currentMediaItemIndex: Int = -1,
    requestedScrollIndex: Int? = null,
    onSongSelected: (Song) -> Unit,
    onAlbumClick: (Song) -> Unit = {},
    /** Double-tap on the focused cover (e.g. like). Null keeps the plain single-tap behaviour. */
    onAlbumDoubleTap: ((Song) -> Unit)? = null,
    modifier: Modifier = Modifier,
    carouselStyle: String = CarouselStyle.NO_PEEK,
    itemSpacing: Dp = 8.dp,
    albumArtQuality: AlbumArtQuality = AlbumArtQuality.MEDIUM,
    /**
     * True while the full player is on screen. Song changes that did not come from a swipe then
     * blur-dissolve to the new cover; otherwise the carousel jumps to it.
     */
    dissolveVisibleProvider: () -> Boolean = { true },
    /**
     * False while the carousel is composed but hidden (the collapsed player keeps it ready): the
     * covers next to the current one are then not decoded until this turns true.
     */
    prefetchNeighborsProvider: () -> Boolean = { true }
) {
    if (queue.isEmpty()) return

    // Mantiene compatibilidad con tu llamada actual
    val initialIndex = remember(currentSong?.id, currentMediaItemIndex, queue) {
        resolveCurrentQueueIndex(
            currentSong = currentSong,
            currentMediaItemIndex = currentMediaItemIndex,
            queue = queue
        )
    }

    val carouselState = rememberRoundedParallaxCarouselState(
        initialPage = initialIndex,
        pageCount = { queue.size }
    )

    // Calculate target size based on quality
    val targetSize = remember(albumArtQuality) {
        if (albumArtQuality.maxSize == 0) SafeOriginalAlbumArtSize
        else Size(albumArtQuality.maxSize, albumArtQuality.maxSize)
    }

    // Player -> Carousel
    val currentSongIndex = remember(currentSong?.id, currentMediaItemIndex, queue) {
        resolveCurrentQueueIndex(
            currentSong = currentSong,
            currentMediaItemIndex = currentMediaItemIndex,
            queue = queue
        )
    }
    val requestedTargetIndex = remember(requestedScrollIndex, queue) {
        requestedScrollIndex?.takeIf { it in queue.indices }
    }
    val effectiveTargetIndex = requestedTargetIndex ?: currentSongIndex
    val carouselItemKeys = remember(queue) {
        buildQueueOccurrenceKeys(queue)
    }

    AlbumNeighborPrefetch(
        isActive = expansionFraction > 0.08f,
        activeProvider = prefetchNeighborsProvider,
        pagerState = carouselState.pagerState,
        queue = queue,
        targetSize = targetSize,
        anchorIndex = effectiveTargetIndex
    )
    var programmaticScrollInProgress by remember { mutableStateOf(false) }
    var lastSettledSongId by remember { mutableStateOf(currentSong?.id) }

    // Blur dissolve for song changes that did not come from a swipe (rules in ArtworkDissolve.kt).
    val context = LocalContext.current
    val dissolve = remember(carouselState) { ArtworkDissolveState() }
    // The dissolve runs in this scope, not in the effect below, so a new target that is still
    // waiting for its cover does not freeze the one on screen.
    val dissolveScope = rememberCoroutineScope()
    val latestDissolveVisible by rememberUpdatedState(dissolveVisibleProvider)
    // [0] = page the carousel was last put on (by a settle or a programmatic jump).
    val lastSyncedPage = remember(carouselState) { intArrayOf(initialIndex) }
    // [0] = queue the pager showed when it was last in sync (the covers a dissolve fades out).
    val shownQueue = remember(carouselState) { arrayOf<List<Song>>(queue) }

    LaunchedEffect(effectiveTargetIndex, requestedTargetIndex, queue) {
        val pagerState = carouselState.pagerState
        snapshotFlow { pagerState.isScrollInProgress }
            .first { !it }

        if (pagerState.currentPage != effectiveTargetIndex) {
            val isShiftOnly = currentSong?.id != null &&
                              currentSong.id == lastSettledSongId &&
                              requestedTargetIndex == null

            val sync = decideArtworkPageSync(
                currentPage = pagerState.currentPage,
                targetPage = effectiveTargetIndex,
                // Same song moved to a new index: jump instantly to keep it in focus.
                sameSongMoved = isShiftOnly,
                visible = latestDissolveVisible(),
                reduceMotion = isSystemAnimationOff(context)
            )
            if (sync == ArtworkPageSync.DISSOLVE) {
                val previousQueue = shownQueue[0]
                val shownPage = pagerState.currentPage
                // A replaced queue already changed the cover on screen; waiting would only keep
                // the wrong one up longer.
                val coverReplacedByQueue = previousQueue !== queue &&
                    previousQueue.getOrNull(shownPage)?.albumArtUriString !=
                    queue.getOrNull(shownPage)?.albumArtUriString
                if (!coverReplacedByQueue) {
                    // Never dissolve to an empty cover: wait (briefly) until the new one is loaded.
                    awaitArtworkInMemory(
                        context = context,
                        uri = queue.getOrNull(effectiveTargetIndex)?.albumArtUriString,
                        targetSize = targetSize
                    )
                    // The user may have started a swipe during the wait; let it finish first.
                    snapshotFlow { pagerState.isScrollInProgress }
                        .first { !it }
                }
                ensureActive()
                if (pagerState.currentPage != effectiveTargetIndex) {
                    dissolve.start(
                        scope = dissolveScope,
                        fromQueue = previousQueue,
                        fromPage = pagerState.currentPage,
                        toPage = effectiveTargetIndex
                    )
                    lastSyncedPage[0] = effectiveTargetIndex
                    programmaticScrollInProgress = true
                    try {
                        // No slide: the pager jumps and the dissolve covers the change.
                        pagerState.scrollToPage(effectiveTargetIndex)
                    } finally {
                        programmaticScrollInProgress = false
                    }
                }
            } else if (sync == ArtworkPageSync.JUMP) {
                dissolve.cancel()
                lastSyncedPage[0] = effectiveTargetIndex
                pagerState.scrollToPage(effectiveTargetIndex)
            }
        }
        shownQueue[0] = queue
        lastSettledSongId = currentSong?.id
    }

    val haptics = com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics.current
    // Haptic the moment a user swipe snaps onto another cover (the page changes mid-swipe), instead of
    // after the carousel has stopped. [0] = scroll was started by the user (1/0), [1] = finger is down
    // (1/0), [2] = page the tick was already given for (-1 = none).
    val swipeHaptic = remember(carouselState) { intArrayOf(0, 0, -1) }
    LaunchedEffect(carouselState) {
        carouselState.pagerState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is androidx.compose.foundation.interaction.DragInteraction.Start -> {
                    swipeHaptic[0] = 1
                    swipeHaptic[1] = 1
                }
                is androidx.compose.foundation.interaction.DragInteraction.Stop,
                is androidx.compose.foundation.interaction.DragInteraction.Cancel -> swipeHaptic[1] = 0
            }
        }
    }
    LaunchedEffect(carouselState) {
        snapshotFlow { carouselState.pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (swipeHaptic[0] == 1 && swipeHaptic[2] != page) {
                    swipeHaptic[2] = page
                    haptics.skip()
                }
            }
    }
    // Carousel -> Player (cuando se detiene el scroll)
    LaunchedEffect(carouselState, currentSongIndex, queue) {
        // Only a settle that follows a real scroll may pick a song (not this collector starting).
        var scrollObserved = false
        snapshotFlow { carouselState.pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    scrollObserved = true
                    return@collect
                }
                val settled = carouselState.pagerState.currentPage
                val alreadyTickedPage = swipeHaptic[2]
                if (swipeHaptic[1] == 0) {
                    swipeHaptic[0] = 0
                    swipeHaptic[2] = -1
                }
                val selectsSong = settleSelectsSong(
                    scrollObserved = scrollObserved,
                    settledPage = settled,
                    lastSyncedPage = lastSyncedPage[0],
                    currentSongPage = currentSongIndex
                )
                if (scrollObserved) lastSyncedPage[0] = settled
                scrollObserved = false
                if (selectsSong) {
                    // Normally the tick was given when the page changed; this covers any other path.
                    if (alreadyTickedPage != settled) haptics.skip()
                    queue.getOrNull(settled)?.let(onSongSelected)
                }
            }
    }

    val corner = 20.dp // Yuyu r20 artwork
    val artworkShape = remember(corner) { RoundedCornerShape(corner) }

    BoxWithConstraints(modifier = modifier) {
        val availableWidth = this.maxWidth

        RoundedHorizontalMultiBrowseCarousel(
            state = carouselState,
            modifier = Modifier.fillMaxSize(), // Fill the space provided by the parent's modifier
            itemSpacing = itemSpacing,
            itemCornerRadius = corner,
            suppressNoPeekSettleCorrection = requestedTargetIndex != null || programmaticScrollInProgress,
            carouselStyle = if (carouselState.pagerState.pageCount == 1) CarouselStyle.NO_PEEK else carouselStyle, // Handle single-item case
            carouselWidth = availableWidth, // Pass the full width for layout calculations
            itemKey = { index -> carouselItemKeys.getOrNull(index) ?: "queue_item_$index" },
            content = { index ->
                val song = queue[index]
                // While a dissolve runs, this cover is the incoming layer and the cover it
                // replaces is drawn above it. Covers that do not change stay as they are.
                val outgoingSong = dissolve.outgoingSongFor(index)
                val dissolving = dissolve.transition != null &&
                    outgoingSong?.albumArtUriString != song.albumArtUriString
                val isFocusedItem = carouselState.pagerState.currentPage == index
                val tapModifier = if (onAlbumDoubleTap != null) {
                    // Single tap still opens the album; double tap goes to [onAlbumDoubleTap].
                    // Taps only, so horizontal swipes keep reaching the carousel pager.
                    Modifier.combinedClickable(
                        enabled = isFocusedItem,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (song.albumId != -1L) onAlbumClick(song) },
                        onDoubleClick = { onAlbumDoubleTap(song) }
                    )
                } else {
                    Modifier.clickable(
                        enabled = isFocusedItem && song.albumId != -1L,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onAlbumClick(song) }
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .aspectRatio(1f)
                        .then(tapModifier)
                ) { // Enforce 1:1 aspect ratio for the item itself
                    OptimizedAlbumArt(
                        uri = song.albumArtUriString,
                        title = song.title,
                        modifier = if (dissolving) {
                            Modifier.fillMaxSize().artworkDissolveIncoming(dissolve, artworkShape)
                        } else {
                            Modifier.fillMaxSize()
                        },
                        targetSize = targetSize,
                        placeholderModel = if (song.albumArtUriString?.startsWith("telegram_art") == true) {
                             "${song.albumArtUriString}?quality=thumb"
                        } else null
                    )
                    if (dissolving && outgoingSong != null) {
                        ArtworkDissolveOutgoingLayer(
                            state = dissolve,
                            song = outgoingSong,
                            targetSize = targetSize,
                            shape = artworkShape,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        )
    }
}

/**
 * Reads [activeProvider] in a scope of its own, so the player sheet crossing the point where the
 * prefetch starts does not recompose the carousel.
 */
@Composable
private fun AlbumNeighborPrefetch(
    isActive: Boolean,
    activeProvider: () -> Boolean,
    pagerState: androidx.compose.foundation.pager.PagerState,
    queue: ImmutableList<Song>,
    targetSize: Size,
    anchorIndex: Int
) {
    val isActiveNow by remember(activeProvider) { derivedStateOf { activeProvider() } }
    PrefetchAlbumNeighbors(
        isActive = isActive && isActiveNow,
        pagerState = pagerState,
        queue = queue,
        radius = 1,
        targetSize = targetSize,
        anchorIndex = anchorIndex
    )
}

private fun resolveCurrentQueueIndex(
    currentSong: Song?,
    currentMediaItemIndex: Int,
    queue: ImmutableList<Song>
): Int {
    val songId = currentSong?.id ?: return 0
    if (currentMediaItemIndex in queue.indices && queue[currentMediaItemIndex].id == songId) {
        return currentMediaItemIndex
    }
    return queue.indexOfFirst { it.id == songId }
        .takeIf { it >= 0 }
        ?: queue.indexOf(currentSong)
            .takeIf { it >= 0 }
        ?: 0
}

private fun buildQueueOccurrenceKeys(queue: ImmutableList<Song>): List<String> {
    val occurrencesBySongId = HashMap<String, Int>()
    return queue.mapIndexed { index, song ->
        val occurrence = occurrencesBySongId.getOrDefault(song.id, 0)
        occurrencesBySongId[song.id] = occurrence + 1
        "queue_carousel_${song.id}_${occurrence}_${song.albumArtUriString.orEmpty().hashCode()}_$index"
    }
}
