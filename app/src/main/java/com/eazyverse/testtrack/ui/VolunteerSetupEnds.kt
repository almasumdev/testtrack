package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Ticket
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.FirstNight
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import java.time.Instant

/*
 * What a volunteer setup's page turns into once it is over: the spot is theirs, with what tonight
 * asks, or it is not, with what to do next.
 */

/** "You're in": what tonight and the nights after it ask, and what they pay. */
@Composable
internal fun SetupJoined(
    setup: VolunteerSetup,
    now: Instant,
) {
    val t = Tt.colors
    val apps = setup.apps.size
    // Settled by the server when it confirmed them, so nothing here depends on the hour any more.
    val first = if (setup.first(now) is FirstNight.CountsUntil) FirstNight.Counts else setup.first(now)
    val pay = trn(R.plurals.common_tix, setup.tixNight)
    CenteredState {
        RobotHolding(Prop.Seal, size = 112.dp, description = tr(R.string.vset_in_title))
        Spacer(Modifier.height(14.dp))
        Text(tr(R.string.vset_in_title), style = tileStyle(20f, 25f, FontWeight.Bold), color = t.text)
        Spacer(Modifier.height(6.dp))
        Text(
            tr(R.string.vset_in_line, crewShown(setup.crewName)),
            style = TextStyles.PageLine,
            color = t.text2,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        CrewCard(Modifier.widthIn(max = SetupPageMax)) {
            val openAll = trn(R.plurals.vset_step_open_all, apps)
            when (first) {
                FirstNight.Optional -> {
                    JoinedStep(Lucide.Moon, tr(R.string.vset_step_tonight_optional), trn(R.plurals.vset_step_open_all_for, apps, apps, pay))
                    JoinedStep(Lucide.CalendarDays, tr(R.string.vset_step_from_tomorrow), tr(R.string.vset_step_every_night))
                }
                FirstNight.Tomorrow ->
                    JoinedStep(Lucide.CalendarDays, tr(R.string.vset_step_from_tomorrow), tr(R.string.vset_step_every_night))
                else -> JoinedStep(Lucide.Moon, tr(R.string.vset_step_tonight), openAll)
            }
            JoinedStep(
                Lucide.Ticket,
                tr(R.string.vset_step_finish),
                tr(R.string.vset_step_pay, pay, setup.tixTotal),
                last = true,
            )
        }
        Spacer(Modifier.height(16.dp))
        SetupWarn(
            when (first) {
                FirstNight.Optional -> tr(R.string.vset_miss_tomorrow)
                FirstNight.Tomorrow -> tr(R.string.vset_miss)
                else -> sentences(tr(R.string.vset_miss), tr(R.string.vset_counts))
            },
            center = true,
        )
    }
}

/** One step of what comes now: a small line over what to do, a dotted line down to the next. */
@Composable
private fun JoinedStep(
    icon: ImageVector,
    label: String,
    what: String,
    last: Boolean = false,
) {
    val t = Tt.colors
    val dots = t.glassBorderStrong
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(icon, 36.dp, corner = 18.dp, glyph = 18.dp)
            if (!last) {
                Box(
                    Modifier.weight(1f).width(2.dp).padding(vertical = 3.dp).fillMaxHeight().drawBehind {
                        val gap = 4.dp.toPx()
                        drawLine(
                            dots,
                            Offset(size.width / 2, 0f),
                            Offset(size.width / 2, size.height),
                            strokeWidth = size.width,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, gap)),
                        )
                    },
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 16.dp)) {
            Text(label, style = tileStyle(12.5f, 16f, FontWeight.Normal), color = t.text3)
            Text(what, style = TextStyles.SettingTitle, color = t.text)
        }
    }
}

/** The foot once it is over without a spot: the next thing to do, and the way to clear the apps away. */
@Composable
internal fun SetupOverDock(
    ending: SetupEnding,
    busy: Boolean,
    /** Any of its apps are still on this phone. */
    canUninstall: Boolean,
    onAgain: () -> Unit,
    onOtherCrews: () -> Unit,
    onUninstall: () -> Unit,
) = SetupDock {
    if (ending.again) {
        Primary(tr(R.string.vset_start_again), busy = busy, mark = rememberVectorPainter(Lucide.HandHeart), onClick = onAgain)
    } else {
        Primary(tr(R.string.vset_other_crews), onClick = onOtherCrews)
    }
    if (canUninstall) InlineAction(tr(R.string.vset_uninstall), Modifier.padding(top = 4.dp), onClick = onUninstall)
}
