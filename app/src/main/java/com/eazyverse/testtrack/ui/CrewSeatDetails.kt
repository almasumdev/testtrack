package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.CrewAddViewModel
import com.eazyverse.testtrack.viewmodel.needsGroupMove

/*
 * The seat page's details: the testers group once it is done, the crew, how they get past a sign-in,
 * what the seat costs, and the notes that can hold the button. They scroll with the page; the one filled button that takes
 * the seat is [CrewSeatSubmit], the page's last part.
 */

/** What the details and the button read from the seat screen, so the screen owns every launcher and callback. */
internal class SeatDetailsState(
    val app: AppEntry,
    /** The crew a seat goes into; null when none is filling and this seat starts one. */
    val crewName: String?,
    val busy: Boolean,
    /** Play shows the app to the testers group: the seat can't be submitted before. */
    val groupReady: Boolean,
    /** Play was asked and said no, or a seat was refused for it: the hint says so instead of asking for a check. */
    val groupFailed: Boolean = false,
    /** The seat was sent and Play is being asked the way the crew will see it. */
    val seating: Boolean = false,
    /** Both Play Console boxes are ticked: the seat can't be submitted before. */
    val boxesReady: Boolean,
    /** An appeal is waiting on the team, so no new seat anywhere: the app and crew it is about. */
    val held: Pair<String, String>?,
    /** The server's refusal, for the ones that are not about the group or the boxes. */
    val refusal: String?,
    /** That refusal is only paused Play checks, which is nobody's fault: said in amber. */
    val paused: Boolean = false,
    /** The server said tix are short, even if the balance on this phone did not. */
    val shortTix: Boolean = false,
    /** Another app of theirs already waits in a crew that has not started. */
    val waiting: SeatWaiting? = null,
    val onOpenCrew: (String) -> Unit = {},
)

/** The crew an app already waits in, and its id when the server gave one, for the link to it. */
internal class SeatWaiting(
    val crewName: String,
    val crewId: String?,
)

@Composable
internal fun CrewSeatDetails(
    state: SeatDetailsState,
    crews: CrewViewModel,
    vm: CrewAddViewModel,
    onOpenCircle: () -> Unit,
    /** Play shows the app to the testers group: the group's part is gone and its tile row leads the details. */
    groupDone: Boolean,
) {
    val short = vm.short || state.shortTix
    SectionHeading(
        tr(R.string.seat_details_heading),
        bottom = 8.dp,
        oneLine = true,
        status = if (short) HeadingStatus.warn(shortHeadline(vm.tix)) else null,
    )
    if (groupDone) {
        SeatGroupDoneRow()
        Spacer(Modifier.height(16.dp))
    }
    CrewOpenHeader(crews.open)
    Spacer(Modifier.height(16.dp))
    SignInFields(
        needed = vm.needsSignIn,
        onNeeded = vm::chooseSignIn,
        username = vm.username,
        onUsername = vm::typeUsername,
        password = vm.password,
        onPassword = vm::typePassword,
        also = vm.also,
        onAlso = vm::typeAlso,
    )
    Spacer(Modifier.height(16.dp))
    SeatPrice(vm.tix, short, nextSize(crews.open), askingIn(crews.crews), onOpenCircle)
    // Every notice goes under the rules, 16dp apart.
    // Each icon is the first glyph of its line, so a wrap runs back to the left edge.
    state.refusal?.let {
        Spacer(Modifier.height(16.dp))
        val tone = if (state.paused) Tt.colors.warn else Tt.colors.bad
        val icon = if (state.paused) Lucide.TriangleAlert else Lucide.CircleAlert
        val title = tr(if (state.paused) R.string.apps_play_paused_title else R.string.seat_details_refused)
        Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            IconLine(icon, tone, AnnotatedString(title), TitleLine, tone, iconSize = 16.dp)
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = tone)
        }
    }
    state.waiting?.let { waiting ->
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth()) {
            IconLine(
                Lucide.TriangleAlert,
                Tt.colors.warn,
                AnnotatedString(
                    if (waiting.crewName.isBlank()) {
                        tr(R.string.seat_waits_in_a_crew)
                    } else {
                        tr(R.string.seat_waits_in, crewShown(waiting.crewName))
                    },
                ),
                TitleLine,
                Tt.colors.text,
                iconSize = 16.dp,
            )
            Text(
                tr(R.string.seat_details_wait_next),
                style = MaterialTheme.typography.bodySmall,
                color = Tt.colors.text2,
            )
            waiting.crewId?.let { id ->
                Text(
                    tr(R.string.seat_details_open_crew),
                    Modifier.clickable { state.onOpenCrew(id) }.padding(top = 6.dp, end = 12.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Tt.colors.accentInk,
                )
            }
        }
    }
    // While an appeal waits, no new seat anywhere: the answer decides which way they go.
    state.held?.let { (appName, crewName) ->
        Spacer(Modifier.height(16.dp))
        IconLine(
            Lucide.TriangleAlert,
            Status.short,
            AnnotatedString(tr(R.string.seat_details_held, appName, crewShown(crewName))),
            MaterialTheme.typography.bodySmall,
            Tt.colors.text,
            iconSize = 16.dp,
        )
    }
}

