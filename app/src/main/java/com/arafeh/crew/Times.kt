package com.arafeh.crew

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Times and dates as people say them. */
class Times(private val zone: ZoneId = ZoneId.systemDefault(), h24: Boolean = true, locale: Locale = Locale.ENGLISH) {
    private val clock = DateTimeFormatter.ofPattern(if (h24) "H:mm" else "h:mm", locale)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", locale)
    private val date = DateTimeFormatter.ofPattern("d MMM", locale)
    private val month = DateTimeFormatter.ofPattern("LLLL", locale)

    fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    fun start(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun hour(at: Long): Float = Instant.ofEpochMilli(at).atZone(zone).let { it.hour + it.minute / 60f }
    fun month(d: LocalDate): String = month.format(d)
    fun clock(at: Long): String = clock.format(Instant.ofEpochMilli(at).atZone(zone))
    fun hourName(h: Int): String = clock.format(LocalDate.of(2026, 1, 1).atTime(h % 24, 0))
    fun day(d: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, d)) { 0L -> "Today"; -1L -> "Yesterday"; 1L -> "Tomorrow"; in -6..6 -> weekday.format(d); else -> date.format(d) }
    /** For a list: the time today, and then the day. */
    fun list(at: Long, now: Long): String = if (at == 0L) "" else day(at).let { d -> val t = day(now); if (d == t) clock(at) else day(d, t) }
    /** Clock only today, with the day when it was another one. */
    fun since(at: Long, now: Long): String = day(at).let { d -> if (d == day(now)) clock(at) else "${day(d, day(now))} ${clock(at)}" }

    /** A due day and whether it is late: "Today", "2 days late". Null when it is more than a week away. */
    fun due(due: Long, now: Long): Pair<String, Boolean>? {
        if (due == 0L) return null
        // A day comes as its midnight, in UTC or where the PC is: noon of it is the same day for both.
        val d = Instant.ofEpochMilli(due + 12 * HOUR).atZone(ZoneOffset.UTC).toLocalDate(); val left = ChronoUnit.DAYS.between(day(now), d)
        return when { left < -1 -> "${-left} days late" to true; left == -1L -> "1 day late" to true; left <= 7 -> day(d, day(now)) to false; else -> null }
    }
    fun soon(due: Long, now: Long): Boolean = due != 0L && ChronoUnit.DAYS.between(day(now), Instant.ofEpochMilli(due + 12 * HOUR).atZone(ZoneOffset.UTC).toLocalDate()) <= 3

    companion object {
        const val HOUR = 3_600_000L
        /** "1 h 24 min". */
        fun span(ms: Long): String { val m = (ms / 60_000).coerceAtLeast(0); return when { m < 60 -> "$m min"; m < 48 * 60 -> if (m % 60 == 0L) "${m / 60} h" else "${m / 60} h ${m % 60} min"; else -> "${m / 1440} days" } }
        /** "In 12 minutes". */
        fun until(ms: Long): String { val m = (ms + 59_999) / 60_000; return when { m <= 0 -> "Now"; m == 1L -> "In 1 minute"; m < 60 -> "In $m minutes"; else -> "In ${span(m * 60_000)}" } }
        /** "2:14", as a stopwatch. */
        fun watch(seconds: Long): String = seconds.coerceAtLeast(0).let { s -> if (s < 3600) "%d:%02d".format(Locale.ROOT, s / 60, s % 60) else "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) }
        fun week(d: LocalDate): LocalDate = d.with(DayOfWeek.MONDAY)
    }
}
