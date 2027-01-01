package com.eazyverse.testtrack.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.viewmodel.LiveReload
import com.eazyverse.testtrack.viewmodel.VolunteerSetupViewModel
import com.eazyverse.testtrack.viewmodel.VolunteerViewModel
import com.eazyverse.testtrack.viewmodel.phoneCopy
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/** How long the page waits before it looks again by itself, a little longer each time. */
private val LookAgain = listOf(8_000L, 15_000L, 30_000L)

/**
 * A volunteer spot being set up, on its own page: the clock, the testers group and every app of the
 * crew, with one button for whatever is next. Once everything is in the server confirms them, and
 * the page says so; if it ends any other way, it says how and what to do next.
 *
 * It asks for nothing twice. The phone is looked at when the page opens, when TestTrack is back in
 * front, when an app lands and after the testers group's sheet, and a wait looks again by itself.
 */
@Composable
fun VolunteerSetupPage(
    vm: VolunteerSetupViewModel,
    id: String,
    crews: CrewViewModel,
    volunteers: VolunteerViewModel,
    onBack: () -> Unit,
    /** The crew they are in now, in place of this page. */
    onOpenCrew: (String) -> Unit,
    /** The setup started again, in place of this page. */
    onOpenSetup: (String) -> Unit,
) {
    val context = LocalContext.current
    val membership = rememberMembership()
    LaunchedEffect(id) { vm.open(context, id) }
    val setup = vm.setup?.takeIf { it.id == id }
    SetupWatch(vm, id)
    // Uninstall all is a run of one crew, so its watcher is made again once the crew is known.
    key(setup?.crewId) { CrewLifecycle(crews, setup?.crewId) }

    // Over: the crew is on Run now, or its spot is somebody else's, so both lists are read again.
    val gone = vm.goneId == id
    val over = gone || (setup != null && !setup.open)
    LaunchedEffect(over) {
        if (over) {
            crews.load(context)
            volunteers.load()
        }
    }

    // The testers group's sheet has just closed: look whether it took.
    var joining by remember { mutableStateOf(false) }
    LaunchedEffect(membership.asking) {
        if (membership.asking) {
            joining = true
        } else if (joining) {
            joining = false
            vm.backFromGroup(context)
        }
    }

    val otherCrews = {
        crews.showTab(CrewPhase.OPEN)
        onBack()
    }
    // Sorted when the page opens and when the crew's apps change, never as each one is installed.
    val kept = rememberKeptOrder()
    val view =
        vm.view { pkg -> phoneCopy(context, pkg) }?.takeIf { it.setup.id == id }?.let { fresh ->
            val apps =
                fresh.setup.apps
                    .map { it.seatId }
                    .sorted()
            fresh.copy(order = kept.of("$id $apps") { fresh.rows.map { it.app.seatId } })
        }
    var reporting by rememberSaveable { mutableStateOf<String?>(null) }
    var givingBack by rememberSaveable { mutableStateOf(false) }
    val rows =
        remember(vm, context) {
            SetupRowActions(
                onInstall = { app ->
                    val go = {
                        vm.goingToPlay(app)
                        openOnPlay(context, app.packageName)
                    }
                    if (app.group.isBlank()) go() else membership.requireToInstall(context, app.packageName, app.group, go)
                },
                onRemove = { app -> uninstall(context, app.packageName) },
                onReport = { app -> reporting = app.seatId },
            )
        }
    VolunteerSetupBody(
        view = view,
        failed = vm.failed,
        gone = gone,
        starting = vm.starting != null,
        rows = rows,
        actions =
            SetupPageActions(
                onBack = onBack,
                onRetry = { vm.open(context, id) },
                onJoinGroup = { setup?.let { membership.startJoin(it.missingGroups.ifEmpty { it.groups }) } },
                onCheck = { vm.look(context, asked = true) },
                onContinueHere = { vm.continueHere(context) },
                onGiveBack = { givingBack = true },
                onOpenCrew = onOpenCrew,
                onAgain = { over ->
                    vm.start(context, over.crewId, over.crewName) { fresh ->
                        // For the card on the Open tab, which is where they are if they did not wait for this.
                        volunteers.load()
                        onOpenSetup(fresh)
                    }
                },
                onOtherCrews = otherCrews,
            ),
        uninstall = SetupUninstall(crews.uninstall.state, rememberUninstallActions(crews, setup?.crewId.orEmpty())),
    )

    val app =
        view
            ?.setup
            ?.apps
            ?.firstOrNull { it.seatId == reporting }
    if (app != null) {
        SetupReportSheet(
            app.name,
            // Said before Send: the answer to it changes nothing in the sheet on its way out.
            last = view.setup.reportsLeft <= 0 && (!app.reported || !view.setup.open),
            busy = vm.reporting,
            onSend = { reason, note, close -> vm.report(context, app, reason, note, close) },
            onDismiss = { reporting = null },
            leaving = !view.setup.open,
        )
    }
    if (givingBack && setup != null && setup.open) {
        // Given back by hand: nothing to read on the way out, and the list says when it opens again.
        GiveBackAsk(
            setup,
            busy = vm.givingBack,
            onGiveBack = {
                vm.giveBack(context) {
                    givingBack = false
                    onBack()
                }
            },
            onDismiss = { givingBack = false },
        )
    }
    vm.refusal?.let { CantStartSheet(it, onOpenSetup, onOtherCrews = otherCrews, onDismiss = vm::closeRefusal) }
}

