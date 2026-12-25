package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.rangeInMonth
import com.eazyverse.testtrack.domain.serverCrewName
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * A finished crew as the Record tab draws it, and the plain rules for what its tile says.
 *
 * The server decides every one of these facts; this only words them. Pure functions over values,
 * so each is checked on a desk without a device.
 */

/** How one member's run in one crew came to. Times are ISO strings, null where there are none. */
data class CrewRecord(
    val crewId: String,
    val crewNumber: Int = 0,
    val crewName: String = "",
    val startedAt: String? = null,
    val endedAt: String? = null,
    val runDays: Int = CrewRules.RUN_DAYS,
    /** Nights they owed something and the night was over: how long their app was tested. */
    val memberNights: Int = 0,
    val appName: String = "",
    val packageName: String = "",
    val appIcon: String = "",
    val outcome: RecordOutcome = RecordOutcome.FINISHED,
    val leftDay: Int? = null,
    /** Testers who opened the app every night it was owed: what Google's 12 is about. */
    val testersEveryDay: Int = 0,
    val counted: Boolean = false,
    val floor: Int = CrewRules.FLOOR,
    val movedToCrewNumber: Int? = null,
    val movedToCrewId: String? = null,
    val outReason: String? = null,
    val doneAt: String? = null,
    /** The member's one answer, null until given; [prodAccessUntil] is the last moment to give it. */
    val prodAccess: Boolean? = null,
    val prodAccessUntil: String? = null,
    val prodAccessReward: Int = 0,
    val perfectClaimAmount: Int = 0,
    val perfectClaimedAt: String? = null,
    val perfectClaimable: Boolean = false,
    val pruned: Boolean = false,
    /** The seat cost tix (false for one the team placed free), and how many came back. */
    val charged: Boolean = false,
    val tixSpent: Int = 0,
    val tixRefunded: Int = 0,
    /** The member's nights in order; empty for a record kept before they were. */
    val nights: List<NightMark> = emptyList(),
    /** The same nights as counts, which stay once the crew is pruned. */
    val nightCounts: Map<NightMark, Int> = emptyMap(),
    /** The other apps in the crew, never the reader's own. */
    val crewApps: List<RecordApp> = emptyList(),
)

/** How one of the member's nights went. */
enum class NightMark {
    KEPT,
    SHORT,
    MISSED,
    LET_OFF,
    REPORTED,
    AFTER_LEFT,
    NOT_IN,
    ;

    companion object {
        fun of(wire: String) = entries.firstOrNull { it.name.equals(wire, ignoreCase = true) } ?: NOT_IN
    }
}

/** Another member's app in the crew; [left] when it did not finish the run. */
data class RecordApp(
    val name: String,
    val packageName: String,
    val icon: String,
    val left: Boolean,
)

enum class RecordOutcome {
    FINISHED,
    LEFT,
    REMOVED,
    MOVED,
    CANCELLED,
    ;

    companion object {
        fun of(wire: String) = entries.firstOrNull { it.name.equals(wire, ignoreCase = true) } ?: FINISHED
    }
}

/** Which of a tile's buttons was tapped and is sending. */
enum class RecordBusy { YES, NO, CLAIM }

/** The tile's one line of what happened, and how loudly it says it. */
fun recordHeadline(r: CrewRecord): Pair<String, Tone> =
    when (r.outcome) {
        RecordOutcome.FINISHED ->
            trn(R.plurals.cpage_record_finished_with, r.testersEveryDay) to if (r.testersEveryDay >= r.floor) Tone.OK else Tone.WARN
        RecordOutcome.LEFT ->
            (r.leftDay?.let { tr(R.string.cpage_record_left_on_day, it) } ?: tr(R.string.cpage_record_left)) to Tone.QUIET
        RecordOutcome.REMOVED -> {
            val day = r.leftDay
            val reason = cleanReason(r.outReason)
            when {
                day != null && reason != null -> tr(R.string.cpage_record_out_day_reason, day, reason)
                day != null -> tr(R.string.cpage_line_taken_out_day, day)
                reason != null -> tr(R.string.cpage_record_out_team_reason, reason)
                else -> tr(R.string.cpage_record_out_team)
            } to Tone.BAD
        }
        RecordOutcome.MOVED ->
            (
                r.movedToCrewNumber?.let { tr(R.string.cpage_record_moved_to, crewShown(serverCrewName(it))) }
                    ?: tr(R.string.cpage_record_moved_elsewhere)
            ) to Tone.ACCENT
        RecordOutcome.CANCELLED -> tr(R.string.cpage_record_crew_cancelled) to Tone.QUIET
    }

