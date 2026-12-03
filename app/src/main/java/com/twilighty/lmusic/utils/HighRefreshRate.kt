package com.twilighty.lmusic.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/*
 * "Smooth motion": asks the system for the display's highest refresh rate.
 *
 * A Compose app normally renders at whatever rate the display runs at. Some phones (several
 * OnePlus, Oppo, Realme and Xiaomi builds) keep apps they do not know at 60 Hz unless the window
 * names a display mode, so the activity names the fastest mode at the current resolution.
 * Nothing is requested in battery saver, when the setting is off, or on a 60 Hz display.
 */

/** One display mode, without the platform class so the selection can be unit tested. */
data class DisplayModeSpec(
    val id: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float
)

/** Rates up to this count as 60 Hz (panels report values such as 60.000004 or 59.94). */
internal const val HIGH_REFRESH_RATE_THRESHOLD_HZ = 60.5f

/** Two reported rates closer than this are the same rate. */
private const val REFRESH_RATE_EPSILON_HZ = 0.01f

/**
 * The mode with the highest refresh rate among the modes that have the current mode's resolution,
 * or null when the current mode is not in [modes]. The current mode wins a tie, so nothing changes
 * when the display is already at its fastest.
 */
internal fun pickHighestRefreshRateMode(
    modes: List<DisplayModeSpec>,
    currentModeId: Int
): DisplayModeSpec? {
    val current = modes.firstOrNull { it.id == currentModeId } ?: return null
    var best = current
    for (mode in modes) {
        if (mode.width != current.width || mode.height != current.height) continue
        if (mode.refreshRate > best.refreshRate + REFRESH_RATE_EPSILON_HZ) best = mode
    }
    return best
}

/** True when the display can run faster than 60 Hz at its current resolution. */
internal fun supportsHighRefreshRate(modes: List<DisplayModeSpec>, currentModeId: Int): Boolean {
    val best = pickHighestRefreshRateMode(modes, currentModeId) ?: return false
    return best.refreshRate > HIGH_REFRESH_RATE_THRESHOLD_HZ
}

/**
 * The value for `WindowManager.LayoutParams.preferredDisplayModeId`: the fastest mode's id, or 0
 * (no preference, the system decides) when the setting is off, battery saver is on, or the display
 * has nothing above 60 Hz.
 */
internal fun resolvePreferredDisplayModeId(
    enabled: Boolean,
    powerSaveMode: Boolean,
    modes: List<DisplayModeSpec>,
    currentModeId: Int
): Int {
    if (!enabled || powerSaveMode) return 0
    val best = pickHighestRefreshRateMode(modes, currentModeId) ?: return 0
    return if (best.refreshRate > HIGH_REFRESH_RATE_THRESHOLD_HZ) best.id else 0
}

/** The "Smooth motion (high refresh rate)" setting. Plain preferences, on by default. */
class HighRefreshRateSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    /** The preferences keep only a weak reference: the caller must hold on to [listener]. */
    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "lmusic_display"
        const val KEY_ENABLED = "high_refresh_rate"
    }
}

/** The display's modes and its current mode id, or null when the display cannot be read. */
internal fun readDisplayModes(display: Display): Pair<List<DisplayModeSpec>, Int>? = runCatching {
    val modes = display.supportedModes.map { mode ->
        DisplayModeSpec(
            id = mode.modeId,
            width = mode.physicalWidth,
            height = mode.physicalHeight,
            refreshRate = mode.refreshRate
        )
    }
    modes to display.mode.modeId
}.getOrNull()

/** True when the display this context is shown on can run faster than 60 Hz. */
fun displaySupportsHighRefreshRate(context: Context): Boolean {
    val display = runCatching { context.display }.getOrNull()
        ?: runCatching {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
        ?: return false
    val (modes, currentModeId) = readDisplayModes(display) ?: return false
    return supportsHighRefreshRate(modes, currentModeId)
}

/**
 * Call once from the activity's `onCreate`. The preferred display mode is set again whenever the
 * activity resumes and when the display, battery saver or the setting changes while it is started.
 */
fun ComponentActivity.installHighRefreshRate() {
    lifecycle.addObserver(HighRefreshRateController(this))
}

private class HighRefreshRateController(
    private val activity: ComponentActivity
) : DefaultLifecycleObserver {

    private val settings = HighRefreshRateSettings(activity)
    private var listening = false
    private var receiverRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val ownDisplayId = runCatching { activity.display?.displayId }.getOrNull()
            if (ownDisplayId == null || ownDisplayId == displayId) apply()
        }
    }

    private val settingListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == HighRefreshRateSettings.KEY_ENABLED) apply()
        }

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            apply()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (listening) return
        listening = true
        runCatching {
            activity.getSystemService(DisplayManager::class.java)
                ?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        }
        settings.registerListener(settingListener)
        receiverRegistered = runCatching {
            ContextCompat.registerReceiver(
                activity,
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.isSuccess
    }

    override fun onResume(owner: LifecycleOwner) {
        apply()
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!listening) return
        listening = false
        runCatching {
            activity.getSystemService(DisplayManager::class.java)
                ?.unregisterDisplayListener(displayListener)
        }
        settings.unregisterListener(settingListener)
        if (receiverRegistered) {
            receiverRegistered = false
            runCatching { activity.unregisterReceiver(powerSaveReceiver) }
        }
    }

    private fun isPowerSaveMode(): Boolean = runCatching {
        activity.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    }.getOrDefault(false)

    /** Never throws: a display that cannot be read simply keeps the system's choice. */
    private fun apply() {
        runCatching {
            val window = activity.window ?: return
            val display = activity.display ?: return
            val (modes, currentModeId) = readDisplayModes(display) ?: return
            val target = resolvePreferredDisplayModeId(
                enabled = settings.isEnabled,
                powerSaveMode = isPowerSaveMode(),
                modes = modes,
                currentModeId = currentModeId
            )
            val attributes = window.attributes
            if (attributes.preferredDisplayModeId != target) {
                attributes.preferredDisplayModeId = target
                window.attributes = attributes
            }
        }
    }
}
