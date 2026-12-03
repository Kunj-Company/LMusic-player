package com.twilighty.lmusic.data.gestures

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.media3.common.Player
import com.twilighty.lmusic.data.crash.SafeMode
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.haptics.LMusicHapticsEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Phone-motion gestures for playback: shake for the next song, turn face-down to pause (and optionally
 * resume when turned face-up). Both work with the screen off / locked while music plays.
 *
 * Sensors are registered only while a gesture is enabled AND music is playing (plus a short
 * [PAUSE_GRACE_MS] after it stops, or while a face-down pause waits to resume) and are
 * unregistered otherwise. ONE accelerometer registration feeds both detectors:
 * - shake armed: 50 Hz (well under the 200 Hz limit that needs HIGH_SAMPLING_RATE_SENSORS);
 * - face-down only: 50 Hz with the screen on (the pause should follow within half a second of
 *   the phone coming to rest), 20 Hz with it off;
 * - screen off: batched for at most 0.2 s. The wake-up accelerometer is used when its FIFO can batch;
 *   otherwise the normal one plus a partial wake lock, because with audio offload (and always
 *   while paused) the CPU sleeps and a non-wake-up sensor then delivers nothing. A proximity
 *   sensor runs alongside: while it reads near (pocket / bag) shake drops the accelerometer
 *   entirely until it reads far. A firmer, longer shake is required with the screen off.
 * Detectors use event timestamps, so batching or a busy main thread only delays detection.
 * Nothing runs in safe mode. MusicService is a mediaPlayback foreground service while playing,
 * so background sensor access is allowed.
 *
 * Lifecycle: [attach] from MusicService.onCreate, [onIsPlayingChanged] from the player listener,
 * [detach] in onDestroy. Everything (sensor callbacks, detectors, player calls) runs on the main
 * thread, which is the player's thread; the detectors are a few float operations per sample.
 * The constructor does no work.
 */
