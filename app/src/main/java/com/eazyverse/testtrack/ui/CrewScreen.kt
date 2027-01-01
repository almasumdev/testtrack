package com.eazyverse.testtrack.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.ChatSignals
import com.eazyverse.testtrack.domain.WireReason
import com.eazyverse.testtrack.domain.firstWord
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.viewmodel.FeedbackStop
import com.eazyverse.testtrack.viewmodel.FeedbackUpload
import com.eazyverse.testtrack.viewmodel.PrivateState
import com.eazyverse.testtrack.viewmodel.PrivateTestsViewModel
import com.eazyverse.testtrack.viewmodel.VolunteerSetupViewModel
import com.eazyverse.testtrack.viewmodel.VolunteerViewModel
import com.eazyverse.testtrack.viewmodel.phoneCopy
import java.util.UUID

/**
 * Crew: one cohort, at whatever point it has reached.
 *
 * Four screens rather than one screen with four sets of branches, because they are four different
 * jobs. Choosing a crew to join, getting a crew ready, testing every night, and looking back at
 * what happened have almost nothing in common except the fifteen people, and a single screen that
 * tried to be all of them is what the old one was.
 *
 * Everything runs against [CrewViewModel], which asks the API. See docs/crew.md for the rules.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewScreen(
    onSignIn: () -> Unit = {},
    /** A crew's own page, from a tap on it in any of the four tabs. */
    onOpenCrew: (String) -> Unit = {},
    /** A crew's chat, from the chat mark on its Run or Lobby tile. */
    onOpenChat: (String) -> Unit = {},
    /** The page that puts an app into a crew. */
    onAddToCrew: () -> Unit = {},
    /** It was asked for and is on its way. */
    seatBusy: Boolean = false,
    /** My apps as it stands, for the Open tab's join steps; null until it has answered. */
    myApps: List<AppEntry>? = null,
    onAddApp: () -> Unit = {},
    /** Circle, where reviews earn the tix a seat costs. */
    onOpenCircle: () -> Unit = {},
    /** A volunteer spot being set up, on its own page. */
    onOpenSetup: (String) -> Unit = {},
    /** A private test's own page, from its tile on the Run tab. */
    onOpenPrivate: (String) -> Unit = {},
    /** Which app open this is: the first visit in each one chooses the tab. */
    appOpen: Int = 0,
    vm: CrewViewModel = viewModel(),
    privates: PrivateTestsViewModel = viewModel(),
    setups: VolunteerSetupViewModel = viewModel(),
) {
    val context = LocalContext.current
    val dialogs = rememberCrewDialogs()

    // The first visit of an app open starts on Open, and slides to Run if tonight has apps owed.
    // Later visits keep the tab the person left, and so does coming back from a page over the tab.
    // An app open that begins while this is on screen waits for the next visit.
    val visit = rememberSaveable { UUID.randomUUID().toString() }
    remember(visit) {
        vm.arrive(visit, appOpen)
        visit
    }
    DisposableEffect(vm) { onDispose { vm.leave() } }

    // Reloaded on every arrival: a crew fills, an app is sent back and a fortnight starts while
    // somebody is on another screen.
    LaunchedEffect(Unit) { vm.load(context) }
    // A chat push: the tiles and the tabs' chat dots read their counts again.
    LaunchedEffect(Unit) { ChatSignals.news.collect { vm.load(context) } }
    CrewLifecycle(vm)
    val actions = crewActions(vm, dialogs, onSignIn, onAddToCrew, seatBusy)
    val volunteers = rememberVolunteerSection(vm, setups, onSignIn, onOpenCrew, onOpenSetup)
    // The asks made of the reader, read as each crew load starts rather than after it: a private.changed event is one.
    LaunchedEffect(vm.starts.count, vm.signedOut) { if (vm.starts.count > 0 && !vm.signedOut) privates.loadMine() }
    val privateRun = rememberPrivateRun(vm, privates, onOpenPrivate)
    val invites = if (vm.signedOut) emptyList() else privates.mine.orEmpty().filter { it.state == PrivateState.INVITED }

    Scaffold(
        // Any touch on the tab means somebody is reading it: the slide to Run does not come.
        modifier =
            Modifier.pointerInput(vm) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    vm.holdTab()
                }
            },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // The tabs bring their own gutter and room above, the same as Circle's.
            PhaseTabs(vm.tab.takeIf { vm.tabKnown }, { vm.badge(it) }, { chatUnreadOf(vm.crews, it) > 0 }) { vm.showTab(it) }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (vm.running > 0 && vm.tab != CrewPhase.OPEN) {
                TestingNotifications(Modifier.padding(start = Gutter, end = Gutter, top = 12.dp))
            }
            // An invite waits over every tab until it is answered.
            PrivateInviteRows(invites, { privates.pick(it) }, Modifier.padding(start = Gutter, end = Gutter, top = 12.dp))
            // Until the tab is known one plain placeholder under no tab. A tap, and the move to Run
            // after arriving, slide across like a pager swipe; a placeholder giving way only cross-fades.
            val page =
                when {
                    vm.offline && vm.crews.isEmpty() -> CrewPane.Offline
                    !vm.tabKnown -> CrewPane.Waiting
                    else -> CrewPane.Tab(vm.tab)
                }
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                page,
                Modifier.fillMaxSize(),
                transitionSpec = {
                    val from = (initialState as? CrewPane.Tab)?.phase
                    val to = (targetState as? CrewPane.Tab)?.phase
                    if (from != null && to != null && vm.tabByHand) {
                        tabSlide((to.ordinal > from.ordinal) != rtl)
                    } else {
                        loadSwap()
                    }
                },
                label = "crew page",
            ) { shown ->
                when ((shown as? CrewPane.Tab)?.phase) {
                    null ->
                        if (shown == CrewPane.Offline) {
                            UnderTopCard(CardPlace.CREW) {
                                RobotOffline(tr(R.string.seat_crews_not_loaded), onRetry = { vm.load(context) })
                            }
                        } else {
                            CrewTabLoading()
                        }
                    CrewPhase.RUN ->
                        LoadSwap(vm.firstLoad) {
                            if (it) CrewRunLoading() else CrewRunTab(vm, onSignIn, actions, onOpenCrew, onOpenChat, privateRun)
                        }
                    CrewPhase.LOBBY ->
                        LoadSwap(
                            vm.firstLoad,
                        ) { if (it) CrewLobbyLoading() else CrewLobbyTab(vm, onSignIn, actions, onOpenCrew, onOpenChat) }
                    CrewPhase.RECORD ->
                        LoadSwap(vm.firstLoad) { if (it) CrewRecordLoading() else CrewRecordTab(vm, onSignIn, onOpenCrew) }
                    CrewPhase.OPEN -> CrewOpenTab(vm, actions, rememberCrewGuide(vm, myApps, onSignIn, onAddApp, onOpenCircle), volunteers)
                }
            }
        }
    }
    CrewDialogsHost(vm, dialogs)
    VolunteerJoinHost(vm, viewModel(), setups, onOpenCrew, onOpenSetup)
    PrivateInviteHost(privates)
}

