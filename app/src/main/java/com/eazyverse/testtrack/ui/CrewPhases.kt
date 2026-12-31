package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import java.time.Instant

/** The space under the bar, the same 8dp as every other page with a back bar. */
private val ListTop = 8.dp

private fun LazyListScope.block(content: @Composable () -> Unit) = item { Box(Modifier.padding(horizontal = Gutter)) { content() } }

private fun <T> LazyListScope.rows(
    key: String,
    list: List<T>,
    id: (T) -> String,
    row: @Composable (T) -> Unit,
) = itemsIndexed(list, key = { _, it -> "$key-${id(it)}" }) { index, it ->
    Box(Modifier.animateItem().padding(horizontal = Gutter).padding(bottom = if (index < list.size - 1) 8.dp else 0.dp)) {
        row(it)
    }
}

/** A crew's page, laid out the same way in every phase: hero, your app, then its lists. */
@Composable
private fun CrewList(
    crew: Crew,
    actions: CrewActions,
    content: LazyListScope.(onSheet: (RowSheet) -> Unit) -> Unit,
) {
    var sheet by remember { mutableStateOf<RowSheet?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = ListTop, bottom = Gutter + dockRoom())) {
        content { sheet = it }
    }
    sheet?.withSignInOf(crew)?.let {
        CrewRowSheet(it, crew.name, actions, canReport = crew.canReport, volunteer = crew.volunteer != null) { sheet = null }
    }
}

/**
 * Your app is in and the crew has not started: still filling, or full and waiting for midnight.
 * Or it was sent back, which is the whole page until it is put in again.
 */
@Composable
fun CrewLobbyPhase(
    crew: Crew,
    actions: CrewActions,
) {
    val mine = crew.mine
    // A volunteer joins a run already going: only the apps still in it are theirs to install.
    val others =
        crew.seats.filter {
            !it.mine && it.state != SeatState.REJECTED && (crew.volunteer == null || it.state == SeatState.CONFIRMED)
        }
    val asked = if (crew.mayVote) others.filter { it.state == SeatState.CHECKING } else emptyList()
    val install = others - asked.toSet()
    // Read on every redraw, so the warning goes by itself once the installs land.
    val missing = lobbyMissing(install, actions.isInstalled, actions.sideloaded)

    CrewList(crew, actions) { onSheet ->
        // Sent back by members, or taken out by the team before the run: either way it is not
        // in this crew any more, and its owner is told why rather than shown a lobby.
        if (mine != null && (mine.state == SeatState.REJECTED || mine.state == SeatState.REMOVED)) {
            block { SentBack(crew, mine, actions) }
            item { CrewHeading(tr(R.string.lobby_heading_your_app)) }
            block {
                YourAppCard(mine, tr(R.string.lobby_chip_sent_back), Tone.BAD, tr(R.string.lobby_not_in_any_more, crewShown(crew.name)))
            }
            return@CrewList
        }
        block { LobbyHero(crew) }
        // Not in the first drawing: the way out before the first night, so a spot taken by mistake can be given back.
        if (crew.volunteer != null) {
            item { CrewHeading(tr(R.string.lobby_heading_your_part)) }
            block { VolunteerCard(crew, actions) }
        }
        if (mine != null) {
            item { CrewHeading(tr(R.string.lobby_heading_your_app)) }
            block { LobbyYourApp(crew, mine, actions) }
            signInCard(crew, mine, actions)
        }
        if (asked.isNotEmpty()) {
            item { CrewHeading(tr(R.string.lobby_heading_does_it_install), "${asked.size}") }
            item { AskedSteps() }
            rows("ask", asked, { it.id }) { seat -> AskedRow(seat, actions, onSheet) }
        }
        if (install.isNotEmpty()) {
            item {
                InstallHeading(
                    missing.size,
                    sideloaded = missing.any { actions.sideloaded(it.packageName) },
                    count = if (crew.volunteer != null) install.size else null,
                )
            }
            rows("in", missingFirst(install, missing), { it.id }) { seat -> InstallRow(seat, actions, onSheet) }
        }
    }
}

