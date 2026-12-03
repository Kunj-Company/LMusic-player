package com.twilighty.lmusic.data.screensaver

// =====================================================================================
// Bedside clock (the sleep variant of the screensaver) — pure logic, no Android types,
// unit tested in app/src/test (BedsideLogicTest).
// =====================================================================================

/** Which screen [com.twilighty.lmusic.presentation.screensaver.ScreensaverActivity] shows. */
enum class ScreensaverMode(val extraValue: String) {
    /** The landscape standby screen (clock, weather, now playing). */
    STANDBY("standby"),

    /** The dim bedside clock shown while a sleep timer runs. */
    BEDSIDE("bedside");

    companion object {
        const val EXTRA = "com.twilighty.lmusic.extra.SCREENSAVER_MODE"

        /** Anything unknown or missing opens the normal standby screen. */
        fun fromExtra(value: String?): ScreensaverMode =
            entries.firstOrNull { it.extraValue == value } ?: STANDBY
    }
}

/** What the countdown line says. The UI turns it into text. */
sealed interface BedsideRemaining {
    /** No timer yet (it is still being set). */
    data object Starting : BedsideRemaining
    data object LessThanMinute : BedsideRemaining
    data class Minutes(val minutes: Int) : BedsideRemaining
    data class HoursMinutes(val hours: Int, val minutes: Int) : BedsideRemaining
    data object Ended : BedsideRemaining
}

object Bedside {
    /** Window brightness while the bedside clock shows (0…1; the system default is restored on exit). */
    const val WINDOW_BRIGHTNESS = 0.02f

    /** How long to wait for a timer that is still being set (calm mix search, lofi service start). */
    const val START_GRACE_MS = 20_000L

    /** The controls go back to near-invisible this long after the last tap. */
    const val CONTROLS_AWAKE_MS = 5_000L

    /** Opacity of the controls when they are not awake. */
    const val CONTROLS_RESTING_ALPHA = 0.14f

    const val EXTEND_MINUTES = 10

    private const val MINUTE_MS = 60_000L

    enum class Phase {
        /** Opened, the timer has not appeared yet. */
        WAITING,
        RUNNING,

        /** The timer ran out or was cancelled, or it never appeared. */
        ENDED,
    }

    /**
     * @param endsAt wall-clock end of the sleep timer, or null when none is set
     * @param everRan a running timer was seen since the screen opened
     * @param openForMs how long the screen has been open
     */
    fun phase(endsAt: Long?, nowMs: Long, everRan: Boolean, openForMs: Long): Phase = when {
        endsAt != null && nowMs < endsAt -> Phase.RUNNING
        everRan || endsAt != null -> Phase.ENDED
        openForMs < START_GRACE_MS -> Phase.WAITING
        else -> Phase.ENDED
    }

    /** The display is held on only while a timer is really counting down. */
    fun keepScreenOn(phase: Phase): Boolean = phase == Phase.RUNNING

    /** Minutes left, rounded up (59 s left is "1 min"). 0 when over or unset. */
    fun remainingMinutes(endsAt: Long?, nowMs: Long): Int {
        if (endsAt == null) return 0
        val ms = (endsAt - nowMs).coerceAtLeast(0L)
        return ((ms + MINUTE_MS - 1) / MINUTE_MS).toInt()
    }

    fun remaining(endsAt: Long?, nowMs: Long): BedsideRemaining {
        if (endsAt == null) return BedsideRemaining.Starting
        val ms = endsAt - nowMs
        if (ms <= 0L) return BedsideRemaining.Ended
        if (ms < MINUTE_MS) return BedsideRemaining.LessThanMinute
        val minutes = remainingMinutes(endsAt, nowMs)
        return if (minutes >= 60) BedsideRemaining.HoursMinutes(minutes / 60, minutes % 60)
        else BedsideRemaining.Minutes(minutes)
    }

    /**
     * How much of the timer is left (1 → 0), measured from when the bedside clock first saw it.
     * Adding time moves it back up.
     */
    fun remainingFraction(firstSeenAt: Long?, endsAt: Long?, nowMs: Long): Float {
        if (firstSeenAt == null || endsAt == null) return 0f
        val total = endsAt - firstSeenAt
        if (total <= 0L) return 0f
        return ((endsAt - nowMs).toFloat() / total).coerceIn(0f, 1f)
    }

    /** The new timer length when [addMinutes] is added to what is left. */
    fun extendedMinutes(endsAt: Long?, nowMs: Long, addMinutes: Int = EXTEND_MINUTES): Int =
        remainingMinutes(endsAt, nowMs) + addMinutes

    /**
     * When to redraw next: at the next clock minute, when the minutes-left number changes, or when
     * the timer ends — whichever is first. While waiting for a timer it checks once a second.
     * No per-second redraws while a timer runs.
     */
    fun nextWakeDelayMs(nowMs: Long, endsAt: Long?): Long {
        if (endsAt == null) return 1_000L
        val toClockMinute = MINUTE_MS - (nowMs % MINUTE_MS)
        val left = endsAt - nowMs
        if (left <= 0L) return toClockMinute
        val toCountdownStep = (left % MINUTE_MS).let { if (it == 0L) MINUTE_MS else it }
        // A little past the boundary, so the new minute is already true when we look.
        return minOf(toClockMinute, toCountdownStep) + 50L
    }

    /**
     * Whether starting a sleep timer may open the bedside clock.
     * @param foreground the app's own screen is in front (never open it from the background)
     */
    fun shouldOpen(settingOn: Boolean, foreground: Boolean, alreadyOpen: Boolean): Boolean =
        settingOn && foreground && !alreadyOpen

    /** The "plug in your phone" line: only when unplugged, and only the first time. */
    fun showBatteryHint(charging: Boolean, shownBefore: Boolean): Boolean = !charging && !shownBefore
}