/** A tab to another slides across like a pager swipe, the pill above moving with it. [fromRight] is the side it comes from. */
private fun AnimatedContentTransitionScope<CrewPane>.tabSlide(fromRight: Boolean): ContentTransform {
    val spec = tween<IntOffset>(TAB_SLIDE_MS, easing = FastOutSlowInEasing)
    val sign = if (fromRight) 1 else -1
    return slideInHorizontally(spec) { it * sign } togetherWith slideOutHorizontally(spec) { -it * sign }
}

/** What the crew page shows: one of the four tabs, the offline page, or the placeholder before any tab is known. */
private sealed interface CrewPane {
    data object Offline : CrewPane

    data object Waiting : CrewPane

    data class Tab(
        val phase: CrewPhase,
    ) : CrewPane
}

/** The sheet for the invite picked over the tabs. Yes asks for the testers group first. */
@Composable
private fun PrivateInviteHost(privates: PrivateTestsViewModel) {
    val membership = rememberMembership()
    val invite = privates.picked ?: return
    PrivateInviteSheet(
        invite,
        busy = privates.busy == invite.id,
        onAccept = { close -> membership.require(listOf(invite.testerGroup)) { privates.accept(invite, close) } },
        onDecline = { close -> privates.decline(invite, close) },
        onDismiss = { privates.pick(null) },
    )
}