/** How many answers settle an app Play could not check, said the same way wherever it is said. */
private val decides: String get() = trn(R.plurals.lobby_decides, CrewRules.VOTES_TO_DECIDE)

/** What to do with an app Play could not check, as steps, over the rows that ask. */
@Composable
private fun AskedSteps() {
    Column(Modifier.padding(start = Gutter, end = Gutter, bottom = 10.dp)) {
        listOf(
            tr(R.string.lobby_asked_why),
            tr(R.string.lobby_asked_step_install),
            tr(R.string.lobby_asked_step_answer),
            tr(R.string.lobby_asked_step_wont),
            decides,
        ).forEach { line ->
            Text(line, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = Tt.colors.text4)
        }
    }
}

@Composable
private fun LobbyHero(crew: Crew) {
    val checking = (crew.taken - crew.filled).coerceAtLeast(0)
    if (crew.filling) {
        CrewHero(
            chip = tr(R.string.lobby_chip_filling, crew.filled, CrewRules.SEATS),
            tone = Tone.ACCENT,
            icon = Lucide.Users,
            headline = trn(R.plurals.lobby_more_and_starts, CrewRules.SEATS - crew.filled),
            line = tr(R.string.lobby_filling_line),
            meter = {
                SeatMeter(crew.filled, checking)
                MeterLabels(inLine(crew.filled, checking), trn(R.plurals.lobby_meter_seats, CrewRules.SEATS))
            },
        )
    } else if (crew.volunteer != null) {
        // A volunteer, waiting for their first night: the same late start, said in nights.
        val apps = crew.seats.count { it.state == SeatState.CONFIRMED }
        CrewHero(
            chip = tr(R.string.lobby_chip_volunteer_from, crew.firstNight),
            tone = Tone.ACCENT,
            icon = Lucide.HandHeart,
            headline = startsInLine(crew.startsIn),
            line = trn(R.plurals.lobby_volunteer_wait_line, apps),
            meter = {
                DayMeter(crew.firstNight - 1, done = true, from = crew.firstNight, total = crew.runDays)
                MeterLabels(
                    tr(R.string.lobby_you_join_night, crew.firstNight),
                    trn(R.plurals.lobby_nights_for_you, crew.ownNights),
                )
            },
        )
    } else if (crew.firstNight > 1) {
        // Put in by the team part-way through: this account's own run starts on a later day.
        CrewHero(
            chip = tr(R.string.lobby_chip_joining_day, crew.firstNight),
            tone = Tone.OK,
            icon = Lucide.Clock,
            headline = startsInLine(crew.startsIn),
            line = tr(R.string.lobby_joining_line, crew.firstNight),
            meter = {
                DayMeter(crew.firstNight - 1, done = true, from = crew.firstNight, total = crew.runDays)
                MeterLabels(
                    tr(R.string.lobby_you_join_day, crew.firstNight),
                    trn(R.plurals.lobby_days_for_you, crew.ownNights),
                )
            },
        )
    } else {
        CrewHero(
            chip = tr(R.string.lobby_chip_full, CrewRules.SEATS, CrewRules.SEATS),
            tone = Tone.OK,
            icon = Lucide.Clock,
            headline = startsInLine(crew.startsIn),
            line = trn(R.plurals.lobby_full_line, CrewRules.NIGHTLY),
            meter = {
                SeatMeter(crew.filled, checking)
                MeterLabels(tr(R.string.lobby_everyone_in), tr(R.string.lobby_day_one_midnight))
            },
        )
    }
}

/** "Starts in 9h 14m", and its own sentence when there is under a minute to go. */
private fun startsInLine(ms: Long): String =
    if (ms < 60_000L) tr(R.string.lobby_starts_in_any_moment) else tr(R.string.lobby_starts_in, untilStart(ms))

/** Under the seat meter: how many are in, and how many of the taken seats are still being checked. */
private fun inLine(
    filled: Int,
    checking: Int,
): String {
    val accepted = trn(R.plurals.lobby_meter_in, filled)
    if (checking <= 0) return accepted
    return tr(R.string.lobby_meter_in_and_checked, accepted, trn(R.plurals.lobby_meter_checked, checking))
}

