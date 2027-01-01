package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Ticket
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.OpenSetup
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.StripList
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
import java.time.Instant

/*
 * The Open tab's second offer, under the crew taking seats: running crews with volunteer spots, after
 * the ones the reader volunteers in already.
 * No app needed; a volunteer opens a crew's apps every night and is paid for each whole night.
 */

/** What the Open tab's volunteer list needs: the list (null while it loads) and its taps. */
class VolunteerSection(
    val spots: List<VolunteerSpot>? = null,
    /** The last read failed. */
    val failed: Boolean = false,
    /** A read is on its way. */
    val loading: Boolean = false,
    /** The list is read with a session: with none and no list, the section stays away. */
    val signedOut: Boolean = false,
    val onRetry: () -> Unit = {},
    val onVolunteer: (VolunteerSpot) -> Unit = {},
    /** A crew the reader volunteers in already: its page. */
    val onOpen: (VolunteerSpot) -> Unit = {},
    /** The spot the reader is setting up, and what its own page knows of it once that has answered. */
    val setup: OpenSetup? = null,
    val setupView: SetupView? = null,
    val onContinue: (String) -> Unit = {},
    /** Every crew is closed to the reader until then. */
    val waitUntil: Instant? = null,
) {
    /** The crews the reader volunteers in already, first under the heading. */
    val joined: List<VolunteerSpot> get() = spots.orEmpty().filter { it.state == SpotState.VOLUNTEERING }

    /** The crews after them. The one being set up is in neither: it stands over the crew taking seats. */
    val offered: List<VolunteerSpot>? get() = spots?.filter { it.state == SpotState.OPEN || it.state == SpotState.WAIT }

    /** Whether the heading and what is under it are on the tab at all. */
    val listed: Boolean
        get() =
            when {
                spots == null -> !signedOut
                // With nothing but a setup, "No free spots" would seem to mean that one.
                else -> setup == null || joined.isNotEmpty() || offered.orEmpty().isNotEmpty()
            }

    /** What a tap on [spot] does, for somebody who was sent here for it. Nothing while it only waits. */
    fun open(spot: VolunteerSpot) {
        when {
            setup != null && setup.crewId == spot.crewId -> onContinue(setup.id)
            spot.state == SpotState.VOLUNTEERING -> onOpen(spot)
            spot.state == SpotState.OPEN && canTake -> onVolunteer(spot)
        }
    }

    /** Volunteer can be tapped at all: one setup at a time, and none during a wait. */
    val canTake: Boolean get() = setup == null && waitUntil == null
}

/** Where each crew's row starts in the list of them, in px, for what scrolls to one: see [volunteerSpots]. */
internal class SpotPlaces {
    private val tops = HashMap<String, Float>()

    fun top(crewId: String): Float = tops[crewId] ?: 0f

    fun row(crewId: String): Modifier = Modifier.onPlaced { tops[crewId] = it.positionInParent().y }
}

/**
 * The heading, then a row for each crew: the reader's own first, then the ones to act on, or one card
 * when there is neither. The line under the heading is about the offers, so it stays away without any.
 */
internal fun LazyListScope.volunteerSpots(
    section: VolunteerSection,
    places: SpotPlaces,
) {
    if (!section.listed) return
    val spots = section.offered
    val joined = section.joined
    val onlyJoined = joined.isNotEmpty() && spots?.isEmpty() == true
    val open = spots.orEmpty().count { it.state == SpotState.OPEN }
    item(key = "volunteer-head") {
        Column {
            // The list's 8dp gap and these 12 make the usual 20 above a heading.
            CrewHeading(tr(R.string.lobby_vol_heading), if (open > 0 && section.canTake) "$open" else null, top = 12.dp)
            if (onlyJoined) return@Column
            val strong = SpanStyle(fontWeight = FontWeight.Bold, color = Tt.colors.text)
            val (note, icon) =
                when {
                    section.setup != null ->
                        AnnotatedString(tr(R.string.vset_one_at_a_time, crewShown(section.setup.crewName))) to Lucide.Hourglass
                    section.waitUntil != null ->
                        styled(R.string.vset_wait_all_note, shortDate(section.waitUntil), b = strong) to
                            Lucide.Clock
                    else ->
                        styled(
                            R.string.lobby_vol_no_app_needed,
                            trn(R.plurals.common_tix, CrewRules.VOLUNTEER_NIGHT_TIX),
                            b = strong,
                        ) to Lucide.Ticket
                }
            TintedNote(note, Modifier.padding(horizontal = Gutter).padding(top = 4.dp, bottom = 2.dp), icon, lines = Int.MAX_VALUE)
        }
    }
    item(key = "volunteer-spots") {
        LoadSwap(spots == null && !section.failed) { waiting ->
            Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    waiting -> repeat(2) { VolunteerSpotRowLoading(knownStrip(StripList.VOLUNTEER, it, CrewRules.NIGHTLY)) }
                    spots == null -> SpotsFailed(section.loading, section.onRetry)
                    spots.isEmpty() && joined.isEmpty() -> NoSpotsCard()
                    else ->
                        (joined + spots).forEach { spot ->
                            key(spot.crewId) {
                                Box(places.row(spot.crewId)) {
                                    VolunteerSpotRow(spot, section.onVolunteer, section.onOpen, section.canTake)
                                }
                            }
                        }
                }
            }
        }
    }
}