/**
 * The Open tab's volunteer list, read whenever the tab shows, when the app is back in front, and
 * after each crew load. Volunteer
 * asks a stranger to sign in, and a member to be on the testers group, before the sheet opens.
 */
@Composable
private fun rememberVolunteerSection(
    vm: CrewViewModel,
    setups: VolunteerSetupViewModel,
    onSignIn: () -> Unit,
    onOpenCrew: (String) -> Unit,
    onOpenSetup: (String) -> Unit,
    volunteers: VolunteerViewModel = viewModel(),
): VolunteerSection {
    val membership = rememberMembership()
    val context = LocalContext.current
    // An open setup on the list: its apps and this phone are looked at, so one finished in Play is
    // confirmed from here too.
    val setup = volunteers.setup.takeUnless { vm.signedOut }
    if (setup != null) {
        key(setup.id) { WhileShown(onShow = { setups.peek(context, setup.id) }, onHide = {}) }
        WatchInstalls { setups.look(context) }
    }
    val over =
        setup != null && (setups.goneId == setup.id || setups.setup?.let { it.id == setup.id && !it.open } == true)
    LaunchedEffect(over) { if (over) vm.load(context) }
    // Each time the Open tab comes on screen, and each time the app is back in front of it.
    if (vm.tab == CrewPhase.OPEN) WhileShown(onShow = volunteers::load, onHide = {})
    // And as a crew load starts, not after it ends.
    var shownStarts by remember { mutableIntStateOf(vm.starts.count) }
    LaunchedEffect(vm.starts.count) {
        val started = shownStarts != vm.starts.count
        shownStarts = vm.starts.count
        if (started && vm.tab == CrewPhase.OPEN) volunteers.load()
    }
    return VolunteerSection(
        spots = volunteers.spots,
        failed = volunteers.failed,
        loading = volunteers.loading,
        signedOut = vm.signedOut,
        onRetry = volunteers::load,
        onVolunteer = { spot ->
            val blocked = volunteers.blocked
            when {
                vm.signedOut -> onSignIn()
                blocked != null -> Snacks.error(blocked)
                // Joining the group is part of a setup, so its sheet comes first.
                spot.bySetup -> volunteers.pick(spot)
                else -> membership.require(spot.testerGroups) { volunteers.pick(spot) }
            }
        },
        onOpen = { onOpenCrew(it.crewId) },
        // Over by the setup's own newer answer: gone from here while the list is read again.
        setup = setup.takeUnless { over },
        setupView = setups.view { pkg -> phoneCopy(context, pkg) },
        onContinue = onOpenSetup,
        waitUntil = volunteers.waitUntil,
    )
}