/**
 * The days the crew ran, in this phone's calendar: "Oct 6 to 19", "Sep 22 to Oct 5", or one day
 * for a crew cancelled before it ran. [CrewRecord.endedAt] is the midnight after the last night,
 * so the last day is the one before it.
 */
fun recordDates(
    r: CrewRecord,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val endAt = instantOf(r.endedAt) ?: instantOf(r.doneAt)
    val started = instantOf(r.startedAt)
    if (r.outcome == RecordOutcome.CANCELLED || started == null || endAt == null) {
        return (endAt ?: started)?.let { shortDate(it, zone) }.orEmpty()
    }
    val day = { date: LocalDate -> shortDate(date.atStartOfDay(zone).toInstant(), zone) }
    val last = endAt.atZone(zone).minusMinutes(1).toLocalDate()
    val first = last.minusDays((r.runDays - 1).coerceAtLeast(0).toLong())
    return when {
        first == last -> day(last)
        first.month == last.month -> rangeInMonth(R.string.cpage_record_dates_same_month, first, last)
        else -> tr(R.string.cpage_record_dates, day(first), day(last))
    }
}

/** The production question is open: a finished run, not answered, and still inside its days. */
fun asksProdAccess(
    r: CrewRecord,
    now: Instant = Instant.now(),
): Boolean =
    r.outcome == RecordOutcome.FINISHED &&
        r.prodAccess == null &&
        instantOf(r.prodAccessUntil)?.let { now < it } == true

/** The question's days ran out with no answer. */
fun prodAccessMissed(
    r: CrewRecord,
    now: Instant = Instant.now(),
): Boolean =
    r.outcome == RecordOutcome.FINISHED &&
        r.prodAccess == null &&
        instantOf(r.prodAccessUntil)?.let { now >= it } == true

/** A perfect run's tix wait to be claimed. They never run out. */
fun canClaimPerfect(r: CrewRecord): Boolean = r.perfectClaimable && r.perfectClaimedAt == null

/**
 * "Details clear in 2 days", or "Details clear tonight" on the last day (true for warn), while a
 * crew's nights and pictures can still be opened. Null when they are gone or were never kept.
 */
fun detailsClear(
    detailsUntil: String?,
    pruned: Boolean,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): Pair<String, Boolean>? {
    if (pruned) return null
    val until = instantOf(detailsUntil)?.takeIf { now < it } ?: return null
    val days = ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), until.atZone(zone).toLocalDate())
    return when {
        days <= 0 -> tr(R.string.cpage_record_clear_tonight) to true
        else -> trn(R.plurals.cpage_record_clear_in, days.toInt()) to false
    }
}

/**
 * When Uninstall all opens: [CrewRules.UNINSTALL_AFTER_DAYS] days after the whole crew finished
 * ([CrewRecord.doneAt]), or after its end when that is missing. Null when neither is known.
 */
fun uninstallOpensAt(r: CrewRecord): Instant? =
    (instantOf(r.doneAt) ?: instantOf(r.endedAt))?.plus(CrewRules.UNINSTALL_AFTER_DAYS.toLong(), ChronoUnit.DAYS)

/** Uninstall all is open. A record with no known end is not held back: the crew is over. */
fun uninstallOpen(
    r: CrewRecord,
    now: Instant = Instant.now(),
): Boolean = uninstallOpensAt(r)?.let { now >= it } ?: true

/**
 * "Opens Nov 24, in 2 days" while Uninstall all is locked, worded like [detailsClear]: the days
 * are whole calendar days on this phone, and the last one is "Opens today". Null once it is open.
 */
fun uninstallOpensLine(
    r: CrewRecord,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): String? {
    val opens = uninstallOpensAt(r)?.takeIf { now < it } ?: return null
    val days = ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), opens.atZone(zone).toLocalDate())
    return when {
        days <= 0 -> tr(R.string.cpage_record_opens_today)
        else -> trn(R.plurals.cpage_record_opens_in, days.toInt(), shortDate(opens, zone), days)
    }
}

