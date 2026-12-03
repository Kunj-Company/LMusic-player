package com.twilighty.lmusic.data.screensaver

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ScreensaverModeTest {
    @Test
    fun `bedside extra opens the bedside clock`() {
        assertThat(ScreensaverMode.fromExtra("bedside")).isEqualTo(ScreensaverMode.BEDSIDE)
        assertThat(ScreensaverMode.fromExtra(ScreensaverMode.BEDSIDE.extraValue)).isEqualTo(ScreensaverMode.BEDSIDE)
    }

    @Test
    fun `missing or unknown extra opens the standby screen`() {
        assertThat(ScreensaverMode.fromExtra(null)).isEqualTo(ScreensaverMode.STANDBY)
        assertThat(ScreensaverMode.fromExtra("")).isEqualTo(ScreensaverMode.STANDBY)
        assertThat(ScreensaverMode.fromExtra("BEDSIDE")).isEqualTo(ScreensaverMode.STANDBY)
        assertThat(ScreensaverMode.fromExtra("standby")).isEqualTo(ScreensaverMode.STANDBY)
    }
}

class BedsideLogicTest {
    private val now = 1_000_000_000L
    private fun inMs(ms: Long) = now + ms

    // ------------------------------------------------------------ phase

    @Test
    fun `a timer in the future is running`() {
        assertThat(Bedside.phase(inMs(60_000), now, everRan = false, openForMs = 0)).isEqualTo(Bedside.Phase.RUNNING)
        assertThat(Bedside.phase(inMs(1), now, everRan = true, openForMs = 99_999_999)).isEqualTo(Bedside.Phase.RUNNING)
    }

    @Test
    fun `no timer yet waits during the grace period, then gives up`() {
        assertThat(Bedside.phase(null, now, everRan = false, openForMs = 0)).isEqualTo(Bedside.Phase.WAITING)
        assertThat(Bedside.phase(null, now, everRan = false, openForMs = Bedside.START_GRACE_MS - 1))
            .isEqualTo(Bedside.Phase.WAITING)
        assertThat(Bedside.phase(null, now, everRan = false, openForMs = Bedside.START_GRACE_MS))
            .isEqualTo(Bedside.Phase.ENDED)
    }

    @Test
    fun `a timer that ran and is gone has ended, even inside the grace period`() {
        assertThat(Bedside.phase(null, now, everRan = true, openForMs = 1_000)).isEqualTo(Bedside.Phase.ENDED)
    }

    @Test
    fun `a timer whose end time has passed has ended`() {
        assertThat(Bedside.phase(now, now, everRan = true, openForMs = 5_000)).isEqualTo(Bedside.Phase.ENDED)
        // The holder may keep a stale end time; that still counts as ended.
        assertThat(Bedside.phase(inMs(-30_000), now, everRan = false, openForMs = 0)).isEqualTo(Bedside.Phase.ENDED)
    }

    @Test
    fun `the screen is kept on only while the timer runs`() {
        assertThat(Bedside.keepScreenOn(Bedside.Phase.RUNNING)).isTrue()
        assertThat(Bedside.keepScreenOn(Bedside.Phase.WAITING)).isFalse()
        assertThat(Bedside.keepScreenOn(Bedside.Phase.ENDED)).isFalse()
    }

    // ------------------------------------------------------------ remaining time

    @Test
    fun `minutes left round up`() {
        assertThat(Bedside.remainingMinutes(inMs(24 * 60_000L), now)).isEqualTo(24)
        assertThat(Bedside.remainingMinutes(inMs(23 * 60_000L + 1), now)).isEqualTo(24)
        assertThat(Bedside.remainingMinutes(inMs(59_000), now)).isEqualTo(1)
        assertThat(Bedside.remainingMinutes(inMs(0), now)).isEqualTo(0)
        assertThat(Bedside.remainingMinutes(inMs(-5_000), now)).isEqualTo(0)
        assertThat(Bedside.remainingMinutes(null, now)).isEqualTo(0)
    }

    @Test
    fun `countdown line`() {
        assertThat(Bedside.remaining(null, now)).isEqualTo(BedsideRemaining.Starting)
        assertThat(Bedside.remaining(inMs(24 * 60_000L), now)).isEqualTo(BedsideRemaining.Minutes(24))
        assertThat(Bedside.remaining(inMs(60_000L), now)).isEqualTo(BedsideRemaining.Minutes(1))
        assertThat(Bedside.remaining(inMs(59_999L), now)).isEqualTo(BedsideRemaining.LessThanMinute)
        assertThat(Bedside.remaining(inMs(1), now)).isEqualTo(BedsideRemaining.LessThanMinute)
        assertThat(Bedside.remaining(inMs(0), now)).isEqualTo(BedsideRemaining.Ended)
        assertThat(Bedside.remaining(inMs(-1), now)).isEqualTo(BedsideRemaining.Ended)
    }