/** What a crew's rows can ask for, passed down as one value rather than six lambdas each. */
class CrewActions(
    val onOpen: (CrewApp) -> Unit,
    val onOpenAll: (String?) -> Unit,
    val onInstall: (CrewSeat) -> Unit,
    val onReport: (CrewSeat) -> Unit,
    val onLeave: (CrewSeat) -> Unit,
    val onTakeSeat: () -> Unit,
    /** One crew's Open all from its own page, in the order the page shows its apps. */
    val onOpenAllInOrder: (String, List<String>) -> Unit = { id, _ -> onOpenAll(id) },
    /** An answer for an app waiting on members. */
    val onVote: (CrewSeat, Boolean) -> Unit = { _, _ -> },
    /** Whether an app is on this phone, which decides whether its row offers Install or Open. */
    val isInstalled: (String) -> Boolean = { true },
    /** A crew's members page, from the button in its bar or its Your app card. */
    val onMembers: () -> Unit = {},
    /** The seat an answer, report or withdrawal is being sent for. */
    val busySeat: String? = null,
    /** A picture from the phone for an app whose own picture failed tonight. */
    val onPickPicture: (CrewApp) -> Unit = {},
    /** Tonight's picture of this app is on the phone, waiting to send. */
    val sendingPicture: (CrewApp) -> Boolean = { false },
    /** A picture of this app from any night is waiting to send, and whether one has waited over 3 hours. */
    val waitingPicture: (String) -> Boolean = { false },
    val latePicture: (String) -> Boolean = { false },
    /** Why waiting pictures could not go yet, and another try at sending them. */
    val picturesStuck: String? = null,
    val onRetryPictures: () -> Unit = {},
    /** The version of an app on this phone, or null when it is not here. */
    val localVersion: (String) -> Long? = { null },
    /** Whether Google Play is known to have installed the copy here; true when it is not here at all. */
    val fromPlay: (String) -> Boolean = { true },
    /** Whether the copy here is known to be from somewhere else: what a row warns on. */
    val sideloaded: (String) -> Boolean = { pkg -> !fromPlay(pkg) },
    /** To an app's Play page, for an update or for its feedback. */
    val onUpdateApp: (CrewApp) -> Unit = {},
    /** Private feedback on Play for an app, with its picture. */
    val onFeedback: (CrewApp) -> Unit = {},
    /** A feedback picture on its way for this seat, or waiting for another try; null when none. */
    val feedbackUpload: (String) -> FeedbackUpload? = { null },
    val onRetryFeedback: (CrewApp) -> Unit = {},
    /** One crew's apps that still need feedback, in the order a run goes through them, and the run itself. */
    val feedbackStops: (Crew) -> List<FeedbackStop> = { emptyList() },
    val onFeedbackRun: (List<FeedbackStop>) -> Unit = {},
    /** The owner's own seat: tell the crew about an update, or mark it down tonight. */
    val onTellUpdate: (CrewSeat) -> Unit = {},
    val onMarkDown: (CrewSeat) -> Unit = {},
    /** Why Update cannot be sent yet for this seat, or null when it can. The card hides it until then. */
    val updateBlocked: (CrewSeat) -> String? = { null },
    /** The version name of the copy on this phone, blank when it is not here or has none. */
    val localVersionName: (String) -> String = { "" },
    /** The owner's Update, or their Down tonight, is being sent. */
    val telling: Boolean = false,
    val marking: Boolean = false,
    /** The owner of an app taken out asks to get it back. */
    val onAppeal: (CrewSeat) -> Unit = {},
    /** Android's own uninstall prompt for an app that left the run. */
    val onUninstall: (String) -> Unit = {},
    /** A volunteer leaves their spot, confirmed first; and the way to the volunteer list once it is over. */
    val onLeaveVolunteer: (Crew) -> Unit = {},
    val onFindCrew: () -> Unit = {},
    /** The owner's private testers: the row's counts line, null where the row stays away, and its page. */
    val privateLine: (CrewSeat) -> String? = { null },
    val onPrivateTesters: (CrewSeat) -> Unit = {},
    /** The owner changes the sign-in their crew uses for this app. */
    val onEditSignIn: (CrewSeat) -> Unit = {},
    /** Take back the reader's report of this app, on the night it was sent. */
    val onWithdrawReport: (CrewSeat) -> Unit = {},
    /** The list of apps that [onTakeSeat] opens is on its way. */
    val seatBusy: Boolean = false,
)

/**
 * Crew's four, drawn by the same track Circle's three use. See [SegmentedTabs].
 */