/** Looking at the phone and listening to the server for as long as setup [id] shows. */
@Composable
private fun SetupWatch(
    vm: VolunteerSetupViewModel,
    id: String,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val live = remember(id) { LiveReload("setup:$id", scope) { it.type == "volunteer.setup" } }
    WhileShown(
        onShow = {
            vm.returned(context)
            live.start { vm.reread(context) }
        },
        onHide = live::stop,
    )
    DisposableEffect(live) { onDispose { live.stop() } }
    WatchInstalls { vm.look(context) }
    val setup = vm.setup?.takeIf { it.id == id && it.open }
    // The clock has run out here: the server says what that means, now and once its last minutes are over.
    val endsAt = setup?.endsAt?.takeUnless { setup.paused }
    LaunchedEffect(endsAt, owner) {
        if (endsAt == null) return@LaunchedEffect
        delay(Duration.between(Instant.now(), endsAt).toMillis().coerceAtLeast(0) + 2_000)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                vm.look(context)
                delay(60_000)
            }
        }
    }
    // Past this moment tonight turns optional: the line under the meter is read again.
    val owedBefore = setup?.firstOwedBefore
    LaunchedEffect(owedBefore) {
        val left = owedBefore?.let { Duration.between(Instant.now(), it).toMillis() } ?: return@LaunchedEffect
        if (left < 0) return@LaunchedEffect
        delay(left + 1_000)
        vm.look(context)
    }
    val waits = vm.view { pkg -> phoneCopy(context, pkg) }?.waitsOnServer == true
    LaunchedEffect(waits, owner) {
        if (!waits) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var turn = 0
            while (true) {
                delay(LookAgain[turn.coerceAtMost(LookAgain.lastIndex)])
                turn++
                vm.look(context)
            }
        }
    }
}

/** What the page's buttons do. */
internal class SetupPageActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onJoinGroup: () -> Unit = {},
    val onCheck: () -> Unit = {},
    val onContinueHere: () -> Unit = {},
    val onGiveBack: () -> Unit = {},
    val onOpenCrew: (String) -> Unit = {},
    val onAgain: (VolunteerSetup) -> Unit = {},
    val onOtherCrews: () -> Unit = {},
)

/** The run of Uninstall all for the crew's apps, once its setup is over. */
internal class SetupUninstall(
    val run: UninstallRunState? = null,
    val actions: UninstallActions = UninstallActions(),
)

