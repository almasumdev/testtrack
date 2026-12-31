package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.BadgeCheck
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AppAction
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.CrewExtrasViewModel
import com.eazyverse.testtrack.viewmodel.GroupAddresses
import com.eazyverse.testtrack.viewmodel.PlaySyncViewModel
import com.eazyverse.testtrack.viewmodel.SyncOpens
import com.eazyverse.testtrack.viewmodel.needsGroupMove
import kotlinx.coroutines.launch

/**
 * One app on its own page: the app itself up top, then what is being done with it.
 *
 * Crews and feedback start here and nowhere else, so the app is never typed twice. An app nothing
 * has verified says so first, with a way to ask Play again now. Going live is a soft pill under the
 * chips and deleting is the bin in the bar, each asked once: one ends crews for the app for good,
 * the other removes it. Beside the bin a verified app is synced with Play, see [PlaySyncViewModel]. An app tested in a crew or reviewed cannot be removed, and the bin says why.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPage(
    vm: AppsViewModel,
    id: String,
    onBack: () -> Unit,
    onOpenCrew: (String) -> Unit,
    onOpenRequest: (String) -> Unit,
    onFeedback: (String) -> Unit,
    /** The Check on a request's card: the first review waiting on the owner, or the request without one. */
    onCheck: (Request) -> Unit = { onOpenRequest(it.id) },
    /** The Crew tab's model, for this app's crew tile. */
    crews: CrewViewModel,
    /** This app's own feedback requests, from Circle's model, and whether they are still on their way. */
    requests: List<Request>,
    requestsLoading: Boolean,
    /** The seat screen for this app. */
    onSeat: (String) -> Unit = {},
    onOpenChat: (String) -> Unit = {},
    extras: CrewExtrasViewModel = viewModel(),
    /** The one look at Play, which outlives this page. */
    sync: PlaySyncViewModel = rememberPlaySync(),
) {
    val context = LocalContext.current
    // Putting it in a crew: on the testers group first, then the seat screen on this app.
    val membership = rememberMembership()
    // Deleted here: still drawn while the page leaves, rather than flashing the not-found state.
    var leaving by remember { mutableStateOf<AppEntry?>(null) }
    val app = vm.byId(id) ?: leaving
    LaunchedEffect(id) {
        // A switch made since launch shows here, on the page that can act on it.
        launch { GroupAddresses.refresh() }
        vm.clearActionError()
        if (app == null) vm.load(context)
    }
    var askLive by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    // The pencil goes straight to the gallery. Play's icon is filled in by the server once Play
    // shows the app, so a sheet of choices added a step and nothing else.
    val choosePicture =
        rememberImagePicker { uri ->
            val target = app
            if (uri != null && target != null) vm.iconFromPicture(context, target.id, uri)
        }
    PlaySyncPage(sync, id) {
        // Led here by a snack's button: what it named opens, and nothing else stays over the page.
        askDelete = false
        editing = false
        askLive = it == SyncOpens.MARK_LIVE
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // The name is the page's own heading, so the bar is the way back, the sync with Play and the bin.
        topBar = {
            PageBar("", onBack, actions = {
                if (app != null) {
                    // Only a verified app can be synced. Until then its card asks for that.
                    if (app.verified) {
                        PlaySyncAction(sync.working(app.id), enabled = !sync.busy) {
                            if (vm.acting != app.id) sync.check(app.id)
                        }
                    }
                    val deleting = vm.acting == app.id && vm.actingOn == AppAction.DELETE
                    DeleteAction(app.canDelete, deleting) {
                        when {
                            vm.acting == app.id -> Unit
                            app.canDelete -> askDelete = true
                            // Why the bin can't delete this app.
                            else -> Snacks.info(cantDelete(app.whyNotDelete))
                        }
                    }
                }
            })
        },
    ) { padding ->
        val scroll = rememberScrollState()
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Only the app scrolls: the loading and not-found states fill the page themselves,
                // and a filling state inside a scroll has no height to fill and crashes.
                .then(if (app != null) Modifier.verticalScroll(scroll) else Modifier)
                .padding(horizontal = Gutter),
        ) {
            when {
                app == null && (vm.loading || vm.reading) -> AppHeroLoading()
                app == null -> AppNotThere(vm.offline, onRetry = { vm.load(context) }, onBack = onBack)
                else -> {
                    val busy = vm.acting == app.id
                    val running = if (busy) vm.actingOn else null
                    Spacer(Modifier.height(8.dp))
                    AppPageHero(
                        app,
                        iconBusy = running == AppAction.ICON,
                        liveBusy = running == AppAction.LIVE,
                        onChangeIcon = { if (!busy) choosePicture() },
                        onLive = { if (!busy) askLive = true },
                        onEdit = {
                            if (!busy) {
                                vm.clearActionError()
                                editing = true
                            }
                        },
                    )
                    // A verified closed app on an older group checks again here, to move to the current
                    // one. It stays verified all along.
                    val move = app.needsGroupMove
                    if (!app.verified || move) {
                        Spacer(Modifier.height(16.dp))
                        AppVerifyCard(app.live, running == AppAction.VERIFY, move) { if (!busy) vm.verify(context, app.id) }
                    }
                    vm.verifyFailure()?.let {
                        Spacer(Modifier.height(10.dp))
                        FailureLine(it)
                    }
                    // A live app can never go into a crew, so it has no crew block unless it was in one.
                    if (!app.live || app.crew != null) {
                        SectionHeading(
                            tr(R.string.apps_crew_test),
                            tag = CREW_WHEN,
                            top = 20.dp,
                            tagTall = true,
                            style = TextStyles.BlockHeadingStyle,
                        )
                        AppCrewBlock(
                            app,
                            crews,
                            onOpenCrew,
                            onOpenChat,
                            onPutIn = { membership.require { onSeat(app.id) } },
                            onEditSignIn = extras::editSignIn,
                        )
                    }
                    SectionHeading(
                        tr(R.string.apps_feedback_heading),
                        tag = FEEDBACK_WHEN,
                        top = 20.dp,
                        tagTall = true,
                        style = TextStyles.BlockHeadingStyle,
                    )
                    FeedbackRequests(
                        requests = requests,
                        loading = requestsLoading,
                        onOpen = { onOpenRequest(it.id) },
                        onAsk = { onFeedback(app.id) },
                        onCheck = onCheck,
                        onFix = { onOpenRequest(it.id) },
                        canAsk = app.canFeedback,
                    )
                    Spacer(Modifier.height(16.dp + snackRoom()))
                }
            }
        }
    }

    SeatSignInHost(extras, crews)
    if (app != null) PlaySyncSheetHost(sync, app)
    if (askLive && app != null) {
        Ask(
            title = tr(R.string.apps_mark_live_title, app.name),
            body = tr(R.string.apps_mark_live_body),
            confirm = tr(R.string.apps_mark_live_confirm),
            onConfirm = {
                askLive = false
                vm.goLive(context, app.id)
            },
            onDismiss = { askLive = false },
        )
    }
    if (editing && app != null) {
        AppDetailsSheet(
            app = app,
            busy = vm.acting == app.id && vm.actingOn == AppAction.DETAILS,
            error = vm.actionError,
            onSave = { name, short, full, saved ->
                vm.saveDetails(context, app.id, name, short, full, onDone = saved)
            },
            onDismiss = { editing = false },
        )
    }
    if (askDelete && app != null) {
        Ask(
            title = tr(R.string.apps_delete_title, app.name),
            body = tr(R.string.apps_delete_body),
            confirm = tr(R.string.apps_delete_confirm),
            destructive = true,
            onConfirm = {
                askDelete = false
                vm.delete(context, app.id) {
                    leaving = app
                    sync.forget(app.id)
                    onBack()
                }
            },
            onDismiss = { askDelete = false },
        )
    }
}

