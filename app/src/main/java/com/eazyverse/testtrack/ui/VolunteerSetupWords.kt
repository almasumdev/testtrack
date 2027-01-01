package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.CirclePlus
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.FirstNight
import com.eazyverse.testtrack.domain.OpensForm
import com.eazyverse.testtrack.domain.SetupNote
import com.eazyverse.testtrack.domain.SetupOver
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import java.time.Duration
import java.time.Instant

/*
 * What a volunteer setup says, apart from how it is drawn: its clock, the line under its meter, and
 * how it ended.
 */

/** Two sentences in a row, in the language's own order and spacing. */
internal fun sentences(
    first: String,
    second: String,
): String = tr(R.string.common_join_sentences, first, second)

/** "2h 14m", "1h" or "42m"; never 0m while there is time. */
internal fun setupTime(left: Duration): String {
    val minutes = left.toMinutes().coerceAtLeast(1)
    return if (minutes >= 60 && minutes % 60 == 0L) tr(R.string.common_time_hours, minutes / 60) else untilStart(minutes * 60_000)
}

/** Below this the clock turns amber. */
internal val SetupHurry: Duration = Duration.ofHours(1)

/** The line under the meter: its words, and an amber one's mark. */
internal class SetupLine(
    val text: String,
    val icon: ImageVector? = null,
    val warn: Boolean = false,
)

internal fun setupLine(
    view: SetupView,
    now: Instant,
    hour24: Boolean,
): SetupLine {
    // Every app can be in while a testers group is still to join: one the crew needs since a new app came.
    val toGo = if (view.toGo == 0) tr(R.string.vset_line_group) else trn(R.plurals.vset_to_go, view.toGo)
    return when (view.note) {
        SetupNote.OTHER_PHONE -> SetupLine(tr(R.string.vset_other_phone), Lucide.Smartphone, warn = true)
        SetupNote.OFFLINE -> SetupLine(tr(R.string.vset_offline), Lucide.WifiOff, warn = true)
        SetupNote.GOOGLE_AWAY -> SetupLine(tr(R.string.vset_google_away), Lucide.CloudOff, warn = true)
        SetupNote.NOT_COUNTED -> SetupLine(trn(R.plurals.vset_not_counted, view.notCounted), Lucide.Hourglass, warn = true)
        SetupNote.FINISHING -> SetupLine(tr(R.string.vset_seconds))
        SetupNote.ADDED -> SetupLine(sentences(trn(R.plurals.vset_added, view.added), toGo), Lucide.CirclePlus)
        SetupNote.TO_GO -> SetupLine(sentences(toGo, tonightLine(view.setup.first(now), now, hour24)))
    }
}

private fun tonightLine(
    first: FirstNight,
    now: Instant,
    hour24: Boolean,
): String =
    when (first) {
        FirstNight.Counts -> tr(R.string.vset_counts)
        is FirstNight.CountsUntil -> tr(R.string.vset_finish_by, opensWhen(first.by, now, hour24 = hour24, form = OpensForm.ROW))
        FirstNight.Optional -> tr(R.string.vset_optional)
        FirstNight.Tomorrow -> tr(R.string.vset_first_tomorrow)
    }

/** How a setup that is over is said, and whether the same crew can be tried again right away. */
internal class SetupEnding(
    val prop: Prop,
    val title: String,
    val line: String,
    val again: Boolean = false,
)

/** [again] is only offered where nothing makes them wait. */
@Composable
internal fun setupEnding(
    setup: VolunteerSetup,
    now: Instant,
): SetupEnding {
    val crew = crewShown(setup.crewName)
    val hour24 = phoneHour24()
    val wait = setup.retryAt?.takeIf { it.isAfter(now) }?.let { waitLine(crew, it, setup.retryAll, now, hour24) }
    return when (SetupOver.of(setup)) {
        SetupOver.TIME_OUT -> {
            val counted = setup.apps.count { it.installed }
            val open = tr(R.string.vset_end_open_again)
            val line = if (counted > 0) sentences(open, trn(R.plurals.vset_end_apps_count, counted)) else open
            SetupEnding(Prop.Clock, tr(R.string.vset_end_time), wait ?: line, again = wait == null)
        }
        SetupOver.UNFIT ->
            SetupEnding(
                Prop.Phone,
                tr(R.string.vset_end_unfit, crew),
                trn(R.plurals.vset_end_unfit_line, setup.apps.count { it.reported }),
            )
        SetupOver.SPOT_CLOSED -> SetupEnding(Prop.Seal, tr(R.string.vset_end_closed, crew), tr(R.string.vset_end_closed_line))
        SetupOver.CREW_ENDED -> SetupEnding(Prop.Flag, tr(R.string.vset_end_crew, crew), tr(R.string.vset_end_crew_line))
        SetupOver.HAS_SEAT -> SetupEnding(Prop.Seal, tr(R.string.vset_end_seat, crew), tr(R.string.vset_end_seat_line))
        SetupOver.SAME_PHONE -> SetupEnding(Prop.Phone, tr(R.string.vset_end_phone, crew), tr(R.string.vset_end_phone_line))
        SetupOver.TOO_LATE -> SetupEnding(Prop.Calendar, tr(R.string.vset_end_late, crew), tr(R.string.vset_end_late_line))
        SetupOver.GOOGLE_AWAY -> SetupEnding(Prop.Kite, tr(R.string.vset_end_other, crew), tr(R.string.vset_end_google_line))
        SetupOver.SERVER_LATE -> SetupEnding(Prop.Kite, tr(R.string.vset_end_other, crew), tr(R.string.vset_end_gap_line))
        SetupOver.GAVE_BACK -> SetupEnding(Prop.Kite, tr(R.string.vset_end_gave), wait ?: tr(R.string.vset_give_line))
        SetupOver.RELEASED -> SetupEnding(Prop.Kite, tr(R.string.vset_end_other, crew), wait ?: tr(R.string.vset_end_other_line))
    }
}

/** "You can try Crew 65 again tomorrow at 8:30 AM.", or for every crew. */
internal fun waitLine(
    crew: String,
    until: Instant,
    all: Boolean,
    now: Instant,
    hour24: Boolean,
): String {
    // A wait for every crew is days long, so it is a date.
    if (all) return styled(R.string.vset_wait_all_note, shortDate(until)).text
    return tr(R.string.vset_again_at, crew, opensWhen(until, now, hour24 = hour24))
}