@Composable
private fun PhaseTabs(
    /** Null while no tab is known yet: none is lit. */
    selected: CrewPhase?,
    badge: (CrewPhase) -> Int,
    chatDot: (CrewPhase) -> Boolean,
    onSelect: (CrewPhase) -> Unit,
) {
    SegmentedTabs(
        labels = CrewPhase.entries.map { it.label },
        selected = selected?.let { CrewPhase.entries.indexOf(it) } ?: -1,
        counts = CrewPhase.entries.map(badge),
        chatDots = CrewPhase.entries.map(chatDot),
    ) { onSelect(CrewPhase.entries[it]) }
}

private const val DETAILS_MAX = 280

/**
 * Reporting an app: what went wrong, in words its owner can act on.
 *
 * A reason is required, because a report is a message to the owner about what to fix and the
 * owner is told straight away. Who sent it is not. A listed reason may carry details; "Something
 * else" is only its details, so those need a sentence.
 */
@Composable
fun CrewReportDialog(
    seat: CrewSeat,
    onReport: (String) -> Unit,
    onDismiss: () -> Unit,
    /** An answer for an app waiting on members, rather than a report on one already in. */
    answering: Boolean = false,
    /** Sent during the run, when a report lets off only tonight; before it, nothing is let off. */
    running: Boolean = false,
    /** The reader volunteers in this crew, so the note says what many reports cost them. */
    volunteer: Boolean = false,
) {
    // The reason's wire words, never the ones on screen: it is what is saved, compared and sent.
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf("") }
    val other = reason == WireReason.OTHER.wire
    val said = details.trim()
    val ready = reason != null && (!other || said.length >= CrewRules.REPORT_MIN_CHARS)
    val owner = firstWord(seat.owner, seat.ownerKey)
    // Answering that an app did not install: only the install reasons.
    val options = (if (answering) WireReason.INSTALL else WireReason.REPORT) + WireReason.OTHER
    val consequence =
        when {
            answering -> tr(R.string.seat_report_two_members)
            // A volunteer's night is every app, so only this one is let off, and reporting them all ends the spot.
            running && volunteer -> tr(R.string.seat_report_volunteer_night)
            running -> tr(R.string.seat_report_night_off)
            else -> trn(R.plurals.seat_report_sends_back, CrewRules.REPORTS_TO_RETURN)
        }
    val told = tr(R.string.common_join_sentences, tr(R.string.seat_report_unnamed, owner), consequence)
    val body =
        if (volunteer && !answering) {
            val limit = trn(R.plurals.seat_report_volunteer_limit, CrewRules.VOLUNTEER_FREE_REPORTS)
            tr(R.string.common_join_sentences, told, limit)
        } else {
            told
        }
    Ask(
        title = tr(if (answering) R.string.seat_report_title_install else R.string.seat_report_title, seat.appName),
        body = body,
        confirm = tr(if (answering) R.string.seat_report_send else R.string.seat_report_confirm),
        confirmEnabled = ready,
        onConfirm = {
            val picked = reason ?: return@Ask
            onReport(
                when {
                    other -> said
                    said.isEmpty() -> picked
                    else -> "$picked: $said"
                },
            )
        },
        onDismiss = onDismiss,
    ) {
        DropdownField(tr(R.string.seat_report_reason), options.map { it.wire to it.label }, reason, onPick = { reason = it })
        Spacer(Modifier.height(14.dp))
        OutlinedField(
            value = details,
            onValueChange = { details = it.take(DETAILS_MAX) },
            label = tr(R.string.seat_report_details),
            placeholder = tr(R.string.seat_report_details_hint),
            singleLine = false,
            minLines = 3,
            maxLines = 6,
            maxLength = DETAILS_MAX,
            hint = if (other) null else tr(R.string.seat_report_optional),
            imeAction = ImeAction.Default,
        )
    }
}

/**
 * The app's page in the Play app, by name. Not the web join page: a browser uses whichever Google
 * account it is signed in to, which may not be the one on the testers group, and then says
 * "App not available" for an app this member can really get.
 */
internal fun openOnPlay(
    context: Context,
    packageName: String,
) {
    openPlayListingOf(context, packageName)
}