@Composable
private fun LobbyYourApp(
    crew: Crew,
    mine: CrewSeat,
    actions: CrewActions,
) {
    val (chip, tone) =
        when {
            mine.state == SeatState.CHECKING -> tr(R.string.lobby_chip_checking) to Tone.WARN
            mine.reports > 0 -> "${mine.reports}" to Tone.WARN
            else -> tr(R.string.lobby_chip_in) to Tone.OK
        }
    val reported = mine.state != SeatState.CHECKING && mine.reports > 0
    val status =
        when {
            mine.state == SeatState.CHECKING -> tr(R.string.lobby_app_checking)
            mine.reports > 0 -> tr(R.string.lobby_app_reported)
            !crew.filling -> tr(R.string.lobby_app_shown_full)
            else -> tr(R.string.lobby_app_shown)
        }
    YourAppCard(
        mine,
        chip,
        tone,
        status,
        extra = {
            when {
                mine.state == SeatState.CHECKING -> Quotes(emptyList(), askedSoFar(mine))
                mine.reportList.isNotEmpty() -> SeatReports(mine, tr(R.string.lobby_one_more_report))
            }
        },
        action =
            if (crew.filling) {
                {
                    Spacer(Modifier.height(12.dp))
                    val leaving = actions.busySeat == mine.id
                    Secondary(
                        if (leaving) tr(R.string.lobby_taking_out) else tr(R.string.lobby_take_back_out),
                        Modifier.fillMaxWidth(),
                        destructive = true,
                        busy = leaving,
                    ) { actions.onLeave(mine) }
                    QuietNote(trn(R.plurals.lobby_tix_come_back, CrewRules.SEAT_COST), Modifier.padding(top = 10.dp))
                }
            } else {
                null
            },
        chipIcon = if (reported) Lucide.Flag else null,
        chipDescription = if (reported) trn(R.plurals.lobby_reports, mine.reports) else null,
        showSignIn = false,
    )
}

/** Under an app members are trying: the answers so far, how it is decided, and what its owner can do. */
private fun askedSoFar(mine: CrewSeat): String {
    val soFar = tr(R.string.lobby_votes_so_far, mine.yes, mine.no)
    val advice = tr(R.string.common_join_sentences, decides, tr(R.string.lobby_check_sign_in))
    return tr(R.string.common_join_sentences, soFar, advice)
}

/** Your app came back before the run: why, in the members' own words, and the way back in. */
@Composable
private fun SentBack(
    crew: Crew,
    mine: CrewSeat,
    actions: CrewActions,
) {
    val byTeam = mine.state == SeatState.REMOVED
    androidx.compose.foundation.layout.Column {
        CrewHero(
            chip = if (byTeam) tr(R.string.lobby_chip_taken_out) else tr(R.string.lobby_chip_sent_back),
            tone = Tone.BAD,
            icon = Lucide.Undo2.mirrored(),
            headline = if (byTeam) tr(R.string.lobby_team_took_app_out) else tr(R.string.lobby_your_app_came_back),
            line =
                mine.outReason.ifBlank {
                    if (byTeam) tr(R.string.lobby_it_is_not_in, crewShown(crew.name)) else tr(R.string.lobby_came_back_before_run)
                },
            extra = {
                SeatReports(mine, tr(R.string.lobby_members_wrote), Tone.BAD)
            },
            action = if (byTeam) tr(R.string.lobby_put_in_again) else tr(R.string.lobby_fix_then_put_in),
            onAction = actions.onTakeSeat,
        )
        QuietNote(
            seatRefundLine(mine, if (byTeam) "" else tr(R.string.lobby_fix_whats_wrong)),
            Modifier.padding(top = 10.dp),
        )
    }
}

/**
 * One crew's night. A row is a tap and the app opens; an app not on this phone offers Install
 * first. Above it, the night in one press, for the apps that are here.
 */
