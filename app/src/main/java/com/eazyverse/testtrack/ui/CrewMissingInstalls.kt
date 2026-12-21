package com.eazyverse.testtrack.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The crew's apps this account still needs that are not on this phone, each by name with Install.
 * The lobby counts a copy from somewhere other than Google Play too. A run does not: that app's
 * tile, the hero and the Run tab's updates already say it.
 *
 * One card for the lobby and the run, right under the hero, so a missed install is never hidden
 * behind the night's own line (at risk, or all opened). Rows read the phone afresh on every
 * redraw, so the card goes by itself once the installs land.
 */

/** How many apps show before Show all. */
private const val FOLDED = 3

/** The warning's words: 13 on 18, semibold, in the warn ink. */
private val MissingHead = TextStyles.PageLine.copy(fontWeight = FontWeight.SemiBold)

/** An app's name in the card: 13 on 18, so one line never stands taller than its 36dp icon. */
private val MissingName = TextStyles.PageLine.copy(fontWeight = FontWeight.Medium)

/**
 * Which of a lobby's seats still need installing here: others' confirmed apps, not reported, that
 * are not on this phone or are known to come from somewhere other than Google Play.
 */
internal fun lobbyMissing(
    seats: List<CrewSeat>,
    isInstalled: (String) -> Boolean,
    sideloaded: (String) -> Boolean = { false },
): List<CrewSeat> =
    seats.filter {
        !it.mine &&
            it.state == SeatState.CONFIRMED &&
            !it.reported &&
            it.packageName.isNotBlank() &&
            (!isInstalled(it.packageName) || sideloaded(it.packageName))
    }

/** Which of tonight's owed apps are not on this phone, as their seats; the reader's own never counts. */
internal fun runMissing(
    crew: Crew,
    owed: List<CrewApp>,
    isInstalled: (String) -> Boolean,
): List<CrewSeat> =
    owed
        .filter { !it.own && it.packageName.isNotBlank() && !isInstalled(it.packageName) }
        .mapNotNull { app -> crew.seats.firstOrNull { it.id == app.id && !it.mine } }

/**
 * The warning card: "N apps aren't on your phone yet", then each app with its icon, name and
 * Install. Over [FOLDED] apps the rest fold behind Show all. Draws nothing when [seats] is empty.
 */
@Composable
internal fun MissingInstallsCard(
    seats: List<CrewSeat>,
    onInstall: (CrewSeat) -> Unit,
    modifier: Modifier = Modifier,
    /** Some of them are on the phone, but not from Google Play, so the heading can't say they aren't there. */
    sideloaded: Boolean = false,
) {
    if (seats.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val folds = seats.size > FOLDED
    val shown = if (folds && !open) seats.take(FOLDED) else seats
    val warn = Tone.WARN.ink()
    val install = stringResource(R.string.crew_install)
    CrewCard(modifier.animateContentSize(), padding = CrewUpdatePadding) {
        IconLine(
            Lucide.TriangleAlert,
            warn,
            AnnotatedString(
                pluralStringResource(
                    if (sideloaded) R.plurals.crew_missing_play_installs else R.plurals.crew_missing_installs,
                    seats.size,
                    seats.size,
                ),
            ),
            MissingHead,
            warn,
            Modifier.semantics { heading() },
            iconSize = 15.dp,
        )
        Spacer(Modifier.height(6.dp))
        Column {
            shown.forEach { seat -> MissingRow(seat, install) { onInstall(seat) } }
        }
        if (folds) {
            InlineAction(
                if (open) stringResource(R.string.crew_show_fewer) else stringResource(R.string.crew_show_all, seats.size),
                Modifier.padding(top = 2.dp),
                trailing = if (open) Lucide.ChevronUp else Lucide.ChevronDown,
            ) { open = !open }
        }
    }
}

/** One missing app: its icon, its name on one line, and Install at the end. The pill is the tap. */
@Composable
private fun MissingRow(
    seat: CrewSeat,
    label: String,
    onInstall: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppMark(seat.packageName, seat.appName, seat.icon, size = 36.dp)
        Spacer(Modifier.width(10.dp))
        // The app's own name is data, so it may cut: one line keeps the row as tall as its icon.
        Text(
            seat.appName,
            Modifier.weight(1f),
            style = MissingName,
            color = Tt.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        RowPill(label, PillKind.SOFT, onClick = onInstall)
    }
}

// ------------------------------------------------------------------ previews

private val previewSeats =
    listOf("Pocket Budget", "Morning Pages", "Trail Notes", "Quiet Timer", "Word Ladder").mapIndexed { i, name ->
        CrewSeat(id = "s$i", appName = name, owner = "Owner $i", packageName = "com.example.app$i")
    }

@Preview(name = "Two missing, 360dp", widthDp = 360)
@Composable
private fun MissingInstallsPreview() {
    TestTrackTheme(darkTheme = false) {
        MissingInstallsCard(previewSeats.take(2), {}, Modifier.padding(Gutter))
    }
}

@Preview(name = "Five missing, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun MissingInstallsLargePreview() {
    TestTrackTheme(darkTheme = false) {
        MissingInstallsCard(previewSeats, {}, Modifier.padding(Gutter))
    }
}

@Preview(name = "Five missing, dark", widthDp = 360)
@Composable
private fun MissingInstallsDarkPreview() {
    TestTrackTheme(darkTheme = true) {
        MissingInstallsCard(previewSeats, {}, Modifier.padding(Gutter))
    }
}
