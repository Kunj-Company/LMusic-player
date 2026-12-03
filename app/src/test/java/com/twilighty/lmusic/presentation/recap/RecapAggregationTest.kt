package com.twilighty.lmusic.presentation.recap

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.jupiter.api.Test

class RecapAggregationTest {

    private val zone: ZoneId = ZoneOffset.UTC

    private fun at(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun minutes(n: Long) = n * 60_000L

    // ---------------------------------------------------------------- Streaks

    @Test
    fun `longest streak finds the longest run of consecutive days`() {
        val dates = listOf(
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 2),
            LocalDate.of(2026, 11, 4),
            LocalDate.of(2026, 11, 5),
            LocalDate.of(2026, 11, 6),
            LocalDate.of(2026, 11, 9),
        )
        val streak = RecapAggregation.longestStreak(dates)!!
        assertThat(streak.days).isEqualTo(3)
        assertThat(streak.start).isEqualTo(LocalDate.of(2026, 11, 4))
        assertThat(streak.end).isEqualTo(LocalDate.of(2026, 11, 6))
    }

    @Test
    fun `longest streak keeps the earliest run on a tie and ignores duplicates`() {
        val dates = listOf(
            LocalDate.of(2026, 11, 10),
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 2),
            LocalDate.of(2026, 11, 2),
            LocalDate.of(2026, 11, 11),
        )
        val streak = RecapAggregation.longestStreak(dates)!!
        assertThat(streak.days).isEqualTo(2)
        assertThat(streak.start).isEqualTo(LocalDate.of(2026, 11, 1))
    }

    @Test
    fun `longest streak crosses month and year boundaries`() {
        val dates = listOf(LocalDate.of(2025, 12, 30), LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 1))
        assertThat(RecapAggregation.longestStreak(dates)!!.days).isEqualTo(3)
    }

    @Test
    fun `no dates means no streak`() {
        assertThat(RecapAggregation.longestStreak(emptyList())).isNull()
    }

    @Test
    fun `current streak counts back from today or yesterday`() {
        val today = LocalDate.of(2026, 12, 3)
        val dates = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(3), today.minusDays(5))
        assertThat(RecapAggregation.currentStreak(dates, today)).isEqualTo(3)
        assertThat(RecapAggregation.currentStreak(dates + today, today)).isEqualTo(4)
        assertThat(RecapAggregation.currentStreak(setOf(today.minusDays(2)), today)).isEqualTo(0)
    }

    @Test
    fun `active dates include every day a span touches but not a midnight end`() {
        val spans = listOf(
            RecapSpan(at(2026, 11, 1, 23, 30), at(2026, 11, 2, 0, 30)),
            RecapSpan(at(2026, 11, 4, 22), at(2026, 11, 5, 0, 0)),
        )
        val dates = RecapAggregation.activeDates(spans, zone)
        assertThat(dates).containsExactly(
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 2),
            LocalDate.of(2026, 11, 4),
        )
    }

    // ---------------------------------------------------------------- Time of day

    @Test
    fun `hourly totals split spans at hour boundaries`() {
        val hourly = RecapAggregation.hourlyTotals(listOf(RecapSpan(at(2026, 11, 1, 7, 30), at(2026, 11, 1, 9, 15))), zone)
        assertThat(hourly[7]).isEqualTo(minutes(30))
        assertThat(hourly[8]).isEqualTo(minutes(60))
        assertThat(hourly[9]).isEqualTo(minutes(15))
        assertThat(hourly.sum()).isEqualTo(minutes(105))
    }

    @Test
    fun `day parts fold hours into morning afternoon evening and night`() {
        val hourly = LongArray(24)
        hourly[4] = 10; hourly[5] = 1; hourly[11] = 2; hourly[12] = 3; hourly[16] = 4
        hourly[17] = 5; hourly[21] = 6; hourly[22] = 7; hourly[0] = 8
        val parts = RecapAggregation.dayPartTotals(hourly)
        assertThat(parts[DayPart.MORNING]).isEqualTo(3L)
        assertThat(parts[DayPart.AFTERNOON]).isEqualTo(7L)
        assertThat(parts[DayPart.EVENING]).isEqualTo(11L)
        assertThat(parts[DayPart.NIGHT]).isEqualTo(25L)
    }

    @Test
    fun `listening across midnight lands in the night bucket on both sides`() {
        val hourly = RecapAggregation.hourlyTotals(listOf(RecapSpan(at(2026, 11, 1, 23, 0), at(2026, 11, 2, 1, 0))), zone)
        val parts = RecapAggregation.dayPartTotals(hourly)
        assertThat(parts[DayPart.NIGHT]).isEqualTo(minutes(120))
        assertThat(RecapAggregation.peakHour(hourly)).isEqualTo(0)
    }

    @Test
    fun `peak hour is null without listening`() {
        assertThat(RecapAggregation.peakHour(LongArray(24))).isNull()
    }

    @Test
    fun `clip and merge removes overlaps and cuts to the bounds`() {
        val spans = listOf(
            RecapSpan(at(2026, 11, 1, 10, 0), at(2026, 11, 1, 10, 30)),
            RecapSpan(at(2026, 11, 1, 10, 20), at(2026, 11, 1, 10, 50)),
            RecapSpan(at(2026, 10, 31, 23, 50), at(2026, 11, 1, 0, 10)),
        )
        val merged = RecapAggregation.clipAndMerge(spans, at(2026, 11, 1), at(2026, 11, 2))
        assertThat(merged).hasSize(2)
        assertThat(RecapAggregation.totalDuration(merged)).isEqualTo(minutes(60))
    }

    // ---------------------------------------------------------------- Periods and comparison

    @Test
    fun `change percent compares with the previous period`() {
        assertThat(RecapAggregation.changePercent(150, 100)).isEqualTo(50)
        assertThat(RecapAggregation.changePercent(50, 100)).isEqualTo(-50)
        assertThat(RecapAggregation.changePercent(100, 100)).isEqualTo(0)
        assertThat(RecapAggregation.changePercent(100, 0)).isNull()
        assertThat(RecapAggregation.changePercent(100, null)).isNull()
    }

    @Test
    fun `current week starts on Monday and compares with the same elapsed time last week`() {
        val now = at(2026, 12, 3, 12) // Thursday
        val bounds = RecapAggregation.bounds(RecapSelection(RecapPeriod.WEEK), now, zone, null)
        assertThat(bounds.startDate).isEqualTo(LocalDate.of(2026, 11, 30))
        assertThat(bounds.end).isEqualTo(now)
        assertThat(bounds.previousStart).isEqualTo(at(2026, 11, 23))
        assertThat(bounds.previousEnd).isEqualTo(at(2026, 11, 26, 12))
        assertThat(bounds.dayCount).isEqualTo(4)
    }

    @Test
    fun `a past month covers the whole month and the previous one is capped at its start`() {
        val now = at(2026, 12, 3, 12)
        val bounds = RecapAggregation.bounds(RecapSelection(RecapPeriod.MONTH, offset = 9), now, zone, null)
        // March 2026 (31 days) is compared with February (28 days).
        assertThat(bounds.startDate).isEqualTo(LocalDate.of(2026, 3, 1))
        assertThat(bounds.endDate).isEqualTo(LocalDate.of(2026, 3, 31))
        assertThat(bounds.end).isEqualTo(at(2026, 4, 1) - 1)
        assertThat(bounds.previousStart).isEqualTo(at(2026, 2, 1))
        assertThat(bounds.previousEnd).isEqualTo(at(2026, 3, 1) - 1)
        assertThat(bounds.dayCount).isEqualTo(31)
    }

    @Test
    fun `last year covers the full calendar year`() {
        val now = at(2026, 12, 3, 12)
        val bounds = RecapAggregation.bounds(RecapSelection(RecapPeriod.YEAR, offset = 1), now, zone, null)
        assertThat(bounds.startDate).isEqualTo(LocalDate.of(2025, 1, 1))
        assertThat(bounds.endDate).isEqualTo(LocalDate.of(2025, 12, 31))
        assertThat(bounds.previousStart).isEqualTo(at(2024, 1, 1))
    }

    @Test
    fun `all time starts at the first listen and has nothing to compare with`() {
        val now = at(2026, 12, 3, 12)
        val earliest = at(2025, 6, 1, 8)
        val bounds = RecapAggregation.bounds(RecapSelection(RecapPeriod.ALL), now, zone, earliest)
        assertThat(bounds.start).isEqualTo(earliest)
        assertThat(bounds.previousStart).isNull()
        assertThat(RecapAggregation.canGoEarlier(RecapSelection(RecapPeriod.ALL), bounds, earliest)).isFalse()
    }

    @Test
    fun `can go earlier only while there is older listening`() {
        val now = at(2026, 12, 3, 12)
        val selection = RecapSelection(RecapPeriod.MONTH)
        val bounds = RecapAggregation.bounds(selection, now, zone, null)
        assertThat(RecapAggregation.canGoEarlier(selection, bounds, at(2026, 11, 20))).isTrue()
        assertThat(RecapAggregation.canGoEarlier(selection, bounds, at(2026, 12, 2))).isFalse()
        assertThat(RecapAggregation.canGoEarlier(selection, bounds, null)).isFalse()
    }

    // ---------------------------------------------------------------- Sources, skips, personality

    @Test
    fun `sources are read from content uris`() {
        assertThat(RecapAggregation.sourceOf("ytmusic://track/abc")).isEqualTo(RecapSource.YOUTUBE_MUSIC)
        assertThat(RecapAggregation.sourceOf("jiosaavn://track/xyz")).isEqualTo(RecapSource.JIOSAAVN)
        assertThat(RecapAggregation.sourceOf("content://media/external/audio/media/1")).isEqualTo(RecapSource.LOCAL)
        assertThat(RecapAggregation.sourceOf("telegram://1/2")).isEqualTo(RecapSource.OTHER)
        assertThat(RecapAggregation.sourceOf(null)).isEqualTo(RecapSource.OTHER)
    }

    @Test
    fun `source shares add up and drop empty sources`() {
        val shares = RecapAggregation.sourceShares(
            listOf(
                RecapSource.LOCAL to 300L,
                RecapSource.YOUTUBE_MUSIC to 100L,
                RecapSource.LOCAL to 100L,
                RecapSource.JIOSAAVN to 0L,
            )
        )
        assertThat(shares.map { it.source }).containsExactly(RecapSource.LOCAL, RecapSource.YOUTUBE_MUSIC).inOrder()
        assertThat(shares[0].share).isWithin(0.001f).of(0.8f)
    }

    @Test
    fun `most skipped counts skips inside the period only`() {
        val skips = listOf("a" to 10L, "a" to 20L, "b" to 15L, "a" to 500L, "c" to 1L)
        assertThat(RecapAggregation.mostSkipped(skips, 5L, 100L)).containsExactly("a" to 2, "b" to 1).inOrder()
    }

    @Test
    fun `personality prefers taste signals over time of day`() {
        val nights = mapOf(DayPart.MORNING to 0L, DayPart.AFTERNOON to 10L, DayPart.EVENING to 10L, DayPart.NIGHT to 80L)
        assertThat(RecapAggregation.personality(40, 20, 15, 1_000, 100, nights)).isEqualTo(RecapPersonality.EXPLORER)
        assertThat(RecapAggregation.personality(40, 20, 0, 1_000, 500, nights)).isEqualTo(RecapPersonality.SUPERFAN)
        assertThat(RecapAggregation.personality(40, 10, 0, 1_000, 100, nights)).isEqualTo(RecapPersonality.REPEATER)
        assertThat(RecapAggregation.personality(20, 15, 0, 1_000, 100, nights)).isEqualTo(RecapPersonality.NIGHT_OWL)
        val even = DayPart.entries.associateWith { 25L }
        assertThat(RecapAggregation.personality(20, 15, 0, 1_000, 100, even)).isEqualTo(RecapPersonality.ALL_ROUNDER)
        assertThat(RecapAggregation.personality(2, 2, 0, 1_000, 100, nights)).isNull()
    }
}
