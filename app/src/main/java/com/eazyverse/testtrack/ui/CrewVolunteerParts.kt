package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserX
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * A volunteer's own parts of a crew's page: their spot and what it has paid, and what the page
 * says once the spot is over. Plus the small hand that marks a volunteer's face anywhere.
 */

/** The hand on a volunteer's face: a filled accent round with a ring in the card's colour. */
@Composable
internal fun VolunteerBadge(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(t.accent)
            .border(1.5.dp, t.bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.HandHeart, null, Modifier.size(size * 0.62f), tint = t.onAccent) }
}

/** Figures side by side in a tinted block: what a volunteer has done and earned. */
@Composable
internal fun VolunteerStats(
    stats: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    TintBox(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            stats.forEachIndexed { i, (value, label) ->
                if (i > 0) Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(value, style = tileStyle(20f, 24f, FontWeight.Bold), color = Tt.colors.text)
                    Text(label, style = TextStyles.NoteLine, color = Tt.colors.text3)
                }
            }
        }
    }
}

/** The volunteer's spot during the run: what each night pays, the way out, and the nights so far. */
@Composable
internal fun VolunteerCard(
    crew: Crew,
    actions: CrewActions,
) {
    val spot = crew.volunteer ?: return
    // Tonight is still to go until it is paid, so the two always add up to the volunteer's nights.
    val toGo = (crew.ownNights - (crew.ownDay - 1).coerceAtLeast(0)).coerceAtLeast(0)
    CrewCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Lucide.HandHeart, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr(R.string.lobby_vol_card_title), style = AppTileName, color = Tt.colors.text)
                Text(
                    trn(R.plurals.lobby_vol_card_pay, CrewRules.VOLUNTEER_NIGHT_TIX),
                    style = TextStyles.NoteLine,
                    color = Tt.colors.text3,
                )
            }
            InlineAction(
                tr(R.string.lobby_vol_leave),
                leading = Lucide.LogOut,
                color = Tt.colors.bad,
                busy = actions.busySeat == spot.id,
            ) { actions.onLeaveVolunteer(crew) }
        }
        VolunteerStats(
            listOf(
                "${spot.nightsPaid}" to trn(R.plurals.lobby_vol_stat_nights_done, spot.nightsPaid),
                trn(R.plurals.common_tix, spot.tixEarned) to tr(R.string.lobby_vol_stat_earned),
                "$toGo" to trn(R.plurals.lobby_vol_stat_nights_to_go, toGo),
            ),
            Modifier.padding(top = 12.dp),
        )
    }
}

/** The spot is over before the run: taken out, left, closed by an app coming back, or by the team. */
@Composable
internal fun VolunteerEndedHero(
    crew: Crew,
    actions: CrewActions,
) {
    val spot = crew.volunteer ?: return
    val missed = spot.lastNight?.let { tr(R.string.lobby_vol_night_missed, it + 1) } ?: tr(R.string.lobby_vol_a_night_missed)
    val (chip, headline, line) =
        when (spot.state) {
            "out" ->
                Triple(
                    tr(R.string.lobby_vol_out_chip),
                    tr(R.string.lobby_vol_out_title, crewShown(crew.name)),
                    spot.endReason.ifBlank { missed },
                )
            "released" ->
                Triple(
                    tr(R.string.lobby_vol_closed_chip),
                    tr(R.string.lobby_vol_closed_title, crewShown(crew.name)),
                    tr(R.string.lobby_vol_closed_line),
                )
            "removed" ->
                Triple(
                    tr(R.string.lobby_chip_taken_out),
                    tr(R.string.lobby_vol_removed_title, crewShown(crew.name)),
                    spot.endReason.ifBlank { tr(R.string.lobby_vol_nights_paid) },
                )
            else ->
                Triple(
                    tr(R.string.lobby_vol_left_chip),
                    tr(R.string.lobby_vol_left_title, crewShown(crew.name)),
                    tr(R.string.lobby_vol_nights_paid),
                )
        }
    Column {
        CrewHero(
            chip = chip,
            tone = if (spot.state == "out" || spot.state == "removed") Tone.BAD else Tone.QUIET,
            icon = if (spot.state == "left") Lucide.LogOut else Lucide.UserX,
            headline = headline,
            line = line,
            extra = {
                VolunteerStats(
                    listOf(
                        "${spot.nightsPaid}" to trn(R.plurals.lobby_vol_stat_nights_done, spot.nightsPaid),
                        trn(R.plurals.common_tix, spot.tixEarned) to tr(R.string.lobby_vol_stat_earned_kept),
                    ),
                    Modifier.padding(top = 12.dp),
                )
                Spacer(Modifier.height(14.dp))
                Primary(tr(R.string.lobby_vol_find_another), Modifier.fillMaxWidth(), mark = rememberVectorPainter(Lucide.HandHeart)) {
                    actions.onFindCrew()
                }
            },
        )
        IconLine(
            Lucide.Info,
            Tt.colors.text4,
            AnnotatedString(
                if (spot.state == "out") {
                    tr(R.string.lobby_vol_one_miss, crewShown(crew.name))
                } else {
                    tr(R.string.lobby_vol_not_again, crewShown(crew.name))
                },
            ),
            TextStyles.DialogNote,
            Tt.colors.text4,
            Modifier.padding(top = 10.dp),
        )
    }
}

/** The run tab's foot for a crew the reader volunteers in, where a member's app would be. */
@Composable
internal fun CrewTileVolunteer(
    crew: Crew,
    trailing: (@Composable () -> Unit)? = null,
) {
    val spot = crew.volunteer ?: return
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(Lucide.HandHeart, 28.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            if (spot.ended) {
                tr(R.string.lobby_vol_tile_ended)
            } else {
                trn(R.plurals.lobby_vol_tile_paid, CrewRules.VOLUNTEER_NIGHT_TIX)
            },
            if (trailing != null) Modifier.weight(1f) else Modifier,
            style = TextStyles.PageLine,
            color = Tt.colors.text2,
            maxLines = 2,
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
