package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/*
 * The words under an open crew's name: about when it will start.
 *
 * Pure over values, with the clock and the zone passed in, so every branch is tested on a desk.
 * The server only says when the crew will probably be full. A run starts at the reader's own
 * midnight after that, so the day count is worked out here, on this phone, in this zone.
 */

/** The estimate line. [known] is false for "no estimate yet", which is drawn quieter and without the clock. */
data class StartEstimate(
    val text: String,
    val known: Boolean,
)

/**
 * What the open crew says about when it starts, or null when the server sent nothing to say.
 *
 * The start is the first local midnight after [likelyFullAt]. Counted from now it is tonight (the
 * coming midnight), tomorrow night (the one after), then in about so many days, weeks, or over a
 * month. A basis of "new" means no history to go on, whatever else came with it.
 */
fun startEstimate(
    likelyFullAt: String?,
    likelyBasis: String?,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): StartEstimate? {
    if (likelyBasis == "new") return StartEstimate(tr(R.string.seat_estimate_none), known = false)
    val full = instantOf(likelyFullAt) ?: return null

    val coming =
        now
            .atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
    val start =
        full
            .atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
    val text =
        when {
            // Already full, or full before the coming midnight: it starts at that one.
            !start.isAfter(coming) -> tr(R.string.seat_estimate_tonight)
            start == coming.toLocalDate().plusDays(1).atStartOfDay(zone) -> tr(R.string.seat_estimate_tomorrow_night)
            else -> {
                val days = ((start.toEpochSecond() - now.epochSecond) / DAY_SECONDS).roundToLong().coerceAtLeast(2L)
                when {
                    days < 14L -> trn(R.plurals.seat_estimate_days, days.toInt())
                    days < 35L -> trn(R.plurals.seat_estimate_weeks, (days / 7.0).roundToLong().toInt())
                    else -> tr(R.string.seat_estimate_month)
                }
            }
        }
    return StartEstimate(text, known = true)
}

private const val DAY_SECONDS = 86_400.0

/** "9 of 15 seats left", "1 seat left", or "No seats left" for the open crew's name line, out of the crew's own [size]. */
fun seatsLeftText(
    free: Int,
    size: Int,
): String =
    when {
        free <= 0 -> tr(R.string.seat_seats_none)
        else -> trn(R.plurals.seat_seats_left, free, free, size)
    }
