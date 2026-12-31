package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Ticket
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CantStart
import com.eazyverse.testtrack.domain.FirstNight
import com.eazyverse.testtrack.domain.OpensForm
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.StartRefusal
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
import java.time.Duration
import java.time.Instant

/*
 * What a volunteer agrees to before a spot is held: the pay, the installs and the time for them, and
 * what the first night asks at this hour of their own day. And why a setup can't start.
 */

/** A setup is three hours; one that would end in the night runs on to the morning, and is said by its end. */
private val SetupHours: Duration = Duration.ofMinutes(190)

@Composable
internal fun VolunteerDealSheet(
    spot: VolunteerSpot,
    /** They are not known to be on every testers group the apps need. */
    needsGroup: Boolean,
    busy: Boolean,
    /** Handed the way to close the sheet, and what follows once it is gone. */
    onStart: (close: (() -> Unit) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    now: Instant = Instant.now(),
) {
    val apps = spot.apps ?: spot.icons.size
    val nights = (spot.runDays - spot.firstNight + 1).coerceAtLeast(0)
    PickerSheet(
        title = tr(R.string.lobby_join_title, crewShown(spot.name)),
        onDismiss = onDismiss,
        subtitle = spot.nightLine,
        skipHalf = true,
        leading = { IconTile(Lucide.HandHeart, 36.dp, corner = 12.dp) },
    ) { close ->
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            DealStats(trn(R.plurals.common_tix, CrewRules.VOLUNTEER_NIGHT_TIX), spot.tix, nights)
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (needsGroup) SheetLine(Lucide.Users, AnnotatedString(tr(R.string.vset_line_group)))
                SheetLine(Lucide.Download, AnnotatedString(installLine(apps, spot.setupUntil, now)))
                FirstNightLines(spot.first(now) ?: FirstNight.Counts, now)
            }
        }
        Spacer(Modifier.height(16.dp))
        Primary(
            tr(R.string.vset_start),
            Modifier.padding(bottom = 20.dp),
            busy = busy,
            mark = rememberVectorPainter(Lucide.HandHeart),
            onClick = { onStart(close) },
        )
    }
}

@Composable
private fun installLine(
    apps: Int,
    until: Instant?,
    now: Instant,
): String =
    if (until == null || Duration.between(now, until) <= SetupHours) {
        trn(R.plurals.vset_line_within, apps)
    } else {
        trn(R.plurals.vset_line_by, apps, apps, opensWhen(until, now, hour24 = phoneHour24(), form = OpensForm.ROW))
    }

/** What tonight and the nights after it ask, then what a missed one costs. */
@Composable
private fun FirstNightLines(
    first: FirstNight,
    now: Instant,
) {
    val pay = trn(R.plurals.common_tix, CrewRules.VOLUNTEER_NIGHT_TIX)
    when (first) {
        FirstNight.Counts -> {
            SheetLine(Lucide.Moon, AnnotatedString(tr(R.string.vset_every_tonight)))
            SetupWarn(tr(R.string.vset_miss))
        }
        is FirstNight.CountsUntil -> {
            val at = opensWhen(first.by, now, hour24 = phoneHour24(), form = OpensForm.ROW)
            SheetLine(Lucide.Moon, strong(R.string.vset_done_by, at))
            SheetLine(Lucide.Clock, strong(R.string.vset_done_after, at, pay))
            SetupWarn(tr(R.string.vset_miss_counts))
        }
        FirstNight.Optional -> OptionalFirstNight(pay)
        FirstNight.Tomorrow -> {
            SheetLine(Lucide.Moon, AnnotatedString(tr(R.string.vset_every_tomorrow)))
            SetupWarn(tr(R.string.vset_miss))
        }
    }
}

/** Tonight is theirs to take or leave, and every night after it counts. */
@Composable
private fun OptionalFirstNight(pay: String) {
    SheetLine(Lucide.Moon, strong(R.string.vset_tonight_pays, pay))
    SheetLine(Lucide.CalendarDays, AnnotatedString(tr(R.string.vset_from_tomorrow)))
    SetupWarn(tr(R.string.vset_miss_tomorrow))
}