/** The page drawn from plain values, in every state it has. */
@Composable
internal fun VolunteerSetupBody(
    view: SetupView?,
    failed: Boolean = false,
    gone: Boolean = false,
    starting: Boolean = false,
    rows: SetupRowActions = SetupRowActions(),
    actions: SetupPageActions = SetupPageActions(),
    uninstall: SetupUninstall = SetupUninstall(),
    clock: () -> Instant = Instant::now,
) {
    val setup = view?.setup
    val now = clock()
    val crew = setup?.let { crewShown(it.crewName) }.orEmpty()
    var clearing by rememberSaveable { mutableStateOf(false) }
    // The same way back as the bar's: to how it ended, not off the page.
    BackHandler(clearing) { clearing = false }
    val ending = setup?.takeIf { !it.open && it.state != SetupState.JOINED }?.let { setupEnding(it, now) }
    val here = view?.let { v -> setup?.apps?.filter { (v.phone[it.packageName] ?: PhoneCopy.NONE) != PhoneCopy.NONE } }.orEmpty()
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val title =
                when {
                    setup == null -> tr(R.string.lobby_vol_button)
                    setup.open -> tr(R.string.lobby_join_title, crew)
                    else -> crew
                }
            PageBar(title, { if (clearing) clearing = false else actions.onBack() })
        },
        bottomBar = {
            when {
                setup == null || clearing -> Unit
                setup.open ->
                    SetupDock {
                        SetupStepButton(
                            view.step,
                            view.checking,
                            rows,
                            actions.onJoinGroup,
                            actions.onCheck,
                            actions.onContinueHere,
                            starting,
                        )
                    }
                ending == null -> SetupDock { Primary(tr(R.string.vset_open_crew, crew)) { actions.onOpenCrew(setup.crewId) } }
                else ->
                    SetupOverDock(
                        ending,
                        busy = starting,
                        canUninstall = here.isNotEmpty(),
                        onAgain = { actions.onAgain(setup) },
                        onOtherCrews = actions.onOtherCrews,
                        onUninstall = { clearing = true },
                    )
            }
        },
    ) { padding ->
        val page = Modifier.fillMaxSize().padding(padding)
        when {
            setup == null && gone ->
                Box(page) {
                    RobotState(
                        Prop.Notes,
                        tr(R.string.vset_gone),
                        tr(R.string.vset_end_other_line),
                        action = tr(R.string.vset_other_crews),
                        onAction = actions.onOtherCrews,
                    )
                }
            setup == null && failed -> Box(page) { RobotOffline(tr(R.string.volunteer_load_failed), onRetry = actions.onRetry) }
            setup == null -> SetupLoading(page)
            setup.open -> SetupList(view, now, page, rows, actions, clock)
            ending == null -> Box(page) { SetupJoined(setup, now) }
            clearing -> SetupClearing(setup, crew, here, uninstall, page)
            else -> Box(page) { RobotState(ending.prop, ending.title, ending.line) }
        }
    }
}

@Composable
private fun SetupList(
    view: SetupView,
    now: Instant,
    modifier: Modifier,
    rows: SetupRowActions,
    actions: SetupPageActions,
    clock: () -> Instant,
) {
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(AppRowGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "head") { Box(Modifier.setupWidth().padding(bottom = 8.dp)) { SetupHead(view, now, clock) } }
        item(key = "group") { Box(Modifier.setupWidth()) { SetupGroupRow(view, actions.onJoinGroup) } }
        items(view.rows, key = { it.app.seatId }) { row ->
            Box(Modifier.animateItem().setupWidth()) { SetupAppRow(row, view, rows) }
        }
        item(key = "give-back") { InlineAction(tr(R.string.vset_give_back), Modifier.padding(top = 4.dp), onClick = actions.onGiveBack) }
    }
}

/** Once it is over: the apps of this crew still on the phone, with one tap to clear them away. */
@Composable
private fun SetupClearing(
    setup: VolunteerSetup,
    crew: String,
    here: List<SetupApp>,
    uninstall: SetupUninstall,
    modifier: Modifier,
) {
    // The ones that were here when this opened, so a removed app keeps its ticked row.
    val apps = remember(setup.id) { here.map { RecordApp(it.name, it.packageName, it.icon, left = false) } }
    val left = here.map { it.packageName }.toSet()
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = Gutter, end = Gutter, top = 10.dp, bottom = Gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.setupWidth()) {
            UninstallAllSection(
                apps,
                crew,
                opens = null,
                installed = { it in left },
                run = uninstall.run?.takeIf { it.crewId == setup.crewId },
                actions = uninstall.actions,
            )
        }
    }
}

@Composable
private fun SetupLoading(modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(AppRowGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.setupWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Skeleton(150.dp, 24.dp)
            Skeleton(modifier = Modifier.fillMaxWidth(), height = 7.dp)
            Skeleton(190.dp, 14.dp)
        }
        repeat(6) { AppRowLoading(Modifier.setupWidth(), end = 74.dp) }
    }
}