private val GroupDoneLine = TextStyles.DeveloperStyle

/** The testers group once Play shows the app to it: one quiet tile row at the top of the details. */
@Composable
private fun SeatGroupDoneRow() {
    val t = Tt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(t.okBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Lucide.CircleCheck, null, Modifier.size(20.dp), tint = t.ok)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tr(R.string.seat_details_group_added),
                style = AppTileName,
                color = t.text,
                maxLines = labelLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                tr(R.string.seat_details_group_seen),
                style = GroupDoneLine,
                color = t.text3,
                maxLines = labelLines(1),
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The details heading's status when tix are short: how many, once the balance is known. */
private val TitleLine
    @Composable get() = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)

private fun shortHeadline(tix: Int?): String =
    if (tix != null && tix < CrewRules.SEAT_COST) {
        trn(R.plurals.seat_details_short, CrewRules.SEAT_COST - tix)
    } else {
        tr(R.string.seat_details_not_enough)
    }

/** The button that takes the seat, with the hint above it. The page's last part. */
@Composable
internal fun CrewSeatSubmit(
    state: SeatDetailsState,
    vm: CrewAddViewModel,
    onSpot: (SeatSpot) -> Unit,
    onTake: () -> Unit,
) {
    // What is still missing from the page, the first thing first. Tapping it goes there.
    val hint =
        seatHint(
            groupReady = state.groupReady,
            groupFailed = state.groupFailed,
            name = vm.name,
            signInNeeded = vm.needsSignIn,
            user = vm.username,
            pass = vm.password,
            also = vm.also,
            tix = vm.tix,
            shortServer = state.shortTix,
            held = state.held != null,
            boxesReady = state.boxesReady,
            busy = state.seating,
            cost = CrewRules.SEAT_COST,
            behind = state.app.needsGroupMove,
        )
    SeatHintRow(hint, onSpot)
    Spacer(Modifier.height(8.dp))
    Primary(
        state.crewName?.let { tr(R.string.seat_take_seat_in, crewShown(it)) } ?: tr(R.string.seat_take_seat),
        busy = state.busy,
        enabled =
            state.groupReady &&
                state.boxesReady &&
                vm.name.isNotBlank() &&
                vm.signInReady &&
                !vm.short &&
                !state.shortTix &&
                state.held == null,
        onClick = onTake,
    )
}

/**
 * What the seat costs and what there is to pay it from, said before the button rather than as a
 * refusal after it, then the rules in three short lines, ending on what it asks of the nights: every
 * crew somebody is in is all its other apps, every night. Short of tix puts Circle one tap away at the row's end.
 */
@Composable
private fun SeatPrice(
    tix: Int?,
    short: Boolean,
    /** The size of the crew this seat goes into. */
    size: Int,
    /** The runs already asking for a night. */
    runs: List<Crew>,
    onOpenCircle: () -> Unit,
) {
    val t = Tt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(Lucide.Coins, 40.dp, glyph = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                trn(R.plurals.seat_price_title, CrewRules.SEAT_COST),
                style = AppTileName,
                color = t.text,
                maxLines = labelLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            val line =
                when {
                    tix != null && tix < CrewRules.SEAT_COST ->
                        tr(R.string.seat_price_have_short, trn(R.plurals.common_tix, tix), CrewRules.SEAT_COST - tix)
                    short -> tr(R.string.seat_not_enough_for_seat)
                    tix != null -> trn(R.plurals.seat_price_have, tix)
                    else -> null
                }
            if (line != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    line,
                    style = if (short) PriceLineBold else PriceLine,
                    color = if (short) t.warn else t.text3,
                    maxLines = labelLines(1),
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (short) {
            Spacer(Modifier.width(8.dp))
            RowPill(tr(R.string.seat_price_open_circle), PillKind.SOFT, onClick = onOpenCircle)
        }
    }
    val offer = rememberVolunteerOffer()
    if (short && offer != null) {
        Spacer(Modifier.height(12.dp))
        VolunteerRow(offer)
    }
    Spacer(Modifier.height(16.dp))
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold, color = t.text)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RuleLine(styledN(R.plurals.seat_price_back, CrewRules.SEAT_COST, b = bold))
        // Only numbers go in, so the bold marks inside the two counts are safe to read.
        RuleLine(
            styledSaid(
                tr(
                    R.string.seat_price_open_others,
                    trn(R.plurals.seat_price_other_apps, size - 1),
                    trn(R.plurals.seat_price_days, CrewRules.RUN_DAYS),
                ),
                bold,
            ),
        )
        // Alone, this seat's apps are the line above; with a run going the two add up.
        if (runs.isNotEmpty()) {
            val nightly = trn(R.plurals.seat_price_nightly, runs.sumOf { it.others } + size - 1)
            RuleLine(styledSaid(trn(R.plurals.seat_price_with_runs, runs.size, nightly), bold))
        }
    }
}
