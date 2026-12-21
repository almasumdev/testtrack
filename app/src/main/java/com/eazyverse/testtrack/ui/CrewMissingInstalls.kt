package com.eazyverse.testtrack.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
 * The crew's apps this account still needs that are not on this phone.
 *
 * A lobby lists every app to install already, so there the count sits on that list's heading and
 * the ones still needed come first. It counts a copy from somewhere other than Google Play too.
 *
 * A run has one card right under the hero, each app by name with Install, so a missed install is
 * never hidden behind the night's own line (at risk, or all opened). A copy from elsewhere is not
 * in it: that app's tile, the hero and the Run tab's updates already say it.
 *
 * Both read the phone afresh on every redraw, so the warning goes by itself once the installs land.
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

/** The lobby's list to install: [missing] first, then the rest, each in the crew's own order. */
internal fun missingFirst(
    install: List<CrewSeat>,
    missing: List<CrewSeat>,
): List<CrewSeat> = missing + (install - missing.toSet())

/**
 * The heading over a lobby's list to install: how many are still [missing] in the warn ink at the
 * far end, or under the words where the two do not fit on one line. Plain once nothing is missing.
 */
@Composable
internal fun InstallHeading(
    missing: Int,
    /** Some of them are on the phone, but not from Google Play, so it can't say they aren't installed. */
    sideloaded: Boolean,
    count: Int? = null,
) {
    val warn = Tone.WARN.ink()
    FlowRow(
        Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 20.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        SectionHeading(
            stringResource(R.string.crew_install_these),
            // As wide as its words, so the status can stand beside it.
            Modifier.width(IntrinsicSize.Max).padding(end = 8.dp),
            count = count,
            bottom = 0.dp,
        )
        if (missing > 0) {
            IconLine(
                Lucide.TriangleAlert,
                warn,
                AnnotatedString(
                    stringResource(if (sideloaded) R.string.crew_install_from_play else R.string.crew_not_installed, missing),
                ),
                MissingHead,
                warn,
            )
        }
    }
}

/**
 * The warning card: "N apps aren't on your phone yet", then each app with its icon, name and
 * Install. Over [FOLDED] apps the rest fold behind Show all. Draws nothing when [seats] is empty.
 *
 * With [locking] apps holding Open all, one line says what to do. Tapping an app's icon or name
 * opens its sheet ([onApp]), where a member reports one that won't install.
 */
@Composable
internal fun MissingInstallsCard(
    seats: List<CrewSeat>,
    onInstall: (CrewSeat) -> Unit,
    modifier: Modifier = Modifier,
    locking: Int = 0,
    /** Without Report, as for a volunteer the server does not let report, the line does not offer it. */
    canReport: Boolean = true,
    onApp: (CrewSeat) -> Unit = {},
) {
    if (seats.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val folds = seats.size > FOLDED
    val shown = if (folds && !open) seats.take(FOLDED) else seats
    val warn = Tone.WARN.ink()
    val install = stringResource(R.string.crew_install)
    // Show all's 48dp touch area brings its own room under the words, so the card adds none there.
    val padding = if (folds) PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp) else CrewUpdatePadding
    CrewCard(modifier.animateContentSize(), padding = padding) {
        IconLine(
            Lucide.TriangleAlert,
            warn,
            AnnotatedString(pluralStringResource(R.plurals.crew_missing_installs, seats.size, seats.size)),
            MissingHead,
            warn,
            Modifier.semantics { heading() },
            iconSize = 15.dp,
        )
        if (locking > 0) {
            val words = if (canReport) R.plurals.crew_open_all_locked else R.plurals.crew_open_all_locked_volunteer
            Text(
                pluralStringResource(words, locking),
                Modifier.padding(top = 4.dp),
                style = TextStyles.PageLine,
                color = Tt.colors.text2,
            )
        }
        Spacer(Modifier.height(6.dp))
        Column {
            shown.forEach { seat -> MissingRow(seat, install, onApp = { onApp(seat) }) { onInstall(seat) } }
        }
        if (folds) {
            InlineAction(
                if (open) stringResource(R.string.crew_show_fewer) else stringResource(R.string.crew_show_all, seats.size),
                // Pulled back by the button's own 8dp, so its words line up with the icons above.
                Modifier.offset(x = (-8).dp),
                trailing = if (open) Lucide.ChevronUp else Lucide.ChevronDown,
            ) { open = !open }
        }
    }
}

/** One missing app: its icon and name, which open its sheet, and Install at the end. */
@Composable
private fun MissingRow(
    seat: CrewSeat,
    label: String,
    onApp: () -> Unit,
    onInstall: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onApp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppMark(seat.packageName, seat.appName, seat.icon, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            // The app's own name is data, so it may cut: one line keeps the row as tall as its icon.
            Text(
                seat.appName,
                style = MissingName,
                color = Tt.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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

@Preview(name = "Lobby heading", widthDp = 360)
@Preview(name = "Lobby heading, font 2", widthDp = 360, fontScale = 2f)
@Composable
private fun InstallHeadingPreview() {
    TestTrackTheme(darkTheme = false) {
        Column {
            InstallHeading(2, sideloaded = false)
            InstallHeading(2, sideloaded = true, count = 13)
        }
    }
}

@Preview(name = "Five missing, dark", widthDp = 360)
@Composable
private fun MissingInstallsDarkPreview() {
    TestTrackTheme(darkTheme = true) {
        MissingInstallsCard(previewSeats, {}, Modifier.padding(Gutter))
    }
}