@Singleton
class GestureController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: GesturePreferences,
    private val hapticsEngine: dagger.Lazy<LMusicHapticsEngine>,
) {
    /** What the controller needs from the playback service. */
    interface Host {
        /** The player currently published to the media session. */
        fun currentPlayer(): Player?

        /** No longer called (shake is a plain next now); kept so MusicService's Host still compiles. */
        fun setShuffleEnabled(enabled: Boolean)
    }

    /**
     * The single accelerometer registration shared by shake and face-down. [shake] / [face] say
     * which detectors its samples feed; any change re-registers it. [screenOff] selects the firmer
     * shake rule and the pocket check; [wakeLock] says the CPU is kept awake for it.
     */
    private data class AccelRegistration(
        val sensor: Sensor,
        val samplingUs: Int,
        val latencyUs: Int,
        val shake: Boolean,
        val face: Boolean,
        val screenOff: Boolean,
        val wakeLock: Boolean,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var scope: CoroutineScope? = null
    private var host: Host? = null
    private var settings = GestureSettings()

    private val sensorManager: SensorManager? by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    private val powerManager: PowerManager? by lazy {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    private val wakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LMusic:Gestures")
                ?.apply { setReferenceCounted(false) }
        }.getOrNull()
    }

    private val shakeDetector = ShakeDetector()
    private val faceDownDetector = FaceDownDetector()
    private val proximity = ProximityTimeline()
    private val flipPause = FlipPauseLatch(RESUME_WINDOW_MS)

    private var accelRegistration: AccelRegistration? = null

    /** Per-axis range of the registered accelerometer (0 = unknown), to keep thresholds reachable. */
    private var accelMaxRangeMs2 = 0f

    /** Whether each detector currently receives samples. */
    private var shakeListening = false
    private var faceListening = false
    private var proximityRegistered = false
    private var screenReceiverRegistered = false
    private var screenOn = true

    /** When playback last stopped (for the short grace before sensors stop). */
    private var stoppedAtMs: Long? = null

    private val evaluateRunnable = Runnable { evaluate() }

    // ------------------------------------------------------------------------------ lifecycle

    fun attach(host: Host) {
        if (this.host != null) detach()
        this.host = host
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        newScope.launch {
            runCatching {
                preferences.settings.collect { newSettings ->
                    settings = newSettings
                    updateShakeThresholds()
                    if (!newSettings.faceDownToPause || !newSettings.resumeWhenFaceUp) flipPause.clear()
                    evaluate()
                }
            }.onFailure { Timber.tag(TAG).w(it, "Gesture settings unavailable") }
        }
    }

    fun detach() {
        mainHandler.removeCallbacksAndMessages(null)
        scope?.cancel()
        scope = null
        host = null
        flipPause.clear()
        stoppedAtMs = null
        settings = GestureSettings()
        applySensors(wantShake = false, wantFace = false, keepFaceDown = false)
        unregisterProximity()
        unregisterScreenReceiver()
        releaseWakeLock()
    }

    fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            // Playing again (by the gesture or any other way): a later face-up must not "resume".
            flipPause.clear()
            stoppedAtMs = null
        } else if (stoppedAtMs == null) {
            stoppedAtMs = SystemClock.elapsedRealtime()
        }
        evaluate()
    }

    // ------------------------------------------------------------------------------ state

    private fun waitingToResume(): Boolean {
        if (!settings.faceDownToPause || !settings.resumeWhenFaceUp) return false
        return flipPause.isWaiting(SystemClock.elapsedRealtime())
    }

    /** Milliseconds left in the after-pause grace, or 0 when it is over / not stopped. */
    private fun graceRemainingMs(): Long {
        val stoppedAt = stoppedAtMs ?: return 0L
        val remaining = PAUSE_GRACE_MS - (SystemClock.elapsedRealtime() - stoppedAt)
        if (remaining <= 0L) {
            stoppedAtMs = null
            return 0L
        }
        return remaining
    }

    /** Registers / unregisters everything to match the current state. Main thread only. */
    private fun evaluate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post(evaluateRunnable)
            return
        }
        runCatching {
            val attached = host != null
            val safe = SafeMode.isActive(context)
            val isPlaying = host?.currentPlayer()?.isPlaying == true
            if (isPlaying) stoppedAtMs = null
            val grace = if (isPlaying) 0L else graceRemainingMs()
            val active = isPlaying || grace > 0L
            val waiting = waitingToResume()
            val couldUseSensors = attached && !safe && settings.anySensorGesture && (active || waiting)

            if (couldUseSensors) registerScreenReceiver() else unregisterScreenReceiver()

            val wantShake = couldUseSensors && settings.shakeToShuffle && active
            // While a face-down pause waits to resume, the accelerometer stays registered (also
            // with the screen off) for at most RESUME_WINDOW_MS.
            val wantFace = couldUseSensors && settings.faceDownToPause && (active || waiting)

            // Proximity: pocket check for screen-off shakes; "screen against something" for face-down.
            if (wantFace || (wantShake && !screenOn)) registerProximity() else unregisterProximity()
            applySensors(wantShake, wantFace, keepFaceDown = waiting)

            val holdsWakeLock = accelRegistration?.wakeLock == true
            // The lock has a timeout as a safety net; renew it while it is still needed.
            if (holdsWakeLock) acquireWakeLock()

            mainHandler.removeCallbacks(evaluateRunnable)
            val recheckIn = buildList {
                if (grace > 0L) add(grace)
                if (waiting) add(flipPause.remainingMs(SystemClock.elapsedRealtime()))
                if (holdsWakeLock) add(WAKE_LOCK_RENEW_MS)
            }.minOrNull()
            // Re-check when the grace / resume window ends, so the sensors stop.
            if (recheckIn != null) mainHandler.postDelayed(evaluateRunnable, recheckIn.coerceAtLeast(500L))
        }.onFailure { Timber.tag(TAG).w(it, "Gesture evaluate failed") }
    }

    // ------------------------------------------------------------------------------ screen

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            screenOn = when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> false
                Intent.ACTION_SCREEN_ON -> true
                else -> screenOn
            }
            evaluate()
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        screenOn = powerManager?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            context.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }.onFailure { Timber.tag(TAG).w(it, "Screen receiver failed") }
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { context.unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    // ------------------------------------------------------------------------------ sensors

    /**
     * Matches the accelerometer registration to what is wanted. With the screen off, while
     * proximity reads near (pocket / bag), shake does not need the accelerometer at all, so it is
     * dropped (or slowed to the face-down rate) until proximity reads far again.
     * Detectors are reset only when they start or stop listening, never on a rate/mode change, so
     * a face-down placement in progress (the screen turns off, proximity turns near as it touches
     * the table) still counts.
     */
    private fun applySensors(wantShake: Boolean, wantFace: Boolean, keepFaceDown: Boolean) {
        val sm = sensorManager
        val screenOff = !screenOn
        val shake = wantShake && !(screenOff && proximity.latest == true)
        val registration = if (sm != null && (shake || wantFace)) {
            registerAccel(sm, shake = shake, face = wantFace, screenOff = screenOff)
        } else {
            unregisterAccel()
            null
        }
        val shakeNow = registration?.shake == true
        val faceNow = registration?.face == true

        if (shakeNow != shakeListening) {
            shakeDetector.reset()
            shakeListening = shakeNow
        }
        if (faceNow != faceListening) {
            faceDownDetector.reset(keepFaceDown = keepFaceDown)
            faceListening = faceNow
        }
    }

    /**
     * Shake needs ~50 Hz (a stroke of a shake lasts 50-100 ms; SENSOR_DELAY_UI's ~15 Hz misses
     * most of them). Face-down uses 50 Hz too with the screen on and 20 Hz with it off: its rest
     * time is only 0.3 s on a table, so slow sampling or long batches would dominate the delay.
     *
     * Screen off: the wake-up accelerometer is used when its FIFO can hold at least half the
     * wanted batch; it then wakes the CPU about once per batch. Without one, the normal
     * accelerometer only delivers while the CPU is awake, and with audio offload the CPU sleeps
     * during playback (and always while paused, waiting for a face-up), so a partial wake lock
     * is held for as long as that registration lasts.
     */
    private fun registerAccel(sm: SensorManager, shake: Boolean, face: Boolean, screenOff: Boolean): AccelRegistration? {
        val samplingUs = if (shake || !screenOff) FAST_SAMPLING_US else FACE_OFF_SAMPLING_US
        val wantedLatencyUs = if (screenOff) SCREEN_OFF_LATENCY_US else 0
        var wakeUpChoice: Sensor? = null
        var latencyUs = wantedLatencyUs
        if (screenOff) {
            val wakeUp = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
            if (wakeUp != null) {
                val fifoLatencyUs = (wakeUp.fifoMaxEventCount - FIFO_MARGIN_EVENTS).toLong() * samplingUs
                if (fifoLatencyUs >= wantedLatencyUs / 2) {
                    wakeUpChoice = wakeUp
                    latencyUs = minOf(wantedLatencyUs.toLong(), fifoLatencyUs).toInt()
                }
            }
        }
        val sensor: Sensor? = wakeUpChoice ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null) {
            unregisterAccel()
            return null
        }
        val wanted = AccelRegistration(
            sensor = sensor,
            samplingUs = samplingUs,
            latencyUs = latencyUs,
            shake = shake,
            face = face,
            screenOff = screenOff,
            wakeLock = screenOff && !sensor.isWakeUpSensor,
        )
        if (accelRegistration == wanted) return wanted
        unregisterAccel()
        val ok = runCatching {
            sm.registerListener(accelListener, wanted.sensor, wanted.samplingUs, wanted.latencyUs)
        }.getOrDefault(false)
        if (!ok) return null
        accelRegistration = wanted
        accelMaxRangeMs2 = wanted.sensor.maximumRange
        updateShakeThresholds()
        if (wanted.wakeLock) acquireWakeLock()
        return wanted
    }

    private fun unregisterAccel() {
        releaseWakeLock()
        if (accelRegistration == null) return
        runCatching { sensorManager?.unregisterListener(accelListener) }
        accelRegistration = null
    }

    private fun updateShakeThresholds() {
        val sensitivity = settings.shakeSensitivity
        shakeDetector.thresholdMs2 = usableShakeThresholdMs2(sensitivity.thresholdMs2, accelMaxRangeMs2)
        shakeDetector.strictThresholdMs2 = usableShakeThresholdMs2(sensitivity.screenOffThresholdMs2, accelMaxRangeMs2)
    }

    private fun acquireWakeLock() {
        runCatching { wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS) }
            .onFailure { Timber.tag(TAG).w(it, "Gesture wake lock failed") }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
    }

    /**
     * Sensor event time in milliseconds on the elapsedRealtime clock. A sensor that stamps events
     * on another clock (seen on a few old HALs) falls back to "now", so the detectors' timing and
     * the proximity timeline stay on one clock.
     */
    private fun eventTimeMs(event: SensorEvent): Long {
        val stamped = event.timestamp / 1_000_000L
        val now = SystemClock.elapsedRealtime()
        return if (stamped > now + CLOCK_SANITY_MS || stamped < now - CLOCK_SANITY_MS) now else stamped
    }

    /** Accelerometer samples (possibly a whole batch at once; times come from the events). */
    private val accelListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val v = event.values
            if (v.size < 3) return
            val registration = accelRegistration ?: return
            val timeMs = eventTimeMs(event)
            val near = proximity.at(timeMs)
            if (registration.shake) {
                val fired = shakeDetector.onSample(
                    v[0], v[1], v[2], timeMs,
                    strict = registration.screenOff,
                    blocked = registration.screenOff && near == true,
                )
                if (fired) onShake(screenOffShake = registration.screenOff)
            }
            if (registration.face) onFaceSample(v[0], v[1], v[2], timeMs, near)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    // ------------------------------------------------------------------------------ shake

    /** A shake is a plain "next": no shuffle. At the end of the queue it does nothing, like the next button. */
    private fun onShake(screenOffShake: Boolean) {
        if (screenOffShake && proximity.latest == true) return
        val player = host?.currentPlayer() ?: return
        // Also while the next song buffers; not while paused or when focus is lost.
        val playing = player.isPlaying ||
            (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
        if (!playing || !player.hasNextMediaItem()) return
        // Felt with the screen off too (MusicService is a foreground service while playing).
        haptics().skip()
        runCatching { player.seekToNextMediaItem() }
            .onFailure { Timber.tag(TAG).w(it, "Shake skip failed") }
    }

    // ------------------------------------------------------------------------------ face-down

    /** Raw accelerometer: the detector itself requires the vector to be still (≈ gravity). */
    private fun onFaceSample(x: Float, y: Float, z: Float, timeMs: Long, near: Boolean?) {
        when (faceDownDetector.onSample(x, y, z, timeMs, near, proximityReliable = proximity.everNear)) {
            FaceDownDetector.Event.FACE_DOWN -> onFaceDown()
            FaceDownDetector.Event.FACE_UP -> onFaceUp()
            null -> Unit
        }
    }

    private fun onFaceDown() {
        val player = host?.currentPlayer() ?: return
        if (!player.isPlaying) return
        // A clear double tap, so it is felt through a table with the screen off.
        haptics().success()
        // Mark before pausing: pause() can call back into onIsPlayingChanged synchronously.
        if (settings.resumeWhenFaceUp) flipPause.onFlipPaused(SystemClock.elapsedRealtime())
        player.pause()
        evaluate()
    }

    private fun onFaceUp() {
        // Resume only when the face-down gesture paused it, the setting is on and the window is open.
        val resume = flipPause.consumeResume(SystemClock.elapsedRealtime()) &&
            settings.faceDownToPause && settings.resumeWhenFaceUp
        if (resume) {
            val player = host?.currentPlayer()
            if (player != null && !player.isPlaying) {
                haptics().toggleOn()
                player.play()
            }
        }
        evaluate()
    }

    // ------------------------------------------------------------------------------ proximity

    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val distance = event.values.firstOrNull() ?: return
            val range = event.sensor.maximumRange
            val near = distance < range && distance < PROXIMITY_NEAR_CM
            val changed = proximity.latest != near
            proximity.update(near, eventTimeMs(event))
            // Screen off: near drops the shake accelerometer, far brings it back.
            if (changed && !screenOn) evaluate()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun registerProximity() {
        if (proximityRegistered) return
        val sm = sensorManager ?: return
        proximity.clear()
        // The default proximity sensor is the wake-up one: it reports changes (cheap) and still
        // reports them while the CPU sleeps, which a pocket check with the screen off needs.
        val sensor = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)
            ?: sm.getDefaultSensor(Sensor.TYPE_PROXIMITY, false)
            ?: return
        proximityRegistered = runCatching {
            // On-change sensor, but some report no faster than the rate asked for: the face-down
            // pause waits for "near", so ask for a short period (still far below the 200 Hz cap).
            sm.registerListener(proximityListener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)
    }

    private fun unregisterProximity() {
        if (!proximityRegistered) return
        runCatching { sensorManager?.unregisterListener(proximityListener) }
        proximityRegistered = false
        proximity.clear()
    }

    // ------------------------------------------------------------------------------ helpers

    private fun haptics(): LMusicHaptics =
        LMusicHapticsEngine.current() ?: runCatching<LMusicHaptics> { hapticsEngine.get() }.getOrElse { LMusicHaptics.get() }

    private companion object {
        const val TAG = "GestureController"
        // Only resume if flipped back soon; after this the user presses play themselves.
        const val RESUME_WINDOW_MS = 2 * 60 * 1000L
        // Keep listening briefly after playback stops (track changes, buffering).
        const val PAUSE_GRACE_MS = 3_000L
        const val PROXIMITY_NEAR_CM = 5f
        const val FAST_SAMPLING_US = 20_000 // 50 Hz: shake (screen on and off), face-down with the screen on
        const val FACE_OFF_SAMPLING_US = 50_000 // 20 Hz
        // At most five CPU wake-ups per second; a gesture is noticed up to this late.
        const val SCREEN_OFF_LATENCY_US = 200_000
        // Safety net only: the lock is renewed while needed and released with the registration.
        const val WAKE_LOCK_TIMEOUT_MS = 10 * 60 * 1000L
        const val WAKE_LOCK_RENEW_MS = 9 * 60 * 1000L
        const val CLOCK_SANITY_MS = 10_000L
        const val FIFO_MARGIN_EVENTS = 10
    }
}
