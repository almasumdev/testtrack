package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CHECKS_PAUSED
import com.eazyverse.testtrack.domain.MOVE_NOT_VISIBLE
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.AppAction
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.CrewAddViewModel
import com.eazyverse.testtrack.viewmodel.needsGroupMove
import com.eazyverse.testtrack.viewmodel.takeSeat

/**
 * Taking a seat, on one page with everything open: the app picked in [CrewSeatSheet], the testers
 * group, the seat's details, and at the very end the two Play Console boxes right above the one
 * filled button, which scrolls with the page. The button waits for the group, both boxes and the details.
 *
 * Everything the screen holds across a rotation or a trip to Play Console or the browser is saved:
 * the server's refusals here, the two boxes in My apps' model (which also keeps them on the phone),
 * the name and sign-in in this page's own model. The crew itself is not chosen; the
 * server puts the app into whichever is nearest to starting, and the crew's own model takes the seat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CrewSeatScreen(
    crews: CrewViewModel,
    apps: AppsViewModel,
    appId: String,
    onBack: () -> Unit,
    /** The seat is taken: leave for the Crew tab. */
    onDone: () -> Unit,
    onOpenCircle: () -> Unit,
    /** A crew's own page, for the crew an app already waits in. */
    onOpenCrew: (String) -> Unit,
    vm: CrewAddViewModel = viewModel(),
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val loading = apps.loading || apps.reading
    val app = apps.byId(appId)

    // Why Play could not see the app at the seat, and the server's own words for unticked boxes. An
    // app still on an older group gets this page's own line: the server's sends people to My apps,
    // and the check is right here.
    var notVisible by rememberSaveable { mutableStateOf<String?>(null) }
    var boxesMessage by rememberSaveable { mutableStateOf<String?>(null) }
    // The server's words when a check from here met paused Play checks: nothing was asked, so they
    // stand in for the last check's own line.
    var paused by rememberSaveable { mutableStateOf<String?>(null) }
    // The other refusals that have a place in the details: short of tix, and another app already waiting.
    var shortTix by rememberSaveable { mutableStateOf(false) }
    var waitingName by rememberSaveable { mutableStateOf<String?>(null) }
    var waitingId by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        // A refusal or a failure from an earlier try belongs to that try, but not to a rotation.
        if (fresh) {
            fresh = false
            crews.clearSeatError()
            apps.clearActionError()
        }
        apps.attach(context)
    }
    DisposableEffect(Unit) {
        onDispose { if (!activity.isChangingConfigurations) crews.clearSeatError() }
    }
    // After the process was recreated My apps starts empty: read it, rather than call the app gone.
    LaunchedEffect(appId) { if (apps.byId(appId) == null) apps.load(context) }
    // An app deleted while the screen is open leaves nothing to take a seat with.
    LaunchedEffect(app == null, loading, apps.offline) {
        if (app == null && !loading && !apps.offline) onBack()
    }
    LaunchedEffect(app?.id) { app?.let(vm::start) }

    val boxes = app?.let(apps::boxes) ?: SeatBoxes()
    // A refused seat scrolls to the part it is about.
    val groupSpot = remember { BringIntoViewRequester() }
    val detailsSpot = remember { BringIntoViewRequester() }
    val boxesSpot = remember { BringIntoViewRequester() }
    val nameSpot = remember { BringIntoViewRequester() }
    // Goes up each time the hint asks for the name, which puts the cursor in it.
    var nameAsk by remember { mutableIntStateOf(0) }
    var jump by remember { mutableStateOf<SeatSpot?>(null) }
    LaunchedEffect(jump) {
        when (jump) {
            SeatSpot.GROUP -> groupSpot.bringIntoView()
            SeatSpot.DETAILS -> detailsSpot.bringIntoView()
            SeatSpot.NAME -> {
                nameSpot.bringIntoView()
                nameAsk++
            }
            SeatSpot.BOXES -> boxesSpot.bringIntoView()
            null -> Unit
        }
        jump = null
    }
    // Verified, but for an older group than the crew's: still to be added to the new one.
    val behind = app?.needsGroupMove == true
    val groupOpen = app != null && (!app.verified || behind || notVisible != null)
    val facts = app?.let { apps.facts[it.id] }
    val failedAt = app?.let { apps.failedChecks[it.id] }
    // The newer of what the server kept and what this run was told.
    val newestFailed = failedAt != null && (facts?.checkedAt == null || failedAt >= facts.checkedAt)
    val checkedAt = if (newestFailed) failedAt else facts?.checkedAt
    val checkedOk = if (newestFailed) false else facts?.checkedOk
    val checkFailed = notVisible != null || behind || checkedOk == false
    val waiting = waitingName?.let { SeatWaiting(it, waitingId) }
    val details =
        app?.let {
            SeatDetailsState(
                app = it,
                crewName = crews.open?.name,
                busy = crews.seating,
                groupReady = !groupOpen,
                groupFailed = checkFailed,
                seating = crews.seating,
                boxesReady = boxes.both,
                held = appealWaitingIn(crews.crews),
                refusal =
                    crews.seatError.takeIf {
                        notVisible == null && boxesMessage == null && !shortTix && waiting == null
                    },
                paused = crews.seatErrorKey == CHECKS_PAUSED,
                shortTix = shortTix,
                waiting = waiting,
                onOpenCrew = onOpenCrew,
            )
        }

    Scaffold(
        containerColor = Color.Transparent,
        // The navigation route already applies safeDrawingPadding: the bar and the keyboard are cleared.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PageBar(tr(R.string.seat_page_title), onBack) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // The skeleton stands outside the scroll, so it knows the page's height and fills all of it.
            // Offline stands outside the scroll too, so its CenteredState centres it in the space left.
            if (app == null && !loading && apps.offline) {
                RobotOffline(tr(R.string.seat_page_app_failed), onRetry = { apps.load(context) }, Modifier.weight(1f).fillMaxWidth())
                return@Column
            }
            if (app == null || details == null) {
                SeatPageSkeleton(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = Gutter)
                        .padding(top = 8.dp),
                )
                return@Column
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Gutter),
            ) {
                Spacer(Modifier.height(8.dp))
                SeatAppHead(
                    app,
                    name = vm.name,
                    onRename = vm::rename,
                    focusAsk = nameAsk,
                    modifier = Modifier.bringIntoViewRequester(nameSpot),
                )
                Spacer(Modifier.height(24.dp))
                // Once Play shows the app to the group, the group is a tile row at the top of the details.
                if (groupOpen) {
                    Column(Modifier.fillMaxWidth().bringIntoViewRequester(groupSpot)) {
                        CrewSeatGroup(
                            SeatGroupState(
                                // An older check was about the older group, so it does not speak for this one.
                                checkLine =
                                    paused ?: if (behind && notVisible == null) {
                                        tr(R.string.seat_group_move_first)
                                    } else {
                                        lastCheckLine(checkedAt, checkedOk, System.currentTimeMillis(), notVisible)
                                    },
                                checkFailed = checkFailed || paused != null,
                                checking = apps.acting == app.id && apps.actingOn == AppAction.VERIFY,
                                error = apps.actionError.takeIf { failedAt == null && paused == null },
                            ),
                            onVerify = {
                                if (apps.acting == null) {
                                    paused = null
                                    apps.verify(
                                        context,
                                        app.id,
                                        onRefused = {
                                            when (it.key) {
                                                // It takes the line from the older refusal.
                                                MOVE_NOT_VISIBLE -> notVisible = tr(R.string.seat_group_move)
                                                CHECKS_PAUSED -> paused = it.message
                                                // Any other no to a move stands here too, in the server's words.
                                                else -> if (behind && !it.isAuth) notVisible = it.message
                                            }
                                        },
                                    ) { notVisible = null }
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
                Column(Modifier.fillMaxWidth().bringIntoViewRequester(detailsSpot)) {
                    CrewSeatDetails(
                        details,
                        crews = crews,
                        vm = vm,
                        onOpenCircle = onOpenCircle,
                        groupDone = !groupOpen,
                    )
                }
                Spacer(Modifier.height(32.dp))
                Column(Modifier.fillMaxWidth().bringIntoViewRequester(boxesSpot)) {
                    CrewSeatConfirm(
                        boxes = boxes,
                        boxesMessage = boxesMessage,
                        onBoxes = {
                            boxesMessage = null
                            apps.setBoxes(context, app, it)
                        },
                    )
                }
                val take = {
                    shortTix = false
                    paused = null
                    waitingName = null
                    waitingId = null
                    crews.takeSeat(
                        context,
                        app.pkg,
                        vm.name.trim(),
                        vm.notes.trim(),
                        appId = app.id,
                        // A refused seat goes to what it is about, in the server's own words.
                        onRefused = { error ->
                            // The pause shows in the details, so an older refusal gives up its place.
                            if (error.key == CHECKS_PAUSED) notVisible = null
                            when (if (error.key == MOVE_NOT_VISIBLE) "not_visible" else error.code) {
                                "not_visible" -> {
                                    notVisible = if (error.key == MOVE_NOT_VISIBLE) tr(R.string.seat_group_move) else error.message
                                    jump = SeatSpot.GROUP
                                }
                                "boxes_unticked" -> {
                                    boxesMessage = error.message
                                    apps.clearBoxes(context, app)
                                    jump = SeatSpot.BOXES
                                }
                                "short_tix" -> shortTix = true
                                "already_waiting" -> {
                                    waitingName = error.details["crew_name"].orEmpty()
                                    waitingId = error.details["crew_id"]
                                }
                            }
                        },
                        onDone = onDone,
                    )
                }
                // The last part of the page: the hint 16 under the boxes (the 48dp rows add 13 under the
                // last box, so about 31 show), then the button.
                Spacer(Modifier.height(16.dp))
                CrewSeatSubmit(details, vm, onSpot = { jump = it }, onTake = take)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
