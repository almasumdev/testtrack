package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Ticket
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.FirstNight
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.VolunteerSetupViewModel
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
import com.eazyverse.testtrack.viewmodel.VolunteerViewModel
import mkit.ui.LocalSheetClose
import java.time.Instant

/*
 * Taking a volunteer spot: what it asks every night, what it pays, and the one hard rule, said
 * before the button rather than discovered after a missed night.
 */

private val LineStyle = TextStyles.DialogBody

/** The sheet for one crew. [onJoin] is handed a way to close the sheet once the spot is the reader's. */
@Composable
internal fun VolunteerJoinSheet(
    spot: VolunteerSpot,
    busy: Boolean,
    onJoin: (close: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    /** The spot can't be had: the sheet slides away by itself. */
    leaving: Boolean = false,
    now: Instant = Instant.now(),
) {
    val t = Tt.colors
    val apps = spot.icons.size
    PickerSheet(
        title = tr(R.string.lobby_join_title, crewShown(spot.name)),
        onDismiss = onDismiss,
        subtitle = tr(R.string.lobby_join_subtitle, spot.nightLine, trn(R.plurals.common_apps, apps)),
        leading = { IconTile(Lucide.HandHeart, 36.dp, corner = 12.dp) },
        footer = { close ->
            Primary(tr(R.string.lobby_vol_button), busy = busy, mark = rememberVectorPainter(Lucide.HandHeart)) {
                onJoin { close(onDismiss) }
            }
        },
    ) {
        SheetLeaves(leaving)
        Column(Modifier.fillMaxWidth()) {
            if (apps > 0) {
                // A line ends where the button under it does.
                SpotIcons(spot.icons, most = null)
                Spacer(Modifier.height(14.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SheetLine(Lucide.Moon, styledN(R.plurals.lobby_join_open_all, apps, b = strongInk()))
                SheetLine(
                    Lucide.Ticket,
                    styledN(
                        R.plurals.lobby_join_pay,
                        CrewRules.VOLUNTEER_NIGHT_TIX,
                        CrewRules.VOLUNTEER_NIGHT_TIX,
                        trn(R.plurals.lobby_join_most, spot.tix),
                        b = strongInk(),
                    ),
                )
                SheetLine(Lucide.TriangleAlert, styled(R.string.lobby_join_miss, b = strongInk().copy(color = t.warn)), t.warn)
                SheetLine(Lucide.MessageCircle, AnnotatedString(tr(R.string.lobby_join_chat)))
                SheetLine(Lucide.LogOut.mirrored(), AnnotatedString(tr(R.string.lobby_join_leave)))
            }
            TintBox(Modifier.padding(top = 12.dp)) {
                IconLine(
                    Lucide.Clock,
                    t.accentInk,
                    firstNightLine(spot, now),
                    TextStyles.PageLine,
                    t.text2,
                    Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * The first night of somebody who joins on the spot: tonight by a server with the first-day rule,
 * which also says when it is optional, and from midnight by one from before it.
 */
@Composable
private fun firstNightLine(
    spot: VolunteerSpot,
    now: Instant,
): AnnotatedString =
    when (spot.first(now)) {
        FirstNight.Counts, is FirstNight.CountsUntil -> styled(R.string.vset_first_tonight, b = strongInk())
        FirstNight.Optional ->
            strong(R.string.vset_tonight_pays, trn(R.plurals.common_tix, CrewRules.VOLUNTEER_NIGHT_TIX)) +
                AnnotatedString(" ") + AnnotatedString(tr(R.string.vset_miss_tomorrow))
        FirstNight.Tomorrow, null -> strong(R.string.lobby_join_first_night, spot.firstNight)
    }

/** Inside a sheet: slides it away as soon as [leaving] is true, as a tap outside would. */
@Composable
internal fun SheetLeaves(leaving: Boolean) {
    val close = LocalSheetClose.current
    LaunchedEffect(leaving) { if (leaving) close {} }
}

/** One line of a sheet's deal: its icon inline and its sentence, the icon in [ink] for a warning. */
@Composable
internal fun SheetLine(
    icon: ImageVector,
    said: AnnotatedString,
    ink: Color? = null,
) {
    val t = Tt.colors
    IconLine(
        icon,
        ink ?: t.accentInk,
        said,
        LineStyle,
        t.text2,
        iconSize = 15.dp,
    )
}

/**
 * The join sheet, wherever the volunteer list is: open for the crew picked on it. A spot taken
 * reloads the crews, then opens the new one's page, so it is never shown before it is there.
 */
@Composable
internal fun VolunteerJoinHost(
    crews: CrewViewModel,
    volunteers: VolunteerViewModel,
    setups: VolunteerSetupViewModel,
    onOpenCrew: (String) -> Unit,
    /** The page of a setup that has just started, or of the one already open. */
    onOpenSetup: (String) -> Unit,
) {
    val context = LocalContext.current
    val spot = volunteers.picked
    // The reason comes up once the sheet it answers has slid away, never over it.
    setups.refusal?.takeIf { spot == null }?.let {
        CantStartSheet(
            it,
            onOpenSetup,
            // They are on the list already: it is read again, without the crew that can't be had.
            onOtherCrews = volunteers::load,
            onDismiss = setups::closeRefusal,
        )
    }
    if (spot == null) return
    if (spot.bySetup) {
        val membership = rememberMembership()
        // A list read while the start is on its way has the spot as being set up already: the answer closes the sheet.
        val starting = setups.starting == spot.crewId
        VolunteerDealSheet(
            spot,
            needsGroup = spot.testerGroups.any { !membership.isOn(it) },
            busy = setups.starting != null,
            onStart = { close ->
                setups.start(context, spot.crewId, spot.name) { id ->
                    close { onOpenSetup(id) }
                    volunteers.load()
                }
            },
            onDismiss = { volunteers.pick(null) },
            leaving = setups.refusal != null || (volunteers.pickGone && !starting),
        )
        return
    }
    VolunteerJoinSheet(
        spot,
        busy = volunteers.joining,
        onJoin = { close ->
            volunteers.join(context, spot) { crewId ->
                close()
                crews.load(context) { onOpenCrew(crewId) }
            }
        },
        onDismiss = { volunteers.pick(null) },
        leaving = volunteers.pickGone,
    )
}