/** What a night pays and the most it can come to: side by side, or one over the other at big text. */
@Composable
private fun DealStats(
    pay: String,
    most: Int,
    nights: Int,
) {
    val first: @Composable (Modifier) -> Unit = { DealStat(Lucide.Ticket, pay, tr(R.string.vset_a_night), it) }
    val second: @Composable (Modifier) -> Unit = {
        DealStat(Lucide.Moon, tr(R.string.vset_up_to, most), trn(R.plurals.common_nights, nights), it)
    }
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            first(Modifier.weight(1f).fillMaxHeight())
            second(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun DealStat(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier,
) {
    val t = Tt.colors
    Row(modifier.tileFrame(fill = t.glass).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(value, style = tileStyle(15f, 18f, FontWeight.Bold), color = t.text)
            Text(label, style = tileStyle(12.5f, 15f, FontWeight.Normal), color = t.text3)
        }
    }
}

/** A setup that can't start, said over the list it was asked from, with the next thing to do. */
@Composable
internal fun CantStartSheet(
    refusal: StartRefusal,
    onOpenSetup: (String) -> Unit,
    onOtherCrews: () -> Unit,
    onDismiss: () -> Unit,
    now: Instant = Instant.now(),
) {
    val crew = crewShown(refusal.crewName)
    val wait = refusal.until?.let { waitLine(crew, it, refusal.why == CantStart.WAIT_ALL, now, phoneHour24()) }
    val (title, line) =
        when (refusal.why) {
            CantStart.NO_ROOM -> tr(R.string.vset_cant_taken) to tr(R.string.vset_cant_taken_line)
            CantStart.CREW_ENDED -> tr(R.string.vset_end_crew, crew) to tr(R.string.vset_end_crew_line)
            CantStart.NOT_STARTED -> tr(R.string.vset_cant_not_started, crew) to tr(R.string.vset_cant_not_started_line)
            CantStart.TOO_LATE -> tr(R.string.vset_end_late, crew) to tr(R.string.vset_end_late_line)
            CantStart.HAS_SEAT -> tr(R.string.vset_end_seat, crew) to tr(R.string.vset_end_seat_line)
            CantStart.ALREADY_HERE -> tr(R.string.vset_cant_here, crew) to tr(R.string.vset_cant_here_line)
            CantStart.SETTING_UP -> tr(R.string.vset_cant_setting_up) to tr(R.string.vset_cant_setting_up_line)
            CantStart.PHONE_BUSY -> tr(R.string.vset_cant_phone_busy) to tr(R.string.vset_cant_phone_busy_line)
            CantStart.SAME_PHONE -> tr(R.string.vset_end_phone, crew) to tr(R.string.vset_end_phone_line)
            CantStart.WAIT_CREW -> tr(R.string.vset_cant_wait, crew) to wait.orEmpty()
            CantStart.WAIT_ALL -> tr(R.string.vset_cant_wait_all) to wait.orEmpty()
            CantStart.LIMIT -> tr(R.string.vset_cant_limit) to tr(R.string.vset_cant_limit_line)
        }
    val open = refusal.setupId?.takeIf { refusal.why == CantStart.SETTING_UP }
    PickerSheet(
        title = title,
        onDismiss = onDismiss,
        skipHalf = true,
        leading = { IconTile(Lucide.Users, 36.dp, corner = 12.dp, tint = Tt.colors.warn, ground = Tone.WARN.soft()) },
        headerGap = 8.dp,
    ) { close ->
        Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            if (line.isNotEmpty()) Text(line, style = TextStyles.DialogBody, color = Tt.colors.text2)
            Spacer(Modifier.height(16.dp))
            if (open != null) {
                Primary(tr(R.string.vset_cant_setting_up_open)) { close { onOpenSetup(open) } }
            } else {
                Primary(tr(R.string.vset_other_crews)) { close(onOtherCrews) }
            }
        }
    }
}
