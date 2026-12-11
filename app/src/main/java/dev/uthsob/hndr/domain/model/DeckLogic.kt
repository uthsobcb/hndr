package dev.uthsob.hndr.domain.model

import dev.uthsob.hndr.core.database.SwipeEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Feed order preserved; anything excluded or already queued is dropped; duplicates removed. */
fun unseenIds(feedIds: List<Long>, excluded: Set<Long>, queued: Set<Long>): List<Long> =
    feedIds.asSequence().distinct().filter { it !in excluded && it !in queued }.toList()

/** [start, end) epoch millis of a local calendar day; DST-safe (days can be 23 or 25 hours). */
fun dayBounds(date: LocalDate, zone: ZoneId): Pair<Long, Long> =
    date.atStartOfDay(zone).toInstant().toEpochMilli() to date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

data class DailyDeckStatus(val size: Int, val swipedToday: Int, val savedToday: Int, val skippedToday: Int, val continued: Boolean) {
    val unlimited get() = size <= 0
    val remaining: Int? get() = if (unlimited) null else (size - swipedToday).coerceAtLeast(0)
    /** The completion screen shows once the day's quota is used, until the user opts into more. */
    val isComplete get() = !unlimited && !continued && swipedToday >= size
    val progress get() = if (unlimited) 0f else (swipedToday.toFloat() / size).coerceIn(0f, 1f)
}

data class DayActivity(val date: LocalDate, val saved: Int, val skipped: Int) {
    val total get() = saved + skipped
}

/** Buckets swipe events into the last [days] local days ending at [today], oldest first. */
fun dailyHistory(events: List<SwipeEvent>, today: LocalDate, zone: ZoneId, days: Int = 7): List<DayActivity> {
    val byDay = events.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
    return (days - 1 downTo 0).map { back ->
        val d = today.minusDays(back.toLong())
        val list = byDay[d].orEmpty()
        DayActivity(d, list.count { it.direction == SwipeDirection.SAVE.name }, list.count { it.direction == SwipeDirection.DISMISS.name })
    }
}

/**
 * Consecutive days with at least one swipe, ending today, or yesterday if today has none yet
 * (so the streak isn't shown as broken until the day is over).
 */
fun swipeStreak(timestamps: List<Long>, today: LocalDate, zone: ZoneId): Int {
    val days = timestamps.mapTo(HashSet()) { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    var day = if (today in days) today else today.minusDays(1)
    var n = 0
    while (day in days) { n++; day = day.minusDays(1) }
    return n
}