/** The member's nights as counts: from the nights while they are there, else from the kept counts. */
fun nightCountsOf(r: CrewRecord): Map<NightMark, Int> =
    if (r.nights.isNotEmpty()) r.nights.groupingBy { it }.eachCount() else r.nightCounts.filterValues { it > 0 }

/** The line under the reader's app on a finished crew's page. */
fun yourAppLine(r: CrewRecord): String =
    when (r.outcome) {
        RecordOutcome.LEFT -> trn(R.plurals.cpage_record_tested_then_left, r.memberNights)
        RecordOutcome.REMOVED -> trn(R.plurals.cpage_record_tested_then_out, r.memberNights)
        else -> tr(R.string.cpage_record_every_night, r.testersEveryDay)
    }

/** The chip over the reader's nights, and how loudly it says it. */
fun nightsSummary(r: CrewRecord): Pair<String, Tone> {
    if (r.outcome == RecordOutcome.LEFT) {
        return trn(R.plurals.cpage_record_tested_then_left, r.memberNights) to Tone.QUIET
    }
    if (r.outcome == RecordOutcome.REMOVED) {
        val said = r.leftDay?.let { tr(R.string.cpage_line_taken_out_day, it) } ?: tr(R.string.cpage_record_taken_out)
        return said to Tone.BAD
    }
    val counts = nightCountsOf(r)
    val owed = counts.filterKeys { it != NightMark.AFTER_LEFT && it != NightMark.NOT_IN }.values.sum()
    val kept = counts[NightMark.KEPT] ?: 0
    return if (owed > 0 && kept == owed) {
        tr(R.string.cpage_record_every_kept) to Tone.OK
    } else {
        tr(R.string.cpage_record_kept_of, kept, owed) to Tone.QUIET
    }
}

/**
 * What a night's square stands for, in the legend under the nights, with how many there were.
 * A night that was not the reader's own is said without a number.
 */
fun nightLegend(
    mark: NightMark,
    outcome: RecordOutcome,
    count: Int,
): String =
    when (mark) {
        NightMark.KEPT -> trn(R.plurals.cpage_night_count_kept, count)
        NightMark.SHORT -> trn(R.plurals.cpage_night_count_short, count)
        NightMark.MISSED -> trn(R.plurals.cpage_night_count_missed, count)
        NightMark.LET_OFF -> trn(R.plurals.cpage_night_count_let_off, count)
        NightMark.REPORTED -> trn(R.plurals.cpage_night_count_reported, count)
        NightMark.AFTER_LEFT ->
            tr(if (outcome == RecordOutcome.REMOVED) R.string.cpage_night_after_out else R.string.cpage_night_after_left)
        NightMark.NOT_IN -> tr(R.string.cpage_night_not_in)
    }

/** One square of a finished run's strip, as a screen reader hears it: "Night 3 kept". */
fun nightSaid(
    mark: NightMark,
    night: Int,
): String =
    tr(
        when (mark) {
            NightMark.KEPT -> R.string.cpage_night_said_kept
            NightMark.SHORT -> R.string.cpage_night_said_short
            NightMark.MISSED -> R.string.cpage_night_said_missed
            NightMark.LET_OFF -> R.string.cpage_night_said_let_off
            NightMark.REPORTED -> R.string.cpage_night_said_reported
            NightMark.AFTER_LEFT -> R.string.cpage_night_said_after_left
            NightMark.NOT_IN -> R.string.cpage_night_said_not_in
        },
        night,
    )

/** The day a crew's details were cleared, "Nov 20", or null when it is not known. */
fun clearedOn(
    detailsUntil: String?,
    zone: ZoneId = ZoneId.systemDefault(),
): String? = instantOf(detailsUntil)?.let { shortDate(it, zone) }

/** Whole days between a crew's end and its details clearing, or null when either is not known. */
fun keptDays(
    endedAt: String?,
    detailsUntil: String?,
): Long? {
    val end = instantOf(endedAt) ?: return null
    val until = instantOf(detailsUntil) ?: return null
    return ChronoUnit.HOURS
        .between(end, until)
        .takeIf { it > 0 }
        ?.let { (it + 12) / 24 }
}

/** The team's words, without a closing full stop, or null when there are none. */
private fun cleanReason(reason: String?): String? {
    val words = reason?.trim() ?: return null
    return words.trimEnd('.', '。').ifEmpty { null }
}
