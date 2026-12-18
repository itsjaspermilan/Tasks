package dev.tasks

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Either "every [interval] [unit]" or a set of weekdays. */
data class Repeat(val unit: Unit, val interval: Int = 1, val weekdays: Set<DayOfWeek> = emptySet()) {
    enum class Unit { Day, Week, Month, Year, Weekdays }

    fun encode() = if (unit == Unit.Weekdays) "WD:" + weekdays.joinToString(",") { it.value.toString() } else "${unit.name}:$interval"

    fun label(): String {
        fun plural(n: String) = if (interval == 1) "Every $n" else "Every $interval ${n}s"
        return when (unit) {
            Unit.Day -> plural("day")
            Unit.Week -> plural("week")
            Unit.Month -> plural("month")
            Unit.Year -> plural("year")
            Unit.Weekdays -> when {
                weekdays.size == 7 -> "Every day"
                weekdays == weekdaySet -> "Every weekday"
                weekdays == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "Every weekend"
                weekdays.size == 1 -> "Every " + weekdays.first().getDisplayName(TextStyle.FULL, Locale.getDefault())
                else -> "Every " + weekdays.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
            }
        }
    }

    private fun step(d: LocalDate): LocalDate = when (unit) {
        Unit.Day -> d.plusDays(interval.toLong())
        Unit.Week -> d.plusWeeks(interval.toLong())
        Unit.Month -> d.plusMonths(interval.toLong())
        Unit.Year -> d.plusYears(interval.toLong())
        Unit.Weekdays -> generateSequence(d.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek in weekdays }
    }

    /** The next occurrence after [due] that is still in the future; missed occurrences are skipped, not piled up. */
    fun next(due: LocalDate, today: LocalDate = LocalDate.now()): LocalDate {
        var d = step(due)
        while (!d.isAfter(today)) d = step(d)
        return d
    }

    /** First date on or after [from] that fits a weekday rule; null for interval rules. */
    fun firstOnOrAfter(from: LocalDate): LocalDate? =
        if (unit == Unit.Weekdays) generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek in weekdays } else null

    companion object {
        val weekdaySet = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

        fun decode(s: String): Repeat? = runCatching {
            val (k, v) = s.split(":")
            if (k == "WD") Repeat(Unit.Weekdays, 1, v.split(",").map { DayOfWeek.of(it.toInt()) }.toSet()) else Repeat(Unit.valueOf(k), v.toInt())
        }.getOrNull()
    }
}

data class RepeatMatch(val range: IntRange, val repeat: Repeat, val firstDate: LocalDate?)

/** Finds phrases like "every monday", "daily", "every 2 weeks", "every other month". */
object RepeatParser {
    private val numbers = mapOf("two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12)
    private val days = DayOfWeek.entries.associateBy { it.name.lowercase() }
    private val dayAlt = days.keys.joinToString("|")
    private val opt = RegexOption.IGNORE_CASE
    private const val NUM = "\\d{1,3}|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve"

    private val other = Regex("\\bevery\\s+other\\s+(day|week|month|year)\\b", opt)
    private val everyN = Regex("\\bevery\\s+($NUM)\\s+(day|week|month|year)s\\b", opt)
    private val everyUnit = Regex("\\bevery\\s+(weekday|weekend|day|week|month|year)\\b", opt)
    private val adverb = Regex("\\b(daily|weekdays|weekends|weekly|biweekly|fortnightly|monthly|yearly|annually)\\b", opt)
    private val everyDays = Regex("\\bevery\\s+(?:$dayAlt)s?(?:\\s*(?:,|and|&)\\s*(?:$dayAlt)s?)*\\b", opt)
    private val dayName = Regex("($dayAlt)", opt)

    private fun unit(s: String, n: Int) = when (s.lowercase()) {
        "day", "daily" -> Repeat(Repeat.Unit.Day, n)
        "week", "weekly" -> Repeat(Repeat.Unit.Week, n)
        "month", "monthly" -> Repeat(Repeat.Unit.Month, n)
        "year", "yearly", "annually" -> Repeat(Repeat.Unit.Year, n)
        "weekday", "weekdays" -> Repeat(Repeat.Unit.Weekdays, 1, Repeat.weekdaySet)
        "weekend", "weekends" -> Repeat(Repeat.Unit.Weekdays, 1, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        "biweekly", "fortnightly" -> Repeat(Repeat.Unit.Week, 2)
        else -> null
    }

    fun find(text: String, today: LocalDate = LocalDate.now()): RepeatMatch? {
        val found = mutableListOf<Pair<IntRange, Repeat>>()
        for (m in other.findAll(text)) unit(m.groupValues[1], 2)?.let { found += m.range to it }
        for (m in everyN.findAll(text)) unit(m.groupValues[2], m.groupValues[1].toIntOrNull() ?: numbers.getValue(m.groupValues[1].lowercase()))?.let { found += m.range to it }
        for (m in everyUnit.findAll(text)) unit(m.groupValues[1], 1)?.let { found += m.range to it }
        for (m in adverb.findAll(text)) unit(m.groupValues[1], 1)?.let { found += m.range to it }
        for (m in everyDays.findAll(text)) {
            val set = dayName.findAll(m.value).map { days.getValue(it.value.lowercase()) }.toSet()
            found += m.range to Repeat(Repeat.Unit.Weekdays, 1, set)
        }
        val (range, repeat) = found.maxByOrNull { it.first.last - it.first.first } ?: return null
        return RepeatMatch(range, repeat, repeat.firstOnOrAfter(today))
    }
}