/** Why the bin can't delete, with the server's own reason after it when it gave one. */
private fun cantDelete(why: String): String {
    val cant = tr(R.string.apps_cant_delete)
    return if (why.isBlank()) cant else tr(R.string.common_join_sentences, cant, why.trim())
}

/**
 * The bin in the bar. Quiet ink when the app can go; faded when it can't, and a tap then says why
 * under the bar instead of asking. A loader takes its place while the app is being deleted.
 */
@Composable
private fun DeleteAction(
    canDelete: Boolean,
    deleting: Boolean,
    onClick: () -> Unit,
) {
    val t = Tt.colors
    val tint = if (canDelete) t.text2 else t.text4.copy(alpha = 0.8f)
    PageBarIcon(Lucide.Trash2, tr(R.string.apps_delete_app), onClick, tint = tint, enabled = !deleting) {
        if (deleting) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = t.text2)
        } else {
            Icon(Lucide.Trash2, null, Modifier.size(24.dp), tint = tint)
        }
    }
}

/**
 * The app on its own page: [AppHero] with its icon from My apps, whether it is verified, and for a
 * closed test the pill that says it is live now.
 */
@Composable
private fun AppPageHero(
    app: AppEntry,
    /** A new icon is being read and sent: shown on the icon itself, which is what is changing. */
    iconBusy: Boolean,
    /** Play is being asked whether it is live: the pill says so and takes no taps. */
    liveBusy: Boolean,
    onChangeIcon: () -> Unit,
    onLive: () -> Unit,
    /** The pencil by the name: the sheet with the name and both descriptions. */
    onEdit: () -> Unit,
) {
    AppHero(
        name = app.name,
        pkg = app.pkg,
        live = app.live,
        onChangeIcon = onChangeIcon,
        onRename = onEdit,
        iconBusy = iconBusy,
        icon = { AppMark(app.pkg, app.name, app.icon, size = AppHeroIcon, ownIcon = true) },
        chips = {
            if (app.verified) {
                StatusChip(verifiedChip(app), Tone.OK, Lucide.BadgeCheck, size = ChipSize.FACT)
            } else {
                StatusChip(verifiedChip(app), Tone.WARN, Lucide.CircleAlert, size = ChipSize.FACT)
            }
        },
        // A closed test can say it's live now; a live app has only its Live chip.
        below =
            if (app.live) {
                null
            } else {
                {
                    Spacer(Modifier.height(10.dp))
                    RowPill(
                        if (liveBusy) tr(R.string.apps_checking_play) else tr(R.string.apps_its_live),
                        PillKind.SOFT,
                        busy = liveBusy,
                        leading = Lucide.ArrowUpRight.mirrored(),
                        size = PillSize.SMALL,
                        touchTarget = false,
                        onClick = onLive,
                    )
                }
            },
    )
}