@Composable
fun CrewRunPhase(
    crew: Crew,
    actions: CrewActions,
) {
    val seatOf = { app: CrewApp -> crew.seats.firstOrNull { it.id == app.id } }
    val owed = crew.apps.filter { !it.done && !it.reported }
    // A row needs its seat; one the crew has no seat for (a list caught mid-change) is left out.
    val apps = crewRunAppEntries(crew, actions.isInstalled).filter { seatOf(it.app) != null }
    // What Open all opens: on this phone, and nothing the server is known to refuse.
    val here = openAllOf(owed, { actions.copyOf(it) }, actions.sendingPicture)
    val missing = owed.filter { !actions.isInstalled(it.packageName) }
    // The same apps as seats, for the warning card; the reader's own never counts.
    val notHere = runMissing(crew, owed, actions.isInstalled)
    val refused = owed.filter { refusedHere(it, actions.copyOf(it.packageName)) }
    val blockers = openAllBlockers(crew, { actions.copyOf(it) }, actions.sendingPicture).map { it.id }.toSet()

    CrewList(crew, actions) { onSheet ->
        if (crew.volunteer?.ended == true) {
            block { VolunteerEndedHero(crew, actions) }
            return@CrewList
        }
        if (crew.out) {
            block { OwnerOutCard(crew, actions) }
            return@CrewList
        }
        // Ahead in time zone: this account's last night is over while the others finish theirs.
        if (crew.nightsDone) {
            block { NightsDoneHero(crew) }
            if (crew.volunteer != null) {
                item { CrewHeading(tr(R.string.lobby_heading_your_part)) }
                block { VolunteerCard(crew, actions) }
            }
            crew.mine?.let { mine ->
                item { CrewHeading(tr(R.string.lobby_heading_your_app)) }
                block { TestersCard(crew, mine, actions) }
                signInCard(crew, mine, actions)
                privateRow(mine, actions)
                // The crew is still on its last night: Update can still go, but a down night cannot.
                block { OwnerToolsCard(mine, actions, canMarkDown = false) }
            }
            return@CrewList
        }
        block { RunHero(crew, owed, here, missing, refused, blockers.size, actions) }
        // Its own card, so at risk or the night's line never hides an app that isn't here.
        if (notHere.isNotEmpty()) {
            block {
                MissingInstallsCard(
                    // The ones holding Open all first.
                    notHere.sortedBy { it.id !in blockers },
                    actions.onInstall,
                    Modifier.padding(top = 8.dp),
                    locking = blockers.size,
                    canReport = crew.canReport,
                    onApp = { seat -> onSheet(RowSheet(seat, SheetKind.TONIGHT, crew.apps.firstOrNull { it.id == seat.id })) },
                )
            }
        }
        // Tonight's pictures missing or sending, and any older night's still on the phone.
        block { PicturesDueCard(crew.apps + crew.optional, actions) }
        crew.mine?.let { mine ->
            item { CrewHeading(tr(R.string.lobby_heading_your_app)) }
            block { TestersCard(crew, mine, actions) }
            signInCard(crew, mine, actions)
            privateRow(mine, actions)
            block { OwnerToolsCard(mine, actions) }
        }
        if (crew.volunteer != null) {
            item { CrewHeading(tr(R.string.lobby_heading_your_part)) }
            block { VolunteerCard(crew, actions) }
        }
        if (apps.isNotEmpty()) {
            item { CrewHeading(tr(R.string.lobby_heading_apps), "${apps.size}") }
            rows("app", apps, { it.app.id }) { entry ->
                CrewRunAppTile(
                    entry.app,
                    seatOf(entry.app) ?: return@rows,
                    actions,
                    onSheet,
                    entry.kind,
                    volunteer = crew.volunteer != null,
                    canReport = crew.canReport,
                )
            }
        }
    }
}

/** The owner's sign-in for testers, with the way to change it, under their app's card. */
private fun LazyListScope.signInCard(
    crew: Crew,
    mine: CrewSeat,
    actions: CrewActions,
) {
    if (canEditSignIn(crew, mine)) block { SeatSignInCard(mine.notes, Modifier.padding(top = 8.dp)) { actions.onEditSignIn(mine) } }
}

