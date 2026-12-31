package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Ticket
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.StripList
import com.eazyverse.testtrack.viewmodel.VolunteerSpot

/*
 * The Open tab's second offer, under the crew taking seats: running crews with volunteer spots.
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
)

/** The heading, its one line, then a row for each crew to act on, or one card when there is none. */
internal fun LazyListScope.volunteerSpots(section: VolunteerSection) {
    val spots = section.spots
    if (section.signedOut && spots == null) return
    val open = spots.orEmpty().count { it.state == SpotState.OPEN }
    item(key = "volunteer-head") {
        Column {
            // The list's 8dp gap and these 12 make the usual 20 above a heading.
            CrewHeading(tr(R.string.lobby_vol_heading), if (open > 0) "$open" else null, top = 12.dp)
            val strong = SpanStyle(fontWeight = FontWeight.Bold, color = Tt.colors.text)
            TintedNote(
                styled(
                    R.string.lobby_vol_no_app_needed,
                    trn(R.plurals.common_tix, CrewRules.VOLUNTEER_NIGHT_TIX),
                    b = strong,
                ),
                Modifier.padding(horizontal = Gutter).padding(top = 4.dp, bottom = 2.dp),
                Lucide.Ticket,
            )
        }
    }
    item(key = "volunteer-spots") {
        LoadSwap(spots == null && !section.failed) { waiting ->
            Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    waiting -> repeat(2) { VolunteerSpotRowLoading(knownStrip(StripList.VOLUNTEER, it, CrewRules.NIGHTLY)) }
                    spots == null -> SpotsFailed(section.loading, section.onRetry)
                    spots.isEmpty() -> NoSpotsCard()
                    else -> spots.forEach { spot -> key(spot.crewId) { VolunteerSpotRow(spot, section.onVolunteer, section.onOpen) } }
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
) {
    val mine = spot.state == SpotState.VOLUNTEERING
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
                Modifier.weight(1f).padding(end = 8.dp),
                style = TextStyles.NoteLine,
                color = Tt.colors.text3,
                textAlign = TextAlign.End,
                maxLines = labelLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            if (mine) {
                Icon(Lucide.ChevronRight.mirrored(), null, Modifier.size(18.dp), tint = Tt.colors.text4)
            } else {
                RowPill(tr(R.string.lobby_vol_button), PillKind.SOFT, leading = Lucide.HandHeart) { onVolunteer(spot) }
            }
        }
    }
}

/** The crew's apps by their Play icons alone, in the strip every crew tile uses. */
@Composable
internal fun SpotIcons(icons: List<String>) {
    CrewAppIconStrip(icons.size, trn(R.plurals.common_apps, icons.size)) { side ->
        icons.forEachIndexed { i, icon ->
            key(i) {
                if (icon.isBlank()) {
                    Box(Modifier.size(side).clip(RoundedCornerShape(side * 0.3f)).background(Tt.colors.tile))
                } else {
                    AppMark("", "", icon, size = side)
                }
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
private fun VolunteerSpotRowLoading(apps: Int) {
    CrewCard(padding = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Skeleton(width = 78.dp, height = 23.dp)
            Skeleton(width = 70.dp, height = 17.dp)
        }
        Spacer(Modifier.height(14.dp))
        CrewRunAppIconsLoading(apps)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Skeleton(width = 64.dp, height = 24.dp, corner = 12.dp)
            Spacer(Modifier.width(8.dp))
            Skeleton(height = 14.dp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Skeleton(width = 104.dp, height = 34.dp, corner = 17.dp)
        }
    }
}
