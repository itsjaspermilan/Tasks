package dev.tasks

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

enum class Bucket(val label: String) {
    Overdue("Overdue"), Today("Today"), Tomorrow("Tomorrow"), ThisWeek("This week"),
    NextWeek("Next week"), ThisMonth("This month"), NextMonth("Next month"), Later("Later"),
}

private fun LocalDate.weekKey() = year * 100 + get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) + if (monthValue == 12 && get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) == 1) 100 else 0

fun bucketOf(due: LocalDate, today: LocalDate = LocalDate.now()): Bucket {
    val days = ChronoUnit.DAYS.between(today, due)
    val months = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), due.withDayOfMonth(1))
    return when {
        days < 0 -> Bucket.Overdue
        days == 0L -> Bucket.Today
        days == 1L -> Bucket.Tomorrow
        due.weekKey() == today.weekKey() -> Bucket.ThisWeek
        days <= 14 && due.weekKey() == today.plusWeeks(1).weekKey() -> Bucket.NextWeek
        months == 0L -> Bucket.ThisMonth
        months == 1L -> Bucket.NextMonth
        else -> Bucket.Later
    }
}

/** Open tasks split into non-empty buckets, soonest first. */
fun groupOpen(tasks: List<Task>, today: LocalDate = LocalDate.now()): List<Pair<Bucket, List<Task>>> =
    tasks.groupBy { bucketOf(it.due ?: today, today) }
        .toSortedMap()
        .map { (b, list) -> b to list.sortedWith(compareBy<Task> { it.due ?: today }.thenBy { it.time ?: java.time.LocalTime.MAX }) }