/** The way to the owner's private testers, under their testers card while the run goes. */
private fun LazyListScope.privateRow(
    mine: CrewSeat,
    actions: CrewActions,
) = actions.privateLine(mine)?.let { line -> block { PrivateTestersRow(line) { actions.onPrivateTesters(mine) } } }

/**
 * It is over, and this is what it was: what came of the run and what it still asks, the reader's
 * app, their nights and the other apps. Once the details are cleared, the result and the apps stay.
 */
@Composable
fun CrewRecordPhase(
    crew: Crew,
    record: CrewRecord?,
    failed: Boolean,
    busy: RecordBusy?,
    onRetry: () -> Unit,
    onAnswer: (Boolean) -> Unit,
    onClaim: () -> Unit,
    onMembers: () -> Unit,
    /** Opens another crew's page, for an app moved there; null hides the way there. */
    onOpenCrew: ((String) -> Unit)? = null,
    /** Whether an app is on this phone, read fresh enough to redraw when it changes. */
    installed: (String) -> Boolean = { false },
    /** This crew's Uninstall all run, if one has started. */
    run: UninstallRunState? = null,
    uninstall: UninstallActions = UninstallActions(),
    now: Instant = Instant.now(),
) {
    if (record == null) {
        if (failed) RobotOffline(tr(R.string.lobby_record_load_failed), onRetry = onRetry) else RecordPageLoading()
        return
    }
    val pruned = record.pruned || crew.pruned
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = ListTop, bottom = Gutter + dockRoom())) {
        block { RecordHero(record, crew.detailsUntil, pruned, busy, onAnswer, onClaim, onOpenCrew, now) }
        if (!record.ran()) return@LazyColumn
        item { CrewHeading(tr(R.string.lobby_heading_your_app)) }
        block { YourAppRow(record, if (pruned) null else onMembers) }
        if (record.nights.isNotEmpty() || nightCountsOf(record).isNotEmpty()) {
            item { CrewHeading(tr(R.string.lobby_heading_your_nights)) }
            block { NightsCard(record, showStrip = !pruned) }
        }
        // The apps are kept with the record when the details are cleared, so this stays after it.
        if (record.crewApps.isNotEmpty()) {
            item { CrewHeading(tr(R.string.lobby_heading_apps), "${record.crewApps.size}") }
            block {
                UninstallAllSection(
                    apps = record.crewApps,
                    crewName = record.crewName,
                    opens = uninstallOpensLine(record, now),
                    installed = installed,
                    run = run?.takeIf { it.crewId == crew.id },
                    actions = uninstall,
                )
            }
        }
        if (pruned) block { ClearedNote(clearedOn(crew.detailsUntil), keptDays(record.endedAt, crew.detailsUntil)) }
    }
}

/** What came back for a seat that left before its run, as the server says it was paid. */
internal fun seatRefundLine(
    seat: CrewSeat,
    /** A whole sentence to say next, or nothing. */
    after: String = "",
): String {
    val refund =
        when {
            seat.refunded > 0 -> trn(R.plurals.lobby_tix_are_back, seat.refunded)
            seat.charged == 0 -> tr(R.string.lobby_placed_free)
            seat.charged > 0 -> trn(R.plurals.lobby_tix_on_way_back, seat.charged)
            // An older server that does not say: the usual price, as before.
            else -> trn(R.plurals.lobby_tix_are_back, CrewRules.SEAT_COST)
        }
    return if (after.isEmpty()) refund else tr(R.string.common_join_sentences, refund, after)
}

/** What a seat out of a running crew came to: refunded only before its run began. */
internal fun seatOutLine(seat: CrewSeat): String =
    when {
        seat.refunded > 0 -> trn(R.plurals.lobby_its_tix_refunded, seat.refunded)
        seat.charged == 0 -> tr(R.string.lobby_placed_free)
        else -> tr(R.string.lobby_seats_kept)
    }