/** One running crew, open to the reader or theirs already: its name and night, its apps' icons, then the way in. */
@Composable
internal fun VolunteerSpotRow(
    spot: VolunteerSpot,
    onVolunteer: (VolunteerSpot) -> Unit,
    onOpen: (VolunteerSpot) -> Unit,
    /** False while no crew can be taken, such as during a setup: the row says what it has, with no button. */
    canTake: Boolean = true,
) {
    val mine = spot.state == SpotState.VOLUNTEERING
    val take = canTake && spot.state == SpotState.OPEN
    // At big text the pill goes under the line, or it leaves no room for what the spot pays.
    val largeText = LocalDensity.current.fontScale > 1.3f
    val volunteer: @Composable (Modifier) -> Unit = {
        RowPill(tr(R.string.lobby_vol_button), PillKind.SOFT, modifier = it, leading = Lucide.HandHeart) { onVolunteer(spot) }
    }
    CrewCard(
        padding = PaddingValues(16.dp),
        onClick = if (mine) ({ onOpen(spot) }) else null,
    ) {
        CrewTileHeading(crewShown(spot.name), spot.nightLine)
        if (spot.icons.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SpotIcons(spot.icons)
        }
        Spacer(Modifier.height(12.dp))
        if (spot.state == SpotState.WAIT) {
            val at = spot.openAt?.let { opensWhen(it, hour24 = phoneHour24()) }
            if (at != null) StatusChip(tr(R.string.vset_opens_at, at), Tone.QUIET, Lucide.Clock)
            return@CrewCard
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val spotsFree = trn(R.plurals.lobby_vol_spots, spot.free)
            StatusChip(
                if (mine) tr(R.string.lobby_vol_you_here) else spotsFree,
                Tone.OK,
                if (mine) Lucide.Check else Lucide.Users,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (mine) "" else trn(R.plurals.lobby_vol_up_to, spot.tix),
                // The note sits at the right end; a gap keeps it off the Volunteer pill or arrow.
                Modifier.weight(1f).padding(end = if (mine || take) 8.dp else 0.dp),
                style = TextStyles.NoteLine,
                color = Tt.colors.text3,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (mine) {
                Icon(Lucide.ChevronRight.mirrored(), null, Modifier.size(18.dp), tint = Tt.colors.text4)
            } else if (take && !largeText) {
                volunteer(Modifier)
            }
        }
        if (take && largeText) volunteer(Modifier.align(Alignment.End))
    }
}

/** The crew's apps by their Play icons alone, in the grid every crew tile uses. */
@Composable
internal fun SpotIcons(
    icons: List<String>,
    most: Dp? = AppIconSize.Strip,
) {
    CrewAppIconStrip(icons.size, trn(R.plurals.common_apps, icons.size), most) { side ->
        icons.forEachIndexed { i, icon ->
            key(i) {
                AppMark("", "", icon, size = side)
            }
        }
    }
}

/** Nothing to act on: the small robot state in a card, in the place of the spot rows. */
@Composable
private fun NoSpotsCard() {
    CrewCard(padding = PaddingValues(16.dp)) {
        RobotState(
            Prop.Kite,
            tr(R.string.lobby_vol_no_spots),
            stringResource(R.string.volunteer_none_body),
            fill = false,
            compact = true,
            // The card's 16dp plus this 8dp is the same space above the robot as under the line.
            pad = PaddingValues(vertical = 8.dp),
        )
    }
}

/** The list did not load and there is none from before: a row like the crew page's, with another try. */
@Composable
private fun SpotsFailed(
    /** It is being read again. */
    busy: Boolean,
    onRetry: () -> Unit,
) {
    // At big text the words take the row and the pill goes under them, so neither is cut.
    val largeText = LocalDensity.current.fontScale > 1.3f
    val retry: @Composable (Modifier) -> Unit = {
        RowPill(stringResource(R.string.volunteer_retry), PillKind.SOFT, busy, it, onClick = onRetry)
    }
    CrewCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Lucide.CloudOff, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.volunteer_load_failed), style = TextStyles.SettingTitle, color = Tt.colors.text)
                Text(stringResource(R.string.volunteer_load_failed_body), style = TextStyles.RowLine, color = Tt.colors.text3)
            }
            if (!largeText) {
                Spacer(Modifier.width(8.dp))
                retry(Modifier)
            }
        }
        if (largeText) retry(Modifier.padding(start = 48.dp, top = 8.dp))
    }
}

@Composable
internal fun VolunteerSpotRowLoading(apps: Int) {
    CrewCard(padding = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Skeleton(width = 78.dp, height = 21.5.dp)
            Skeleton(width = 70.dp, height = 17.dp)
        }
        Spacer(Modifier.height(14.dp))
        CrewAppIconStripLoading(apps)
        Spacer(Modifier.height(12.dp))
        // As tall as the real row, which is the pill's touch area.
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Skeleton(width = 64.dp, height = 24.dp, corner = 12.dp)
            Spacer(Modifier.width(8.dp))
            Skeleton(height = 14.dp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Skeleton(width = 104.dp, height = 34.dp, corner = 17.dp)
        }
    }
}
