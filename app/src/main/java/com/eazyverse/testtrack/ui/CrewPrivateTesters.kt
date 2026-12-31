package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserPlus
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.firstWord
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.viewmodel.AppAction
import com.eazyverse.testtrack.viewmodel.AppNights
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.PrivateResults
import com.eazyverse.testtrack.viewmodel.PrivateState
import com.eazyverse.testtrack.viewmodel.PrivateTester
import com.eazyverse.testtrack.viewmodel.PrivateTestsViewModel
import com.eazyverse.testtrack.viewmodel.ResultsFault

/*
 * The owner's private testers for one app in a running crew: people asked by email, who open the
 * app when they like. Only the owner sees them. Their nights in the crew's grid, without Google's
 * count, then a tile each, with the way to take somebody off.
 */

/** The way in, on the crew page under the owner's testers card. */
@Composable
internal fun PrivateTestersRow(
    line: String,
    onClick: () -> Unit,
) {
    Box(Modifier.padding(top = 8.dp)) { AskRow(tr(R.string.lobby_private_testers), line, onClick, icon = Lucide.Lock) }
}

/** The page's wiring: the crew from the Crew tab's model, the list from the private testers' one. */
@Composable
fun PrivateTestersScreen(
    crews: CrewViewModel,
    privates: PrivateTestsViewModel,
    /** My apps, for an app that has to move to our new testers group before anybody can be asked. */
    apps: AppsViewModel,
    seatId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val crew = crews.crews.firstOrNull { c -> c.seats.any { it.id == seatId && it.mine } }
    val seat = crew?.seats?.firstOrNull { it.id == seatId }
    // Read on arrival, and again whenever the crews reload, which a private.changed event does.
    LaunchedEffect(seatId, crews.reloading) { if (!crews.reloading) privates.loadResults(seatId) }
    CrewLifecycle(crews)
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<PrivateTester?>(null) }
    val appName = seat?.appName ?: privates.results[seatId]?.appName.orEmpty()
    PrivateTestersBody(
        appName = appName,
        crewName = crewShown(crew?.name.orEmpty()),
        today = crew?.day ?: 0,
        daysLeft = crew?.let { it.runDays - it.day } ?: 0,
        results = privates.results[seatId],
        fault = privates.faults[seatId],
        canAdd = crew?.phase == CrewPhase.RUN && seat?.state == SeatState.CONFIRMED,
        onBack = onBack,
        onRetry = { privates.loadResults(seatId) },
        onAdd = { adding = true },
        onRemove = { removing = it },
    )
    if (adding && crew != null && seat != null) {
        val app = apps.apps.firstOrNull { it.pkg == seat.packageName }
        LaunchedEffect(Unit) {
            apps.clearActionError()
            if (app == null && !apps.reading) apps.load(context)
        }
        PrivateAddSheet(
            appName = seat.appName,
            packageName = seat.packageName,
            icon = seat.icon,
            crewName = crewShown(crew.name),
            busy = privates.inviting,
            refusal = privates.refusal,
            onSend = { email, close -> privates.invite(seatId, email, close) },
            onDismiss = {
                adding = false
                privates.clearRefusal()
            },
            moveCard =
                app?.let {
                    {
                        GroupMoveCard(
                            busy = apps.acting == it.id && apps.actingOn == AppAction.VERIFY,
                            failure = apps.verifyFailure(),
                        ) { apps.verify(context, it.id, onDone = privates::clearRefusal) }
                    }
                },
        )
    }
    removing?.let { tester ->
        val asked = tester.state == PrivateState.INVITED
        val first = firstWord(tester.name, tester.nameKey)
        Ask(
            title =
                if (asked) {
                    tr(R.string.lobby_private_cancel_invite_title, tester.name)
                } else {
                    tr(R.string.lobby_private_remove_title, tester.name)
                },
            body =
                if (asked) {
                    tr(R.string.lobby_private_ask_again)
                } else {
                    tr(R.string.lobby_private_remove_body, first, appName)
                },
            confirm = if (asked) tr(R.string.lobby_private_cancel_invite) else tr(R.string.common_remove),
            dismiss = tr(R.string.lobby_private_keep),
            destructive = true,
            onConfirm = {
                removing = null
                privates.remove(tester)
            },
            onDismiss = { removing = null },
        )
    }
}