    @Test
    fun `an hour or more shows hours and minutes`() {
        assertThat(Bedside.remaining(inMs(60 * 60_000L), now)).isEqualTo(BedsideRemaining.HoursMinutes(1, 0))
        assertThat(Bedside.remaining(inMs(90 * 60_000L), now)).isEqualTo(BedsideRemaining.HoursMinutes(1, 30))
        assertThat(Bedside.remaining(inMs(59 * 60_000L + 1), now)).isEqualTo(BedsideRemaining.HoursMinutes(1, 0))
        assertThat(Bedside.remaining(inMs(59 * 60_000L), now)).isEqualTo(BedsideRemaining.Minutes(59))
    }

    @Test
    fun `the progress line goes from full to empty`() {
        val start = now
        val end = now + 30 * 60_000L
        assertThat(Bedside.remainingFraction(start, end, start)).isEqualTo(1f)
        assertThat(Bedside.remainingFraction(start, end, start + 15 * 60_000L)).isWithin(0.001f).of(0.5f)
        assertThat(Bedside.remainingFraction(start, end, end)).isEqualTo(0f)
        assertThat(Bedside.remainingFraction(start, end, end + 60_000L)).isEqualTo(0f)
    }

    @Test
    fun `the progress line is empty without a timer`() {
        assertThat(Bedside.remainingFraction(null, inMs(60_000), now)).isEqualTo(0f)
        assertThat(Bedside.remainingFraction(now, null, now)).isEqualTo(0f)
        assertThat(Bedside.remainingFraction(now, now, now)).isEqualTo(0f)
    }

    @Test
    fun `adding time moves the progress line back up`() {
        val start = now
        val at = start + 20 * 60_000L
        val before = Bedside.remainingFraction(start, start + 30 * 60_000L, at)
        val after = Bedside.remainingFraction(start, start + 40 * 60_000L, at)
        assertThat(after).isGreaterThan(before)
    }

    @Test
    fun `plus ten adds to the minutes left`() {
        assertThat(Bedside.extendedMinutes(inMs(24 * 60_000L), now)).isEqualTo(34)
        assertThat(Bedside.extendedMinutes(inMs(30_000L), now)).isEqualTo(11)
        assertThat(Bedside.extendedMinutes(inMs(-1_000L), now)).isEqualTo(10)
        assertThat(Bedside.extendedMinutes(inMs(5 * 60_000L), now, addMinutes = 5)).isEqualTo(10)
    }

    // ------------------------------------------------------------ redraw timing

    @Test
    fun `waiting for a timer checks once a second`() {
        assertThat(Bedside.nextWakeDelayMs(now, null)).isEqualTo(1_000L)
    }

    @Test
    fun `redraws at the next clock minute or the next countdown minute, never every second`() {
        // 20 s into the clock minute, 24 min 10 s left: the countdown changes first, in 10 s.
        val clock = 100 * 60_000L + 20_000L
        val delayToCountdown = Bedside.nextWakeDelayMs(clock, clock + 24 * 60_000L + 10_000L)
        assertThat(delayToCountdown).isEqualTo(10_000L + 50L)
        // 55 s into the clock minute, 24 min 10 s left: the clock minute comes first, in 5 s.
        val late = 100 * 60_000L + 55_000L
        assertThat(Bedside.nextWakeDelayMs(late, late + 24 * 60_000L + 10_000L)).isEqualTo(5_000L + 50L)
    }

    @Test
    fun `a whole number of minutes left waits a full minute, not zero`() {
        val clock = 100 * 60_000L
        assertThat(Bedside.nextWakeDelayMs(clock, clock + 10 * 60_000L)).isEqualTo(60_000L + 50L)
    }

    @Test
    fun `wakes exactly when the timer ends`() {
        val clock = 100 * 60_000L + 10_000L
        assertThat(Bedside.nextWakeDelayMs(clock, clock + 7_000L)).isEqualTo(7_000L + 50L)
    }

    @Test
    fun `after the end only the clock minute matters`() {
        val clock = 100 * 60_000L + 10_000L
        assertThat(Bedside.nextWakeDelayMs(clock, clock - 1_000L)).isEqualTo(50_000L)
    }

    // ------------------------------------------------------------ opening and the battery line

    @Test
    fun `opens only when the setting is on, the app is in front and it is not open already`() {
        assertThat(Bedside.shouldOpen(settingOn = true, foreground = true, alreadyOpen = false)).isTrue()
        assertThat(Bedside.shouldOpen(settingOn = false, foreground = true, alreadyOpen = false)).isFalse()
        assertThat(Bedside.shouldOpen(settingOn = true, foreground = false, alreadyOpen = false)).isFalse()
        assertThat(Bedside.shouldOpen(settingOn = true, foreground = true, alreadyOpen = true)).isFalse()
    }

    @Test
    fun `the plug-in line shows once, and only when unplugged`() {
        assertThat(Bedside.showBatteryHint(charging = false, shownBefore = false)).isTrue()
        assertThat(Bedside.showBatteryHint(charging = true, shownBefore = false)).isFalse()
        assertThat(Bedside.showBatteryHint(charging = false, shownBefore = true)).isFalse()
    }
}
