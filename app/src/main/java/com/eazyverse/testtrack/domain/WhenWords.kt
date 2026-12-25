package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * A moment as a sentence says it: when something opens, and the time of day under a picture. Each
 * way of saying it is its own string, so no screen cuts words out of another's.
 */

/** How much is said about a moment still to come. */
enum class OpensForm {
    /** "today at 2:10 PM", "tomorrow at 2:10 PM", "on Friday at 2:10 PM". */
    FULL,

    /** Today left unsaid, as in "Back at 2:10 PM": "at 2:10 PM", "tomorrow at 2:10 PM", "on Friday at 2:10 PM". */
    NO_TODAY,

    /** For a narrow ticket: "today 9:40 AM", "tomorrow 9:40 AM", "Fri 9:40 AM". */
    SHORT,

    /** For a row: "6:40 PM" today, "tomorrow 6:40 PM", "on Friday at 6:40 PM". */
    ROW,
}

/**
 * When [at] comes, said the way a person says it, in one of [OpensForm]. [hour24] is the phone's own
 * setting, as on every review; without it (the crew pages) the time is in the language's usual
 * format.
 */
fun opensWhen(
    at: Instant,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    hour24: Boolean? = null,
    form: OpensForm = OpensForm.FULL,
): String {
    val then = at.atZone(zone)
    val time = hour24?.let { clockTime(at, it, zone) } ?: usualTime(then)
    return when (ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), then.toLocalDate())) {
        0L ->
            when (form) {
                OpensForm.FULL -> tr(R.string.common_when_today, time)
                OpensForm.NO_TODAY -> tr(R.string.common_when_time, time)
                OpensForm.SHORT -> tr(R.string.common_when_today_short, time)
                OpensForm.ROW -> time
            }
        1L ->
            when (form) {
                OpensForm.FULL, OpensForm.NO_TODAY -> tr(R.string.common_when_tomorrow, time)
                OpensForm.SHORT, OpensForm.ROW -> tr(R.string.common_when_tomorrow_short, time)
            }
        else ->
            if (form == OpensForm.SHORT) {
                tr(R.string.common_when_day_short, then.format(dateFormat(R.string.common_date_weekday)), time)
            } else {
                tr(R.string.common_when_day, then.format(dateFormat(R.string.common_date_weekday_full)), time)
            }
    }
}

/** The phone's own short time while it speaks the words' language, otherwise that language's. */
private fun usualTime(then: ZonedDateTime): String {
    val usual = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val ours = Locale.getDefault().language == Words.locale.language
    return then.format(if (ours) usual else usual.withLocale(Words.locale))
}

/** A time of day inside a sentence about a picture, where English writes "9:14 pm". */
fun clockInSentence(
    at: Instant,
    hour24: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val time = clockTime(at, hour24, zone)
    return if (Words.locale.language == "en") time.lowercase(Locale.ROOT) else time
}
