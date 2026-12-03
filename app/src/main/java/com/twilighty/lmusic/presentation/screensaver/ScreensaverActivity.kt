package com.twilighty.lmusic.presentation.screensaver

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.twilighty.lmusic.data.screensaver.Bedside
import com.twilighty.lmusic.data.screensaver.ScreensaverMode
import com.twilighty.lmusic.data.screensaver.ScreensaverPreferences
import com.twilighty.lmusic.data.screensaver.ScreensaverWeatherRepository
import com.twilighty.lmusic.data.sleep.SleepController
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import androidx.compose.runtime.CompositionLocalProvider
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Full-screen, OLED-friendly standby screen, in one of two modes ([ScreensaverMode], from the intent):
 *
 * - **Standby** (default): landscape clock, date, weather and now playing. Keeps the screen on only
 *   while charging.
 * - **Bedside** ([BedsideClock.open]): the dim clock shown while a sleep timer runs, portrait or
 *   landscape. The window brightness is lowered while it shows, and the screen is kept on only
 *   while the timer counts down. When the timer ends it lets go of the screen, so the phone turns
 *   it off after its normal timeout, and closes once the screen is off. Back closes it and leaves
 *   the timer running.
 *
 * Closing it returns to the app. Neither mode shows over the lock screen.
 */
@AndroidEntryPoint
class ScreensaverActivity : ComponentActivity() {

    @Inject lateinit var preferences: ScreensaverPreferences
    @Inject lateinit var weatherRepository: ScreensaverWeatherRepository
    @Inject lateinit var bedside: BedsideController
    @Inject lateinit var sleepController: SleepController

    private lateinit var session: ScreensaverSession
    private var mode = ScreensaverMode.STANDBY

    private val bedsideUi = MutableStateFlow(BedsideUiState())
    private val bedsideBatteryHint = MutableStateFlow(false)
    private var keepingScreenOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        mode = ScreensaverMode.fromExtra(intent?.getStringExtra(ScreensaverMode.EXTRA))
        session = ScreensaverSession(applicationContext, preferences, weatherRepository, lifecycleScope)
        ScreensaverState.active = true
        ScreensaverState.bedside = mode == ScreensaverMode.BEDSIDE

        if (mode == ScreensaverMode.BEDSIDE) {
            // The manifest locks this activity to landscape for standby; the bedside clock follows
            // the phone (and the user's rotation lock) instead.
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            setWindowBrightness(Bedside.WINDOW_BRIGHTNESS)
            runBedside()
            setContent {
                CompositionLocalProvider(LocalLMusicHaptics provides LMusicHaptics.get()) {
                    val ui by bedsideUi.collectAsState()
                    val nowPlaying by session.nowPlaying.collectAsState()
                    val settings by session.settings.collectAsState()
                    val charging by session.charging.collectAsState()
                    val batteryHint by bedsideBatteryHint.collectAsState()
                    BedsideRoot(
                        ui = ui,
                        nowPlaying = nowPlaying,
                        shiftIntervalSec = settings.shiftIntervalSec,
                        showBatteryHint = batteryHint && !charging,
                        onPlayPause = {
                            if (ui.timer.lofiPlaying != null) bedside.toggleLofi() else session.playPause()
                        },
                        onExtend = { bedside.extend(ui.timer) },
                        onEndNow = {
                            bedside.endNow(ui.timer, pauseMusic = session::pause)
                            finish()
                        },
                        onExit = { finish() },
                    )
                }
            }
            return
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                session.charging.collect { charging ->
                    if (charging) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        setContent {
            CompositionLocalProvider(LocalLMusicHaptics provides LMusicHaptics.get()) {
                ScreensaverRoot(session = session, autoExit = true, onExit = { finish() })
            }
        }
    }

    /**
     * Drives the bedside clock while it is visible: works out the phase, holds the screen on only
     * while the timer runs, and redraws at minute boundaries (see [Bedside.nextWakeDelayMs]).
     */
    private fun runBedside() {
        val openedAt = SystemClock.elapsedRealtime()
        var everRan = false
        var firstSeenAt: Long? = null

        // The battery line: once ever, and only if the phone is not charging when the clock opens.
        lifecycleScope.launch {
            if (Bedside.showBatteryHint(isDeviceCharging(applicationContext), sleepController.bedsideBatteryHintShown())) {
                bedsideBatteryHint.value = true
                sleepController.markBedsideBatteryHintShown()
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // False again each time the screen comes back (after the display was off, or Home).
                var ranThisStart = false
                bedside.timer.collectLatest { timer ->
                    while (true) {
                        val now = System.currentTimeMillis()
                        val phase = Bedside.phase(timer.endsAt, now, everRan, SystemClock.elapsedRealtime() - openedAt)
                        if (phase == Bedside.Phase.RUNNING) {
                            everRan = true
                            ranThisStart = true
                            if (firstSeenAt == null) firstSeenAt = now
                        }
                        setKeepScreenOn(Bedside.keepScreenOn(phase))
                        if (phase == Bedside.Phase.ENDED && !ranThisStart) {
                            // No timer ever appeared, or it ended while the screen was off:
                            // there is nothing left to show.
                            finish()
                            return@collectLatest
                        }
                        bedsideUi.value = BedsideUiState(phase, timer, now, firstSeenAt)
                        delay(
                            // After the end only the clock is left to update, once a minute.
                            if (phase == Bedside.Phase.ENDED) Bedside.nextWakeDelayMs(now, endsAt = now)
                            else Bedside.nextWakeDelayMs(now, timer.endsAt)
                        )
                    }
                }
            }
        }
    }

    private fun setKeepScreenOn(on: Boolean) {
        if (on == keepingScreenOn) return
        keepingScreenOn = on
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Window-only brightness (0…1), or [WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE] for the system's. */
    private fun setWindowBrightness(level: Float) {
        runCatching { window.attributes = window.attributes.apply { screenBrightness = level } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Asked for the other mode while open (single top): start over in that mode.
        if (ScreensaverMode.fromExtra(intent.getStringExtra(ScreensaverMode.EXTRA)) != mode) {
            setIntent(intent)
            recreate()
        }
    }

    override fun onStart() {
        super.onStart()
        session.start(withWeather = mode == ScreensaverMode.STANDBY)
    }

    override fun onStop() {
        session.stop()
        // The timer is over and the screen went off (or the user left): do not come back to a
        // clock that has nothing to count.
        if (mode == ScreensaverMode.BEDSIDE && bedsideUi.value.phase == Bedside.Phase.ENDED) finish()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        if (mode == ScreensaverMode.BEDSIDE) {
            setKeepScreenOn(false)
            setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
            if (isFinishing) ScreensaverState.bedside = false
        }
        ScreensaverState.active = false
        super.onDestroy()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, ScreensaverActivity::class.java)
                if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }
}

/** Whether the screensaver activity is currently open (so the app does not offer it again). */
object ScreensaverState {
    @Volatile var active: Boolean = false

    /** The bedside clock (sleep variant) is open, so a new sleep timer does not open a second one. */
    @Volatile var bedside: Boolean = false
}
