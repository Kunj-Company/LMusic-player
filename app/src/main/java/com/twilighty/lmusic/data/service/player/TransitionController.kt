package com.twilighty.lmusic.data.service.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.twilighty.lmusic.data.crossfade.CrossfadePlan
import com.twilighty.lmusic.data.crossfade.SmartCrossfade
import com.twilighty.lmusic.data.model.TransitionMode
import com.twilighty.lmusic.data.model.TransitionResolution
import com.twilighty.lmusic.data.model.TransitionSource
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import com.twilighty.lmusic.data.repository.TransitionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Orchestrates song transitions by observing the player state and
 * commanding the DualPlayerEngine.
 */
@OptIn(UnstableApi::class)
@Singleton
class TransitionController @Inject constructor(
    private val engine: DualPlayerEngine,
    private val transitionRepository: TransitionRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val smartCrossfade: SmartCrossfade,
) {
    private companion object {
        /** Analysis is only started while at least this much of the song is left. */
        const val SMART_ANALYSIS_RESERVE_MS = 40_000L
        const val SMART_ANALYSIS_MAX_WAIT_MS = 10 * 60_000L
        /** Going back to the previous song this soon after a smart transition counts against it. */
        const val SMART_GO_BACK_WINDOW_MS = 5_000L
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var transitionListener: Player.Listener? = null
    private var transitionSchedulerJob: Job? = null
    private var currentObservedPlayer: Player? = null
    // The song a smart transition is fading out, until the players swap.
    private var pendingSmartOutgoing: MediaItem? = null
    // The song the last smart transition left, and when (elapsedRealtime) the swap happened.
    private var lastSmartSwap: Pair<MediaItem, Long>? = null

    private val swapListener: (Player) -> Unit = { newPlayer ->
        Timber.tag("TransitionDebug").d("Controller detected player swap. Moving listener.")
        lastSmartSwap = pendingSmartOutgoing?.let { it to SystemClock.elapsedRealtime() }
        pendingSmartOutgoing = null
        transitionListener?.let { listener ->
            currentObservedPlayer?.removeListener(listener)
            currentObservedPlayer = newPlayer
            newPlayer.addListener(listener)

            // Trigger check for the new player immediately
            if (newPlayer.isPlaying) {
                newPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
            }
        }
    }

    /**
     * Attaches the controller to the player engine to start listening for state changes.
     */
    fun initialize() {
        if (transitionListener != null) return // Already initialized

        Timber.tag("TransitionDebug").d("Initializing TransitionController...")

        transitionListener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                Timber.tag("TransitionDebug").d("onMediaItemTransition: %s (reason=%d)", mediaItem?.mediaId, reason)
                // When we naturally move to a new song, ensure pauseAtEnd is OFF by default.
                engine.setPauseAtEndOfMediaItems(shouldPause = false)
                noteGoBackAfterSmartTransition(mediaItem, reason)

                mediaItem?.let { scheduleTransitionFor(it) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val job = transitionSchedulerJob
                if (isPlaying && (job == null || job.isCompleted)) {
                    // If playback resumes and no transition is scheduled, schedule one.
                    Timber.tag("TransitionDebug").d("Playback resumed. Checking if transition needs scheduling.")
                    engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    // The queue has changed (e.g., reordered, item removed).
                    Timber.tag("TransitionDebug").d("Timeline changed (reason=%d). Cancelling pending transition.", reason)
                    transitionSchedulerJob?.cancel()
                    engine.cancelNext()

                    // Try to reschedule for the current item
                     engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                Timber.tag("TransitionDebug").d("Repeat mode changed to %d. Rescheduling transition.", repeatMode)
                transitionSchedulerJob?.cancel()
                engine.cancelNext()
                engine.masterPlayer.currentMediaItem?.let { scheduleTransitionFor(it) }
            }
        }

        // Initial setup
        currentObservedPlayer = engine.masterPlayer
        currentObservedPlayer?.addListener(transitionListener!!)
        engine.addPlayerSwapListener(swapListener)
    }

    private fun scheduleTransitionFor(currentMediaItem: MediaItem) {
        // Cancel any existing job first and reset pauseAtEnd so a stale `true`
        // from the previous job doesn't cause an unexpected pause.
        transitionSchedulerJob?.cancel()
        engine.setPauseAtEndOfMediaItems(shouldPause = false)
        pendingSmartOutgoing = null

        transitionSchedulerJob = scope.launch {
            // If a transition is currently running, cancel it immediately.
            // We are on a new track (or starting fresh), so the old crossfade is stale.
            if (engine.isTransitionRunning()) {
                Timber.tag("TransitionDebug").d("Cancelling active transition to schedule next...")
                engine.cancelNext()
            }

            val player = engine.masterPlayer
            val repeatMode = player.repeatMode
            val transitionTarget = engine.getNextTransitionTarget(currentMediaItem, repeatMode)

            // If there is no next track and we're not looping, cancel any pending transition and stop.
            if (transitionTarget == null) {
                Timber.tag("TransitionDebug").d(
                    "No next track (currentIndex=%d, count=%d, repeatMode=%d). No transition.",
                    player.currentMediaItemIndex,
                    player.mediaItemCount,
                    repeatMode,
                )
                engine.cancelNext()
                return@launch
            }

            val nextMediaItem = transitionTarget.mediaItem

            val playlistId = currentMediaItem.mediaMetadata.extras?.getString("playlistId")
            val fromTrackId = currentMediaItem.mediaId
            val toTrackId = nextMediaItem.mediaId

            Timber.tag("TransitionDebug").d("Resolving settings for playlistId=%s, %s -> %s", playlistId, fromTrackId, toTrackId)

            // Check global crossfade toggle first
            val isCrossfadeEnabledFlow = userPreferencesRepository.isCrossfadeEnabledFlow

            // Use collectLatest to automatically cancel and restart the logic if settings change.
            val settingsFlow = if (playlistId != null) {
                transitionRepository.resolveTransitionSettings(playlistId, fromTrackId, toTrackId)
            } else {
                Timber.tag("TransitionDebug").d("Missing playlistId. Using global settings.")
                transitionRepository.getGlobalSettings().map {
                    TransitionResolution(
                        settings = it,
                        source = TransitionSource.GLOBAL_DEFAULT
                    )
                }
            }

            combine(settingsFlow, isCrossfadeEnabledFlow, smartCrossfade.enabled) { resolution, isEnabled, isSmartEnabled ->
                Triple(resolution, isEnabled, isSmartEnabled)
            }.distinctUntilChanged() // Crucial: prevents restarting the job if the same settings are emitted again
            .collectLatest { (resolution, isEnabled, isSmartEnabled) ->

                val settings = resolution.settings
                Timber.tag("TransitionDebug").d(
                    "Settings resolved: Mode=%s, Duration=%dms, GlobalEnabled=%s, Source=%s",
                    settings.mode, settings.durationMs, isEnabled, resolution.source
                )

                val isGloballyDisabled = resolution.source == TransitionSource.GLOBAL_DEFAULT && !isEnabled

                // If globally disabled and we are using the global defaults, use no transition.
                if (isGloballyDisabled) {
                    Timber.tag("TransitionDebug").d("Crossfade globally disabled. Using default gap.")
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    return@collectLatest
                }

                // If transition is disabled or has no duration, do nothing.
                if (settings.mode == TransitionMode.NONE || settings.durationMs <= 0) {
                    Timber.tag("TransitionDebug").d("Transition disabled or zero duration.")
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    return@collectLatest
                }

                // Smart crossfade: both songs are files on the phone, and this exact pair has no
                // transition the user set by hand.
                val smartPair = if (isSmartEnabled && resolution.source != TransitionSource.PLAYLIST_SPECIFIC) {
                    smartCrossfade.pairFor(currentMediaItem, nextMediaItem)
                } else {
                    null
                }
                if (smartPair?.noCrossfadeExpected == true && advancesNaturallyTo(player, nextMediaItem, repeatMode)) {
                    Timber.tag("TransitionDebug").d("Smart crossfade: next album track or a very short song. Playing gaplessly.")
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    return@collectLatest
                }
                val smartEdges = smartPair?.let { awaitSmartEdges(player, it) }

                Timber.tag("TransitionDebug").d("Preparing next track for overlap: %s", nextMediaItem.mediaId)
                engine.prepareNext(transitionTarget, smartEdges?.incomingStartMs ?: 0L)

                // Wait for the player to report a valid duration.
                var duration = player.duration
                while ((duration == C.TIME_UNSET || duration <= 0) && isActive) {
                    delay(500)
                    duration = player.duration
                    Timber.tag("TransitionDebug").v("Waiting for duration... (%d)", duration)
                }

                if (!isActive) return@collectLatest

                val minFade = 500L
                val guardWindow = 150L

                if (duration < minFade + guardWindow) {
                    Timber.tag("TransitionDebug").w("Track too short for crossfade (duration=%d).", duration)
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(false)
                    return@collectLatest
                }

                val plan = if (smartPair != null && smartEdges != null) {
                    smartCrossfade.plan(smartPair, smartEdges, duration, settings.durationMs)
                } else {
                    null
                }
                if (plan?.kind == CrossfadePlan.Kind.NONE && advancesNaturallyTo(player, nextMediaItem, repeatMode)) {
                    Timber.tag("TransitionDebug").d("Smart crossfade: no crossfade (%s). Playing gaplessly.", plan?.reason)
                    engine.cancelNext()
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    return@collectLatest
                }
                // Null: the fixed crossfade below, exactly as without smart crossfade.
                val smartPlan = plan?.takeIf { it.kind == CrossfadePlan.Kind.SMART }

                val maxFadeDuration = (duration - guardWindow).coerceAtLeast(minFade)
                val effectiveDuration = (smartPlan?.overlapMs ?: settings.durationMs.toLong())
                    .coerceAtLeast(minFade)
                    .coerceAtMost(maxFadeDuration)

                // The fade ends with the song, or where a smart plan says its sound ends.
                val transitionPoint = (smartPlan?.startPositionMs ?: (duration - effectiveDuration))
                    .coerceIn(0L, duration - effectiveDuration)
                val fadeEnd = transitionPoint + effectiveDuration
                if (smartPlan != null) {
                    Timber.tag("TransitionDebug").d(
                        "Smart plan: %s, incoming from %d ms, curves out=%.2f in=%.2f",
                        smartPlan.reason, smartPlan.incomingStartMs,
                        smartPlan.curves?.outgoing?.bend ?: 1f, smartPlan.curves?.incoming?.bend ?: 1f
                    )
                }

                Timber.tag("TransitionDebug").d(
                    "Scheduled %s at %d ms (SongDur: %d). Fade duration: %d ms",
                    settings.mode, transitionPoint, duration, effectiveDuration
                )

                // --- CRITICAL FIX: Enable Pause At End ---
                // We want to control the transition manually, so we prevent auto-advance.
                engine.setPauseAtEndOfMediaItems(shouldPause = true)
                Timber.tag("TransitionDebug").d("Enabled pauseAtEndOfMediaItems to prevent auto-skip.")

                if (transitionPoint <= player.currentPosition) {
                    val remaining = remainingForFade(fadeEnd, duration, player.currentPosition)
                    if (remaining > 0L) {
                        val adjustedDuration = remaining.coerceAtMost(effectiveDuration)
                        Timber.tag("TransitionDebug").w("Already past transition point! Triggering immediately.")
                        if (smartPlan != null) pendingSmartOutgoing = currentMediaItem
                        engine.performTransition(settings.copy(durationMs = adjustedDuration.toInt()), smartPlan?.curves)
                    } else {
                        Timber.tag("TransitionDebug").w("Too close to end (%d ms left). Skipping to avoid glitch.", remaining)
                        engine.cancelNext()
                        engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    }
                    return@collectLatest
                }

                // Wait loop with adaptive sleep. 250ms near-end cadence still lands the crossfade
                // within ±125ms of the target — imperceptible for a multi-second overlap, and 5×
                // fewer wakeups in the last second of every track.
                while (player.currentPosition < transitionPoint && isActive) {
                    // Paused or buffering: the position cannot advance, so wait for playback
                    // instead of polling (this loop used to spin at up to 20 Hz while paused).
                    if (!player.isPlaying) {
                        awaitPlaying(player)
                        continue
                    }
                    val remaining = transitionPoint - player.currentPosition
                    val sleep = when {
                        remaining > 5000 -> 1000L
                        remaining > 1000 -> 250L
                        else -> 50L
                    }.coerceAtMost(remaining).coerceAtLeast(1L)
                    if (remaining < 2000 && remaining % 500 < 50) {
                        Timber.tag("TransitionDebug").v("Countdown: %d ms to transition", remaining)
                    }
                    delay(sleep)
                }

                // Final check to ensure the job wasn't cancelled while waiting.
                if (isActive) {
                    val remaining = remainingForFade(fadeEnd, duration, player.currentPosition)
                    if (remaining > 0L) {
                        val adjustedDuration = remaining.coerceAtMost(effectiveDuration)
                        Timber.tag("TransitionDebug").d("FIRING TRANSITION NOW!")
                        if (smartPlan != null) pendingSmartOutgoing = currentMediaItem
                        engine.performTransition(settings.copy(durationMs = adjustedDuration.toInt()), smartPlan?.curves)
                    } else {
                        Timber.tag("TransitionDebug").w("Too close to end (%d ms left). Skipping to avoid glitch.", remaining)
                        engine.cancelNext()
                        engine.setPauseAtEndOfMediaItems(shouldPause = false)
                    }
                } else {
                    Timber.tag("TransitionDebug").d("Job cancelled before firing.")
                    engine.setPauseAtEndOfMediaItems(shouldPause = false)
                }
            }
        }
    }

    /** Time left for a fade that should end at [fadeEnd]; past that point, what is left of the song. */
    private fun remainingForFade(fadeEnd: Long, duration: Long, position: Long): Long =
        (fadeEnd - position).takeIf { it > 0L } ?: (duration - position).coerceAtLeast(0L)

    /**
     * True when the player itself moves on to [next] at the end of the current song, so leaving
     * the transition out gives gapless playback (false at the end of a windowed queue).
     */
    private fun advancesNaturallyTo(player: Player, next: MediaItem, repeatMode: Int): Boolean {
        if (repeatMode == Player.REPEAT_MODE_ONE) return false
        val index = player.nextMediaItemIndex
        if (index == C.INDEX_UNSET || index !in 0 until player.mediaItemCount) return false
        return player.getMediaItemAt(index).mediaId == next.mediaId
    }

    /**
     * What smart crossfade knows about the two songs. A song not yet learned is analysed now,
     * in the background, when playback is running and the transition is still far away;
     * otherwise only what is already known is used. Null on any error: fixed crossfade.
     */
    private suspend fun awaitSmartEdges(player: Player, pair: SmartCrossfade.TrackPair): SmartCrossfade.Edges? {
        return try {
            val known = smartCrossfade.edges(pair, analyse = false)
            if (!known.pending) return known
            val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: pair.outgoing.durationHintMs
            val budget = if (duration > 0L) {
                duration - player.currentPosition - SMART_ANALYSIS_RESERVE_MS
            } else {
                SMART_ANALYSIS_MAX_WAIT_MS
            }
            if (budget <= 0L) return known
            // No analysis while paused.
            awaitPlaying(player)
            withTimeoutOrNull(budget.coerceAtMost(SMART_ANALYSIS_MAX_WAIT_MS)) {
                smartCrossfade.edges(pair, analyse = true)
            } ?: known
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("TransitionDebug").w(e, "Smart crossfade lookup failed. Using the fixed crossfade.")
            null
        }
    }

    /**
     * The small feedback loop: going straight back to the song a smart transition just left
     * suggests the overlap cut into it, so that song's overlap is shortened a little.
     */
    private fun noteGoBackAfterSmartTransition(mediaItem: MediaItem?, reason: Int) {
        val (outgoing, swappedAtMs) = lastSmartSwap ?: return
        if (SystemClock.elapsedRealtime() - swappedAtMs > SMART_GO_BACK_WINDOW_MS) {
            lastSmartSwap = null
            return
        }
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && mediaItem?.mediaId == outgoing.mediaId) {
            lastSmartSwap = null
            smartCrossfade.onWentBackAfterTransition(outgoing)
        }
    }

    /** Suspends until [player] is playing. Main thread only, like every player call here. */
    private suspend fun awaitPlaying(player: Player) {
        if (player.isPlaying) return
        suspendCancellableCoroutine { continuation ->
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!isPlaying) return
                    player.removeListener(this)
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
            player.addListener(listener)
            continuation.invokeOnCancellation { runCatching { player.removeListener(listener) } }
        }
    }

    /**
     * Cleans up resources and listeners.
     */
    fun release() {
        Timber.tag("TransitionDebug").d("Releasing controller.")
        transitionSchedulerJob?.cancel()
        engine.removePlayerSwapListener(swapListener)
        transitionListener?.let { currentObservedPlayer?.removeListener(it) }
        transitionListener = null
        currentObservedPlayer = null
        scope.cancel()
    }
}
