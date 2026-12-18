package dev.tasks

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

data class DateMatch(val range: IntRange, val date: LocalDate)

/** Finds natural-language dates ("tomorrow", "in two weeks", "next friday", "dec 25", "2026-12-08") in free text. */
object DateParser {
    private val numbers = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "couple" to 2,
    )
    private const val NUM = "\\d{1,3}|a|an|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|couple of"
    private const val UNIT = "days?|weeks?|months?|years?"
    private const val LEAD = "(?:(?:on|by|due|before|for)\\s+)?"
    private val days = DayOfWeek.entries.associateBy { it.name.lowercase() }
    private val months = Month.entries.flatMap { m ->
        val n = m.name.lowercase()
        listOf(n to m, n.take(3) to m)
    }.toMap() + ("sept" to Month.SEPTEMBER)
    private val monthNames = months.keys.sortedByDescending { it.length }.joinToString("|")

    private fun r(p: String) = Regex("\\b$LEAD(?:$p)\\b", RegexOption.IGNORE_CASE)

    private val iso = r("(\\d{4})-(\\d{1,2})-(\\d{1,2})")
    private val relative = r("tod(?:ay|ya)|tonight|tomm?or+ow|tomm?orrow|tmrw|tmr|day after tomorrow")
    private val inN = r("in\\s+($NUM)\\s+($UNIT)")
    private val fromNow = r("($NUM)\\s+($UNIT)\\s+from\\s+(?:now|today)")
    private val nextUnit = r("next\\s+(week|month|year)")
    private val weekday = r("(?:(this|next|coming)\\s+)?(${days.keys.joinToString("|")})")
    private val monthDay = r("($monthNames)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?")
    private val dayMonth = r("(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?($monthNames)(?:,?\\s+(\\d{4}))?")

    private fun num(s: String) = s.toIntOrNull() ?: numbers[s.lowercase().removeSuffix(" of")] ?: 1

    private fun add(d: LocalDate, n: Int, unit: String) = when (unit.lowercase().trimEnd('s')) {
        "day" -> d.plusDays(n.toLong())
        "week" -> d.plusWeeks(n.toLong())
        "month" -> d.plusMonths(n.toLong())
        else -> d.plusYears(n.toLong())
    }

    /** A month/day without a year means its next occurrence. */
    private fun monthDay(today: LocalDate, month: Month, day: Int, year: Int?): LocalDate? = runCatching {
        if (year != null) LocalDate.of(year, month, day)
        else LocalDate.of(today.year, month, day).let { if (it.isBefore(today)) it.plusYears(1) else it }
    }.getOrNull()

    fun find(text: String, today: LocalDate = LocalDate.now()): DateMatch? {
        val found = mutableListOf<DateMatch>()
        fun collect(re: Regex, f: (MatchResult) -> LocalDate?) {
            for (m in re.findAll(text)) f(m)?.let { found += DateMatch(m.range, it) }
        }
        collect(iso) { m -> runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull() }
        collect(relative) { m ->
            val w = m.value.lowercase()
            when {
                "after" in w -> today.plusDays(2)
                w.startsWith("tom") || w.startsWith("tm") || w.endsWith("tomorrow") -> today.plusDays(1)
                else -> today
            }
        }
        collect(inN) { add(today, num(it.groupValues[1]), it.groupValues[2]) }
        collect(fromNow) { add(today, num(it.groupValues[1]), it.groupValues[2]) }
        collect(nextUnit) { add(today, 1, it.groupValues[1]) }
        collect(weekday) { m ->
            val day = days.getValue(m.groupValues[2].lowercase())
            val upcoming = today.with(TemporalAdjusters.next(day))
            val sameWeek = upcoming.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR) == today.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR) &&
                upcoming.year == today.year
            if (m.groupValues[1].equals("next", true) && sameWeek) upcoming.plusWeeks(1) else upcoming
        }
        collect(monthDay) { m -> monthDay(today, months.getValue(m.groupValues[1].lowercase()), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull()) }
        collect(dayMonth) { m -> monthDay(today, months.getValue(m.groupValues[2].lowercase()), m.groupValues[1].toInt(), m.groupValues[3].toIntOrNull()) }
        return found.maxByOrNull { it.range.last - it.range.first }
    }

    /** [text] with the given ranges cut out and spacing tidied. */
    fun strip(text: String, vararg ranges: IntRange): String {
        var out = text
        for (r in ranges.sortedByDescending { it.first }) out = out.removeRange(r)
        return out.replace(Regex("\\s{2,}"), " ").trim()
    }
}

data class TimeMatch(val range: IntRange, val time: java.time.LocalTime)

/** Finds times like "5pm", "at 5:30 pm", "17:00", "noon" in free text. */
object TimeParser {
    private val opt = RegexOption.IGNORE_CASE
    private val ampm = Regex("\\b(?:at\\s+)?(1[0-2]|0?[1-9])(?::([0-5]\\d))?\\s*([ap])\\.?m\\b\\.?", opt)
    private val h24 = Regex("\\b(?:at\\s+)?([01]?\\d|2[0-3]):([0-5]\\d)\\b", opt)
    private val named = Regex("\\b(?:at\\s+)?(noon|midnight)\\b", opt)

    fun find(text: String): TimeMatch? {
        val found = mutableListOf<TimeMatch>()
        for (m in ampm.findAll(text)) {
            var h = m.groupValues[1].toInt() % 12
            if (m.groupValues[3].equals("p", true)) h += 12
            found += TimeMatch(m.range, java.time.LocalTime.of(h, m.groupValues[2].toIntOrNull() ?: 0))
        }
        for (m in h24.findAll(text)) found += TimeMatch(m.range, java.time.LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()))
        for (m in named.findAll(text)) found += TimeMatch(m.range, if (m.groupValues[1].equals("noon", true)) java.time.LocalTime.NOON else java.time.LocalTime.MIDNIGHT)
        return found.maxByOrNull { it.range.last - it.range.first }
    }
}
