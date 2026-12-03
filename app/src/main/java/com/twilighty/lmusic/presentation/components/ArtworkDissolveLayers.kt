package com.twilighty.lmusic.presentation.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.utils.LocalArtworkUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What is fading out: the covers the carousel showed around [anchorPage] of [queue], now drawn
 * inside the items around [targetPage].
 */
internal data class ArtworkDissolveTransition(
    val queue: List<Song>,
    val anchorPage: Int,
    val targetPage: Int
)

/**
 * Runs the full player's artwork blur dissolve (rules in `ArtworkDissolve.kt`).
 *
 * Idle: [transition] is null, no animation job exists, and the covers carry no extra layer.
 * Progress values are read only inside `graphicsLayer` blocks, so a running dissolve redraws
 * layers without recomposing the carousel.
 */
@Stable
internal class ArtworkDissolveState {
    /** Non-null only while a dissolve runs. */
    var transition by mutableStateOf<ArtworkDissolveTransition?>(null)
        private set
    var outgoingProgress by mutableFloatStateOf(1f)
        private set
    var incomingProgress by mutableFloatStateOf(1f)
        private set

    private var job: Job? = null

    /**
     * Starts a dissolve from what the carousel shows ([fromPage] of [fromQueue]) to [toPage].
     * Call it right before jumping the pager. A dissolve that is still running is replaced, never
     * queued (see [planArtworkDissolve]). The starting values are set here, synchronously, so the
     * first frame after the jump is already covered by the outgoing layer.
     */
    fun start(scope: CoroutineScope, fromQueue: List<Song>, fromPage: Int, toPage: Int) {
        val running = transition
        val plan = planArtworkDissolve(
            inFlight = running != null,
            outgoingProgress = outgoingProgress,
            incomingProgress = incomingProgress
        )
        job?.cancel()
        transition = if (plan.keepOutgoing && running != null) {
            running.copy(targetPage = toPage)
        } else {
            ArtworkDissolveTransition(queue = fromQueue, anchorPage = fromPage, targetPage = toPage)
        }
        outgoingProgress = plan.outgoingProgress
        incomingProgress = 0f
        val thisJob = scope.launch {
            coroutineScope {
                launch {
                    animate(
                        initialValue = plan.outgoingProgress,
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = plan.outgoingDurationMs,
                            easing = FastOutSlowInEasing
                        )
                    ) { value, _ -> outgoingProgress = value }
                }
                launch {
                    animate(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = ArtworkDissolveSpec.INCOMING_MS,
                            delayMillis = plan.incomingDelayMs,
                            easing = FastOutSlowInEasing
                        )
                    ) { value, _ -> incomingProgress = value }
                }
            }
        }
        job = thisJob
        thisJob.invokeOnCompletion {
            // Finished, or cancelled without a replacement (the carousel left the screen):
            // either way end on the plain, sharp cover.
            if (job === thisJob) settle()
        }
    }

    /** Ends any running dissolve at once, leaving the plain cover. */
    fun cancel() {
        val running = job
        job = null
        running?.cancel()
        settle()
    }

    private fun settle() {
        job = null
        transition = null
        outgoingProgress = 1f
        incomingProgress = 1f
    }

    /** The song whose cover fades out inside the item at [itemIndex], if any. */
    fun outgoingSongFor(itemIndex: Int): Song? {
        val running = transition ?: return null
        return running.queue.getOrNull(
            outgoingArtworkIndex(
                itemIndex = itemIndex,
                targetPage = running.targetPage,
                anchorPage = running.anchorPage
            )
        )
    }
}

private fun blurEffectOrNull(radiusPx: Float): RenderEffect? =
    if (radiusPx >= 0.5f) BlurEffect(radiusPx, radiusPx, TileMode.Clamp) else null

/** The new cover: blurred, slightly enlarged and transparent at first. Use only while dissolving. */
internal fun Modifier.artworkDissolveIncoming(state: ArtworkDissolveState, shape: Shape): Modifier =
    graphicsLayer {
        val progress = state.incomingProgress
        val scale = incomingArtworkScale(progress)
        alpha = incomingArtworkAlpha(progress)
        scaleX = scale
        scaleY = scale
        renderEffect = blurEffectOrNull(incomingArtworkBlurDp(progress).dp.toPx())
        this.shape = shape
        clip = true
    }

private fun Modifier.artworkDissolveOutgoing(state: ArtworkDissolveState, shape: Shape): Modifier =
    graphicsLayer {
        val progress = state.outgoingProgress
        val scale = outgoingArtworkScale(progress)
        alpha = outgoingArtworkAlpha(progress)
        scaleX = scale
        scaleY = scale
        renderEffect = blurEffectOrNull(outgoingArtworkBlurDp(progress).dp.toPx())
        this.shape = shape
        clip = true
    }

/**
 * The old cover, drawn on top of the new one while it blurs away. It is drawn straight from the
 * bitmap in Coil's memory cache when it is there (it was on screen a moment ago), so it never
 * shows a loading frame.
 */
@Composable
internal fun ArtworkDissolveOutgoingLayer(
    state: ArtworkDissolveState,
    song: Song,
    targetSize: Size,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uri = song.albumArtUriString
    val cachedBitmap = remember(uri, targetSize) { cachedArtworkBitmap(context, uri, targetSize) }
    OptimizedAlbumArt(
        uri = cachedBitmap ?: uri,
        title = song.title,
        modifier = modifier
            .clearAndSetSemantics { }
            .artworkDissolveOutgoing(state, shape),
        targetSize = targetSize,
        placeholderModel = if (cachedBitmap == null && uri?.startsWith("telegram_art") == true) {
            "$uri?quality=thumb"
        } else null
    )
}

private fun cachedArtworkBitmap(context: Context, uri: String?, targetSize: Size): Bitmap? {
    if (uri.isNullOrBlank()) return null
    val key = albumArtMemoryCacheKey(uri, safeAlbumArtTargetSize(targetSize)) ?: return null
    return runCatching {
        coil.Coil.imageLoader(context).memoryCache?.get(MemoryCache.Key(key))?.bitmap
    }.getOrNull()?.takeUnless { it.isRecycled }
}

/**
 * Waits until the cover for [uri] is in Coil's memory cache, using the same cache key and size
 * as [OptimizedAlbumArt], so the cover composed after the pager jump is drawn at once. Gives up
 * after [timeoutMs]; the dissolve then goes to the placeholder and Coil fades the cover in later.
 */
internal suspend fun awaitArtworkInMemory(
    context: Context,
    uri: String?,
    targetSize: Size,
    timeoutMs: Long = ArtworkDissolveSpec.IMAGE_WAIT_MS
) {
    if (uri.isNullOrBlank()) return
    val imageLoader = coil.Coil.imageLoader(context)
    val requestSize = safeAlbumArtTargetSize(targetSize)
    val key = albumArtMemoryCacheKey(uri, requestSize)
    if (key != null && imageLoader.memoryCache?.get(MemoryCache.Key(key)) != null) return
    val request = ImageRequest.Builder(context)
        .data(uri)
        .size(requestSize)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(
            if (LocalArtworkUri.isLocalArtworkUri(uri)) CachePolicy.DISABLED else CachePolicy.ENABLED
        )
        .apply { if (key != null) memoryCacheKey(key) }
        .build()
    withTimeoutOrNull(timeoutMs) { imageLoader.execute(request) }
}
