package com.twilighty.lmusic.presentation.recap

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Which kind of period a recap covers. [routeValue] is the `recap/{period}` navigation argument. */
enum class RecapPeriod(val routeValue: String) {
    WEEK("week"),
    MONTH("month"),
    YEAR("year"),
    ALL("all");

    companion object {
        fun fromRoute(value: String?): RecapPeriod = entries.firstOrNull { it.routeValue == value } ?: WEEK
    }
}

/** A period plus how far back it is: offset 0 is the current week/month/year, 1 the one before, and so on. */
data class RecapSelection(val period: RecapPeriod, val offset: Int = 0) {
    val isCurrent: Boolean get() = period == RecapPeriod.ALL || offset == 0
}

/**
 * Millisecond bounds of a recap ([start] inclusive, [end] inclusive) and of the period it is compared with.
 * For a period still in progress, the previous period is cut to the same elapsed length so the comparison is fair.
 */
data class RecapBounds(
    val start: Long,
    val end: Long,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val previousStart: Long?,
    val previousEnd: Long?,
) {
    val dayCount: Int get() = (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt().coerceAtLeast(1)
}

/** A stretch of listening, in epoch milliseconds. */
data class RecapSpan(val start: Long, val end: Long) {
    val durationMs: Long get() = (end - start).coerceAtLeast(0L)
}

enum class DayPart { MORNING, AFTERNOON, EVENING, NIGHT;

    companion object {
        fun of(hour: Int): DayPart = when (hour) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> NIGHT
        }
    }
}

data class RecapStreak(val days: Int, val start: LocalDate, val end: LocalDate)

enum class RecapSource { LOCAL, YOUTUBE_MUSIC, JIOSAAVN, OTHER }

data class RecapSourceShare(val source: RecapSource, val durationMs: Long, val share: Float)

enum class RecapPersonality { EXPLORER, SUPERFAN, REPEATER, EARLY_BIRD, DAYDREAMER, SUNSET, NIGHT_OWL, ALL_ROUNDER }

/** Pure aggregation helpers behind the recap. No Android types, so they run as plain JVM unit tests. */
object RecapAggregation {

    /** Bounds for [selection] at [nowMillis]. [earliestMillis] is the first recorded listen (used by "All time"). */
    fun bounds(selection: RecapSelection, nowMillis: Long, zone: ZoneId, earliestMillis: Long?): RecapBounds {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val offset = selection.offset.coerceAtLeast(0).toLong()
        if (selection.period == RecapPeriod.ALL) {
            val start = (earliestMillis ?: nowMillis).coerceAtMost(nowMillis)
            return RecapBounds(
                start = start,
                end = nowMillis,
                startDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate(),
                endDate = today,
                previousStart = null,
                previousEnd = null,
            )
        }
        val startDate: LocalDate
        val nextStartDate: LocalDate
        val previousStartDate: LocalDate
        when (selection.period) {
            RecapPeriod.WEEK -> {
                startDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(offset)
                nextStartDate = startDate.plusWeeks(1)
                previousStartDate = startDate.minusWeeks(1)
            }
            RecapPeriod.MONTH -> {
                startDate = today.withDayOfMonth(1).minusMonths(offset)
                nextStartDate = startDate.plusMonths(1)
                previousStartDate = startDate.minusMonths(1)
            }
            else -> {
                startDate = today.withDayOfYear(1).minusYears(offset)
                nextStartDate = startDate.plusYears(1)
                previousStartDate = startDate.minusYears(1)
            }
        }
        val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = min(nextStartDate.atStartOfDay(zone).toInstant().toEpochMilli() - 1, nowMillis)
        val previousStart = previousStartDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val previousEnd = min(previousStart + (end - start), start - 1)
        return RecapBounds(
            start = start,
            end = end,
            startDate = startDate,
            endDate = Instant.ofEpochMilli(end).atZone(zone).toLocalDate(),
            previousStart = previousStart,
            previousEnd = previousEnd,
        )
    }

    /** Whether there is any listening before [bounds] to step back to. */
    fun canGoEarlier(selection: RecapSelection, bounds: RecapBounds, earliestMillis: Long?): Boolean =
        selection.period != RecapPeriod.ALL && earliestMillis != null && earliestMillis < bounds.start

    /** Change from [previous] to [current] in whole percent; null when there is nothing to compare with. */
    fun changePercent(current: Long, previous: Long?): Int? {
        if (previous == null || previous <= 0L) return null
        return (((current - previous).toDouble() / previous) * 100).roundToInt()
    }

    /** Clips [spans] to [start]..[end] and merges overlaps, so time is never counted twice. */
    fun clipAndMerge(spans: List<RecapSpan>, start: Long, end: Long): List<RecapSpan> {
        val clipped = spans.mapNotNull { span ->
            val s = max(span.start, start)
            val e = min(span.end, end)
            if (e > s) RecapSpan(s, e) else null
        }.sortedBy { it.start }
        val merged = ArrayList<RecapSpan>(clipped.size)
        for (span in clipped) {
            val last = merged.lastOrNull()
            if (last != null && span.start <= last.end) {
                merged[merged.lastIndex] = RecapSpan(last.start, max(last.end, span.end))
            } else {
                merged += span
            }
        }
        return merged
    }

    fun totalDuration(spans: List<RecapSpan>): Long = spans.sumOf { it.durationMs }