/** The page drawn from plain values, in every state it has. */
@Composable
fun PrivateTestersBody(
    appName: String,
    crewName: String,
    today: Int,
    daysLeft: Int,
    results: PrivateResults?,
    fault: ResultsFault?,
    canAdd: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (PrivateTester) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        PageBar(
            tr(R.string.lobby_private_testers),
            onBack,
            subtitle =
                listOf(appName, crewName)
                    .filter { it.isNotBlank() }
                    .reduceOrNull { said, next -> tr(R.string.common_list_sep, said, next) },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // The list's own shape: the line over it is known already, so it is drawn as it is.
            val loading: @Composable () -> Unit = {
                TestersLoading(
                    gridRows = 3,
                    tiles = 4,
                    lead = { if (crewName.isNotBlank()) PrivateNote(crewName, daysLeft) else PrivateNoteSkeleton() },
                    days = true,
                    note = privateGridNote,
                )
            }
            LoadSwap(DebugLooks.holdLoading || (results == null && fault == null), Modifier.fillMaxSize()) { waiting ->
                when {
                    waiting -> loading()
                    results == null && fault != null ->
                        if (fault.offline) {
                            RobotOffline(tr(R.string.lobby_private_load_failed), onRetry = onRetry)
                        } else {
                            RobotState(
                                Prop.Notes,
                                tr(R.string.lobby_private_load_failed),
                                fault.message,
                                action = tr(R.string.common_try_again),
                                onAction = onRetry,
                                failed = true,
                            )
                        }
                    results == null -> loading()
                    results.shown.isEmpty() ->
                        RobotState(
                            Prop.Letter,
                            tr(R.string.lobby_private_none_title),
                            tr(R.string.lobby_private_none_body, appName),
                        )
                    else -> PrivateTestersList(results, crewName, today, daysLeft, onRemove)
                }
            }
            FootFade(Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.fillMaxWidth().snackFloor().padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 6.dp + dockRoom())) {
            Primary(
                tr(R.string.lobby_private_add_tester),
                Modifier.fillMaxWidth(),
                enabled = canAdd && results != null,
                mark = rememberVectorPainter(Lucide.UserPlus),
                onClick = onAdd,
            )
        }
    }
}

@Composable
private fun PrivateTestersList(
    results: PrivateResults,
    crewName: String,
    today: Int,
    daysLeft: Int,
    onRemove: (PrivateTester) -> Unit,
) {
    val tiles = remember(results) { privateOrder(results.shown) }
    val testers = remember(tiles, results.runDays) { tiles.associate { it.id to privateTesterOf(it, results.runDays) } }
    // Only those who said yes have nights to draw.
    val rows = tiles.mapNotNull { testers[it.id]?.takeIf { row -> row.squares.isNotEmpty() } }
    var profile by remember { mutableStateOf<CrewTester?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)) {
        item { PrivateNote(crewName, daysLeft, Modifier.padding(horizontal = Gutter)) }
        if (rows.isNotEmpty()) {
            item {
                Box(Modifier.padding(horizontal = Gutter)) {
                    val (chip, tone) = privateChipOf(results.shown)
                    TrackingGrid(
                        AppNights(results.appName, results.runDays, emptyList()),
                        rows,
                        today = if (today in 1..results.runDays) today else 0,
                        onFace = { profile = it },
                        chip = { StatusChip(chip, tone) },
                        showCounts = false,
                        note = privateGridNote,
                    )
                }
            }
        }
        item { CrewHeading(tr(R.string.lobby_private_testers_heading), "${tiles.size}") }
        itemsIndexed(tiles, key = { _, it -> it.id }) { index, tester ->
            Box(Modifier.padding(horizontal = Gutter).padding(bottom = if (index < tiles.size - 1) 8.dp else 0.dp)) {
                TesterTile(
                    testers.getValue(tester.id),
                    onFace = { profile = testers.getValue(tester.id) },
                    dayLabel = privateNightsLabel(tester),
                    onRemove = if (tester.state.open) ({ onRemove(tester) }) else null,
                )
            }
        }
    }
    profile?.let { CrewMemberProfile(it) { profile = null } }
}

/** The quiet line over the list: who sees it, and when testing ends. */
@Composable
private fun PrivateNote(
    crewName: String,
    daysLeft: Int,
    modifier: Modifier = Modifier,
) {
    val note = tr(R.string.common_join_sentences, tr(R.string.lobby_private_only_you), privateEndsLine(crewName, daysLeft))
    QuietNote(note, modifier.padding(bottom = 12.dp))
}

/** The quiet line before the crew is known: a bar where the words go, one line high and centred. */
@Composable
private fun PrivateNoteSkeleton() {
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(16.dp), contentAlignment = Alignment.Center) {
        Skeleton(height = 11.dp, modifier = Modifier.fillMaxWidth(0.7f))
    }
}

private val privateGridNote: String get() = tr(R.string.lobby_private_grid_note)
