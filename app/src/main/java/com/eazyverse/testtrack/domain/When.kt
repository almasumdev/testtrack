package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * Times, said one way everywhere: the server's ISO strings read once, a day as "Nov 9", a time of
 * day in the phone's own 12 or 24 hour clock, and how long is left.
 */

/** An ISO time from the server, with or without an offset; null when blank or not a time. */
fun instantOf(iso: String?): Instant? =
    iso?.takeIf { it.isNotBlank() }?.let {
        runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(it) }.getOrNull()
    }

private val formats = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

/** The formatter for a date or clock pattern resource, in the language of the words. */
fun dateFormat(pattern: Int): DateTimeFormatter {
    val key = tr(pattern) to Words.locale
    return formats.getOrPut(key) { DateTimeFormatter.ofPattern(key.first, key.second) }
}

/** A day, month first and no year: "Nov 9", in [zone]. */
fun shortDate(
    at: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String = at.atZone(zone).format(dateFormat(R.string.common_date_month_day))

/**
 * Two days of one month, said by [join]. Each end has its own pattern, so a language can put the
 * month on either: "Oct 6 to 19", "6 – 19 Eki".
 */
fun rangeInMonth(
    join: Int,
    first: LocalDate,
    last: LocalDate,
): String = tr(join, first.format(dateFormat(R.string.common_date_range_from)), last.format(dateFormat(R.string.common_date_range_to)))

/** [shortDate] for a time in epoch milliseconds. */
fun shortDate(
    millis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): String = shortDate(Instant.ofEpochMilli(millis), zone)

/**
 * A time of day the way the phone's clock shows it: "8:15 PM", or "20:15" when [hour24], which
 * the screen reads from the phone's own setting (DateFormat.is24HourFormat).
 */
fun clockTime(
    at: Instant,
    hour24: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): String = at.atZone(zone).format(dateFormat(if (hour24) R.string.common_clock_24 else R.string.common_clock_12))

private const val HOUR_MS = 3_600_000L

/**
 * How long is left until [until], in whole units rounded down so it never promises more time than
 * there is. [wrap] is the string the amount goes into, such as R.string.common_time_left for
 * "1d 20h left"; null gives the amount alone. [daysOnly] drops the hours from a time over a day:
 * "2d left". Past the deadline it is "Due now", never wrapped.
 */
fun timeLeft(
    until: Long,
    now: Long,
    wrap: Int?,
    daysOnly: Boolean = false,
): String {
    val left = until - now
    if (left <= 0) return tr(R.string.common_due_now)
    val hours = left / HOUR_MS
    val days = hours / 24
    val amount =
        when {
            hours >= 24 && (daysOnly || hours % 24 == 0L) -> tr(R.string.common_time_days, days)
            hours >= 24 -> tr(R.string.common_time_days_hours, days, hours % 24)
            hours >= 1 -> tr(R.string.common_time_hours, hours)
            else -> tr(R.string.common_time_minutes, maxOf(1, left / 60_000))
        }
    return if (wrap == null) amount else tr(wrap, amount)
}
