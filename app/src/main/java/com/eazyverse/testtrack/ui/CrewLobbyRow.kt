package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * A crew's places first, the reader's app last. Opening the card still opens its crew; the
 * chat mark opens its chat. Without [showApp] the app line is left out and the chat mark moves up
 * into the heading.
 */
@Composable
internal fun CrewLobbyRow(
    crew: Crew,
    onChat: () -> Unit = {},
    showApp: Boolean = true,
    onOpen: () -> Unit,
) {
    val mine = crew.mine
    CrewCard(padding = PaddingValues(16.dp), onClick = onOpen) {
        CrewTileHeading(
            crewShown(crew.name),
            if (crew.out) tr(R.string.lobby_chip_sent_back) else tr(R.string.lobby_row_count_in, crew.filled, crew.size),
            if (crew.out) Tone.BAD else null,
            trailing = headingChat(crew, showApp, onChat),
        )
        if (!crew.out) {
            Spacer(Modifier.height(14.dp))
            CrewLobbyAppIcons(crew)
        }
        Spacer(Modifier.height(if (crew.out) 14.dp else 12.dp))
        LobbyStanding(crew)
        if (showApp && crew.volunteer != null) {
            CrewTileVolunteer(crew) { CrewChatTileButton(crew, onChat) }
        } else if (showApp) {
            CrewTileApp(mine) { CrewChatTileButton(crew, onChat) }
        }
    }
}

@Composable
private fun LobbyStanding(crew: Crew) {
    val mine = crew.mine
    val checking = mine?.state == SeatState.CHECKING
    val reported = (mine?.reports ?: 0) > 0
    val headline =
        when {
            crew.out ->
                if (mine?.state == SeatState.REMOVED) tr(R.string.lobby_row_taken_out) else tr(R.string.lobby_row_needs_fix)
            checking -> tr(R.string.lobby_row_checking)
            reported -> trn(R.plurals.lobby_reports, mine?.reports ?: 1)
            !crew.filling ->
                if (crew.startsIn < 60_000L) {
                    tr(R.string.lobby_row_starts_any_moment)
                } else {
                    tr(R.string.lobby_starts_in, untilStart(crew.startsIn))
                }
            else -> tr(R.string.lobby_row_seat_held)
        }
    val detail =
        when {
            crew.out -> mine?.let(::lobbyRefund).orEmpty()
            checking -> tr(R.string.lobby_row_votes, mine.yes, mine.no)
            reported -> trn(R.plurals.lobby_row_check_reports, mine?.reports ?: 1)
            !crew.filling ->
                if (crew.firstNight > 1) tr(R.string.lobby_row_your_day, crew.firstNight) else tr(R.string.lobby_row_at_midnight)
            else -> trn(R.plurals.lobby_row_more_to_start, (crew.size - crew.filled).coerceAtLeast(0))
        }
    val tone =
        when {
            crew.out -> Tone.BAD
            checking || reported -> Tone.WARN
            else -> null
        }
    Row(Modifier.fillMaxWidth()) {
        Text(headline, Modifier.weight(1f).alignByBaseline(), style = TextStyles.RowValue, color = tone?.ink() ?: Tt.colors.text)
        Spacer(Modifier.width(12.dp))
        Text(
            detail,
            Modifier.alignByBaseline(),
            style = TextStyles.SmallNote,
            color = Tt.colors.text3,
            textAlign = TextAlign.End,
        )
    }
}

/** Older servers omit ledger amounts; do not invent a refund while its result is unknown. */
private fun lobbyRefund(seat: CrewSeat): String =
    when {
        seat.refunded > 0 -> trn(R.plurals.lobby_row_tix_returned, seat.refunded)
        seat.charged == 0 -> tr(R.string.lobby_row_no_tix_charged)
        seat.refunded == 0 -> tr(R.string.lobby_row_no_tix_returned)
        else -> tr(R.string.lobby_row_see_refund)
    }

/** [places] is how many the strip will hold, as far as it is known. */
@Composable
internal fun CrewLobbyRowLoading(places: Int = CrewRules.SEATS) {
    CrewCard(padding = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Skeleton(width = 78.dp, height = 23.dp)
            Skeleton(width = 62.dp, height = 17.dp)
        }
        Spacer(Modifier.height(14.dp))
        CrewAppIconStrip(places) { side ->
            repeat(places) { Skeleton(width = side, height = side, corner = appIconCorner(side)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Skeleton(height = 20.dp, modifier = Modifier.weight(1f))
            Skeleton(height = 17.dp, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Skeleton(width = 28.dp, height = 28.dp, corner = 8.dp)
            Spacer(Modifier.width(8.dp))
            Skeleton(width = 130.dp, height = 18.dp)
        }
    }
}