    /** Listening per hour of the day (24 entries), splitting spans at hour boundaries in [zone]. */
    fun hourlyTotals(spans: List<RecapSpan>, zone: ZoneId): LongArray {
        val hours = LongArray(24)
        spans.forEach { span ->
            var cursor = span.start
            while (cursor < span.end) {
                val at = Instant.ofEpochMilli(cursor).atZone(zone)
                val nextHour = at.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
                val sliceEnd = min(span.end, nextHour)
                hours[at.hour] += sliceEnd - cursor
                cursor = sliceEnd
            }
        }
        return hours
    }

    /** Hourly totals folded into morning (5–11), afternoon (12–16), evening (17–21) and night (22–4). */
    fun dayPartTotals(hourly: LongArray): Map<DayPart, Long> {
        val totals = DayPart.entries.associateWith { 0L }.toMutableMap()
        hourly.forEachIndexed { hour, ms -> totals[DayPart.of(hour)] = totals.getValue(DayPart.of(hour)) + ms }
        return totals
    }

    fun peakHour(hourly: LongArray): Int? {
        var best = -1
        var bestValue = 0L
        hourly.forEachIndexed { hour, ms -> if (ms > bestValue) { best = hour; bestValue = ms } }
        return best.takeIf { it >= 0 }
    }

    /** Calendar days (in [zone]) on which any listening happened. */
    fun activeDates(spans: List<RecapSpan>, zone: ZoneId): Set<LocalDate> {
        val dates = HashSet<LocalDate>()
        spans.forEach { span ->
            if (span.durationMs <= 0L) return@forEach
            var day = Instant.ofEpochMilli(span.start).atZone(zone).toLocalDate()
            // The end is exclusive: a span ending exactly at midnight doesn't touch the next day.
            val last = Instant.ofEpochMilli(span.end - 1).atZone(zone).toLocalDate()
            while (!day.isAfter(last)) {
                dates += day
                day = day.plusDays(1)
            }
        }
        return dates
    }

    /** Longest run of consecutive days in [dates]; the earliest run wins a tie. */
    fun longestStreak(dates: Collection<LocalDate>): RecapStreak? {
        val sorted = dates.toSortedSet()
        if (sorted.isEmpty()) return null
        var best: RecapStreak? = null
        var runStart: LocalDate = sorted.first()
        var previous: LocalDate? = null
        for (day in sorted) {
            if (previous == null || day != previous.plusDays(1)) runStart = day
            val length = ChronoUnit.DAYS.between(runStart, day).toInt() + 1
            val currentBest = best
            if (currentBest == null || length > currentBest.days) best = RecapStreak(length, runStart, day)
            previous = day
        }
        return best
    }

    /** Streak still running on [today] (or ending yesterday, since today may not have started yet). */
    fun currentStreak(dates: Collection<LocalDate>, today: LocalDate): Int {
        val set = dates.toHashSet()
        var day = if (today in set) today else today.minusDays(1)
        var count = 0
        while (day in set) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    /** Where a song plays from, by its content URI. */
    fun sourceOf(contentUri: String?): RecapSource {
        val uri = contentUri.orEmpty()
        return when {
            uri.startsWith("ytmusic://") -> RecapSource.YOUTUBE_MUSIC
            uri.startsWith("jiosaavn://") -> RecapSource.JIOSAAVN
            uri.startsWith("content://") || uri.startsWith("file://") || uri.startsWith("/") -> RecapSource.LOCAL
            else -> RecapSource.OTHER
        }
    }

    /** Listening time per source, largest first, with each one's share of the total. Empty sources are left out. */
    fun sourceShares(durations: List<Pair<RecapSource, Long>>): List<RecapSourceShare> {
        val bySource = durations.groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.sum() }
            .filterValues { it > 0L }
        val total = bySource.values.sum()
        if (total <= 0L) return emptyList()
        return bySource.map { (source, ms) -> RecapSourceShare(source, ms, ms.toFloat() / total) }
            .sortedByDescending { it.durationMs }
    }

    /** Song ids skipped most often between [start] and [end] (inclusive), with their skip counts. */
    fun mostSkipped(skips: List<Pair<String, Long>>, start: Long, end: Long, limit: Int = 3): List<Pair<String, Int>> =
        skips.asSequence()
            .filter { (id, at) -> id.isNotBlank() && at in start..end }
            .groupingBy { it.first }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key to it.value }

    /**
     * A light label for how someone listened. Taste signals (discovering, one artist, repeats) win over
     * time of day; with too little listening there is no personality.
     */
    fun personality(
        plays: Int,
        uniqueSongs: Int,
        newSongCount: Int,
        totalDurationMs: Long,
        topArtistDurationMs: Long,
        dayParts: Map<DayPart, Long>,
    ): RecapPersonality? {
        if (plays < 3 || totalDurationMs <= 0L) return null
        if (uniqueSongs >= 10 && newSongCount.toFloat() / uniqueSongs >= 0.5f) return RecapPersonality.EXPLORER
        if (plays >= 5 && topArtistDurationMs.toFloat() / totalDurationMs >= 0.4f) return RecapPersonality.SUPERFAN
        if (uniqueSongs > 0 && plays.toFloat() / uniqueSongs >= 3f) return RecapPersonality.REPEATER
        val partTotal = dayParts.values.sum()
        val top = dayParts.maxByOrNull { it.value }
        if (top == null || partTotal <= 0L || top.value.toFloat() / partTotal < 0.4f) return RecapPersonality.ALL_ROUNDER
        return when (top.key) {
            DayPart.MORNING -> RecapPersonality.EARLY_BIRD
            DayPart.AFTERNOON -> RecapPersonality.DAYDREAMER
            DayPart.EVENING -> RecapPersonality.SUNSET
            DayPart.NIGHT -> RecapPersonality.NIGHT_OWL
        }
    }
}
