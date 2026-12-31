package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.MoveMoment
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.GroupMoveUi
import com.eazyverse.testtrack.viewmodel.MoveApp
import kotlinx.coroutines.delay

/*
 * The new testers group dialog: what is left to do, one face at a time in one window. Which face is
 * up lives in GroupMoveViewModel; nothing here decides anything. Its place on the main screen, and
 * the marks that stay after it, are in GroupMoveHost.kt.
 */

/** What the dialog's buttons do, and what Back and a tap outside do ([onDismiss]). */
internal class GroupMoveActions(
    val onJoin: () -> Unit = {},
    val onOpenApp: () -> Unit = {},
    val onLater: () -> Unit = {},
    /** "Don't show again", which asks first. */
    val onHide: () -> Unit = {},
    /** "Stop showing", the answer to that. */
    val onStop: () -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** The dialog's faces. The check runs on the steps it is about, so going to it moves nothing. */
private enum class MoveFace { STEPS, STOP, OUT, OFFLINE, DONE }

private val GroupMoveUi.face: MoveFace?
    get() =
        when (this) {
            GroupMoveUi.Hidden -> null
            is GroupMoveUi.Ask, is GroupMoveUi.Checking -> MoveFace.STEPS
            is GroupMoveUi.ConfirmStop -> MoveFace.STOP
            is GroupMoveUi.NotFound -> MoveFace.OUT
            GroupMoveUi.CouldNotCheck -> MoveFace.OFFLINE
            is GroupMoveUi.Done -> MoveFace.DONE
        }

/** How long a face that took another's place takes no taps, a little over the swap: the second tap of two lands on nothing. */
private const val FACE_SETTLE_MS = 420L

/** At most this many apps are listed by name. */
private const val APPS_LISTED = 3

@Composable
internal fun GroupMoveDialog(
    ui: GroupMoveUi,
    actions: GroupMoveActions,
) {
    val face = ui.face ?: return
    // The face it opens on takes taps at once.
    var settled by remember { mutableStateOf<MoveFace?>(face) }
    LaunchedEffect(face) {
        if (settled == face) return@LaunchedEffect
        settled = null
        delay(FACE_SETTLE_MS)
        settled = face
    }

    fun act(run: () -> Unit): () -> Unit = { if (settled == face) run() }
    val held =
        GroupMoveActions(
            onJoin = act(actions.onJoin),
            onOpenApp = act(actions.onOpenApp),
            onLater = act(actions.onLater),
            onHide = act(actions.onHide),
            onStop = act(actions.onStop),
            onCheckAgain = act(actions.onCheckAgain),
        )
    AskFrame(onDismiss = act(actions.onDismiss), looking = ui is GroupMoveUi.Checking) {
        AnimatedContent(ui, contentKey = { it.face }, transitionSpec = { faceSwap() }, label = "group-move") { state ->
            // Its own Column: AnimatedContent lays its content out in a Box.
            Column {
                when (state) {
                    GroupMoveUi.Hidden -> Unit
                    is GroupMoveUi.Ask -> StepsFace(state, checking = false, held)
                    is GroupMoveUi.Checking ->
                        StepsFace(GroupMoveUi.Ask(joinDone = false, state.apps, state.moment, state.onOlder), checking = true, held)
                    is GroupMoveUi.ConfirmStop -> StopFace(state.ask, held)
                    is GroupMoveUi.NotFound -> OutFace(state.account, held)
                    GroupMoveUi.CouldNotCheck -> OfflineFace(held)
                    is GroupMoveUi.Done -> DoneFace(state, held)
                }
            }
        }
    }
}

/** The apps not moved yet. */
private val List<MoveApp>.left: List<MoveApp> get() = filter { !it.done }

private val MoveApp.name: String get() = app.name.isolated()

/** What is left, step by step, and while [checking] the first of them being looked at. */
@Composable
private fun ColumnScope.StepsFace(
    ask: GroupMoveUi.Ask,
    checking: Boolean,
    actions: GroupMoveActions,
) {
    val left = ask.apps.left
    AskFace(
        title =
            tr(
                when {
                    !ask.joinDone -> R.string.sys_move_title_join
                    ask.apps.size > 1 -> R.string.sys_move_title_apps
                    else -> R.string.sys_move_title_app
                },
            ),
        mark = { StatusChip(tr(R.string.sys_move_mark), Tone.WARN, Lucide.TriangleAlert, size = ChipSize.FACT) },
        opening =
            when {
                ask.joinDone && left.size > 1 -> trn(R.plurals.sys_move_lead_apps, left.size)
                ask.joinDone -> tr(R.string.sys_move_lead_app, left.firstOrNull()?.name.orEmpty())
                left.size > 1 -> trn(R.plurals.sys_move_lead_both_apps, left.size)
                left.size == 1 -> tr(R.string.sys_move_lead_both, left.single().name)
                else -> joinLead(ask.moment)
            },
        // With one thing to do, the lead has said it all.
        body = if (ask.joinDone || ask.apps.isEmpty()) null else tr(R.string.sys_move_why),
        confirm =
            when {
                checking -> null
                ask.joinDone -> openApp(left)
                else -> tr(R.string.sys_move_join)
            },
        onConfirm = if (ask.joinDone) actions.onOpenApp else actions.onJoin,
        dismiss = tr(R.string.sys_move_later),
        onDismiss = actions.onLater,
        alt = if (checking) null else tr(R.string.sys_move_hide),
        altQuiet = true,
        onAlt = actions.onHide,
    ) {
        val join =
            when {
                checking -> StepState.CHECKING
                ask.joinDone -> StepState.DONE
                else -> StepState.TODO
            }
        MoveSteps(join, ask.apps, ask.onOlder)
    }
}

/** The button to the first of the apps [left], which is the one it opens. */
private fun openApp(left: List<MoveApp>): String = tr(R.string.sys_move_open_app, left.firstOrNull()?.name.orEmpty())

private fun joinLead(moment: MoveMoment): String =
    tr(if (moment == MoveMoment.BEFORE) R.string.sys_move_lead_soon else R.string.sys_move_lead_now)

/**
 * Joining, then adding the group to the apps when there are any, then for somebody [onOlder] what not
 * to do yet. Joining alone is not numbered.
 */
@Composable
private fun MoveSteps(
    join: StepState,
    apps: List<MoveApp>,
    onOlder: Boolean,
) {
    val joined = join == StepState.DONE
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepRow(
            if (apps.isEmpty()) null else 1,
            tr(R.string.sys_move_step_join),
            now = !joined,
            state = join,
            sub = if (joined) null else tr(R.string.sys_move_step_join_note),
        )
        if (apps.isNotEmpty()) AppsStep(apps, now = joined)
    }
    if (!onOlder) return
    // The how-to under the last step brings room of its own.
    val howTo = joined && apps.left.isNotEmpty()
    IconLine(
        Lucide.Info,
        Tt.colors.accentInk,
        AnnotatedString(tr(R.string.sys_move_stay)),
        TextStyles.DialogBody,
        Tt.colors.text2,
        Modifier.padding(top = if (howTo) 4.dp else 14.dp),
        iconSize = 15.dp,
    )
}

/** The owner's step. Once it is the one to do it brings the address and the how-to with it. */
@Composable
private fun AppsStep(
    apps: List<MoveApp>,
    now: Boolean,
) {
    val allDone = apps.left.isEmpty()
    val several = apps.size > 1
    StepRow(
        2,
        if (several) trn(R.plurals.sys_move_step_apps, apps.size) else tr(R.string.sys_move_step_app, apps.first().name),
        now = now,
        state = if (allDone) StepState.DONE else StepState.TODO,
        sub =
            when {
                allDone -> null
                !now -> tr(R.string.sys_move_step_app_note)
                several -> tr(R.string.sys_move_step_apps_verify)
                else -> tr(R.string.sys_move_step_app_verify)
            },
    ) {
        if (allDone) return@StepRow
        if (several) {
            // Cut short, the ones still to do come first.
            val order = if (apps.size > APPS_LISTED) apps.sortedBy { it.done } else apps
            order.take(APPS_LISTED).forEach { MoveAppLine(it, now) }
            val more = apps.size - APPS_LISTED
            if (more > 0) {
                Text(
                    trn(R.plurals.sys_move_more_apps, more),
                    Modifier.padding(top = 6.dp),
                    style = TextStyles.DialogNote,
                    color = Tt.colors.text3,
                )
            }
        }
    }
    if (allDone || !now) return
    // Under the step rather than in it: the address needs the dialog's whole width.
    Column {
        SeatAddressRow()
        GroupHowToLink()
    }
}

@Composable
private fun MoveAppLine(
    line: MoveApp,
    now: Boolean,
) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        AppMark(line.app.pkg, line.app.name, line.app.icon, size = AppIconSize.Line, ownIcon = true)
        Spacer(Modifier.width(10.dp))
        Text(line.name, Modifier.weight(1f), style = MoveAppName, color = Tt.colors.text)
        Spacer(Modifier.width(10.dp))
        StepStateLabel(if (line.done) StepState.DONE else StepState.TODO, now)
    }
}

private val MoveAppName = tileStyle(14f, 18f, FontWeight.SemiBold)

/** "Stop showing this?": what goes without it, and how to do it later. */
@Composable
private fun ColumnScope.StopFace(
    ask: GroupMoveUi.Ask,
    actions: GroupMoveActions,
) {
    val left = ask.apps.left
    val toJoin = !ask.joinDone
    val appsLine =
        when (left.size) {
            0 -> null
            1 -> tr(R.string.sys_move_stop_app, left.single().name)
            else -> trn(R.plurals.sys_move_stop_apps, left.size)
        }
    AskFace(
        title = tr(R.string.sys_move_stop_title),
        // Both undone: joining first, then what the apps go without.
        opening =
            when {
                !toJoin -> appsLine
                ask.moment == MoveMoment.BEFORE -> tr(R.string.sys_move_stop_soon)
                else -> tr(R.string.sys_move_lead_now)
            },
        body = appsLine.takeIf { toJoin },
        note =
            tr(
                when {
                    !toJoin -> R.string.sys_move_stop_note_add
                    left.isEmpty() -> R.string.sys_move_stop_note_join
                    else -> R.string.sys_move_stop_note_both
                },
            ),
        confirm = if (toJoin) tr(R.string.sys_move_join) else openApp(left),
        onConfirm = if (toJoin) actions.onJoin else actions.onOpenApp,
        dismiss = tr(R.string.sys_move_stop),
        onDismiss = actions.onStop,
    ) {
        Text(
            tr(
                when {
                    !toJoin -> R.string.sys_move_stop_add_later
                    left.isEmpty() -> R.string.sys_move_stop_join_later
                    else -> R.string.sys_move_stop_both_later
                },
            ),
            style = TextStyles.DialogBody,
            fontWeight = FontWeight.SemiBold,
            color = Tt.colors.text,
        )
        Spacer(Modifier.height(8.dp))
        DialogSteps(
            buildList {
                if (toJoin) {
                    add(strong(R.string.sys_move_stop_open_you))
                    add(strong(R.string.sys_move_stop_tap_join))
                }
                if (left.isNotEmpty()) {
                    add(strong(R.string.sys_move_stop_open_apps))
                    add(
                        if (left.size == 1) {
                            strong(R.string.sys_move_stop_tap_app, left.single().name)
                        } else {
                            strong(R.string.sys_move_stop_tap_apps)
                        },
                    )
                }
            },
        )
    }
}

/** Google's group does not have this account. */
@Composable
private fun ColumnScope.OutFace(
    account: String,
    actions: GroupMoveActions,
) = AskFace(
    title = tr(R.string.sys_move_out_title),
    icon = Lucide.Hourglass,
    tone = Tone.WARN,
    body = tr(R.string.sys_move_out_line),
    note = tr(R.string.sys_move_out_note),
    confirm = tr(R.string.sys_group_check_again),
    onConfirm = actions.onCheckAgain,
    dismiss = tr(R.string.sys_move_later),
    onDismiss = actions.onLater,
    alt = tr(R.string.sys_move_join_again),
    onAlt = actions.onJoin,
) {
    GroupAccountRow(account, tr(R.string.sys_group_status_out), Tt.colors.text3, icon = null, running = false)
}

@Composable
private fun ColumnScope.OfflineFace(actions: GroupMoveActions) =
    AskFace(
        title = tr(R.string.sys_group_title_failed),
        icon = Lucide.WifiOff,
        tone = Tone.WARN,
        body = tr(R.string.sys_move_offline_line),
        confirm = tr(R.string.common_try_again),
        onConfirm = actions.onCheckAgain,
        dismiss = tr(R.string.sys_move_later),
        onDismiss = actions.onLater,
    )

@Composable
private fun ColumnScope.DoneFace(
    done: GroupMoveUi.Done,
    actions: GroupMoveActions,
) = AskFace(
    title = tr(R.string.sys_move_done_title),
    icon = Lucide.CircleCheck,
    tone = Tone.OK,
    body =
        when (done.apps.size) {
            0 -> tr(R.string.sys_move_done_line)
            1 -> tr(R.string.sys_move_done_app, done.apps.single().name)
            else -> trn(R.plurals.sys_move_done_apps, done.apps.size)
        },
    confirm = tr(R.string.sys_ok),
    onConfirm = actions.onLater,
    dismiss = null,
    onDismiss = actions.onLater,
) {
    MoveSteps(StepState.DONE, done.apps, done.onOlder)
}

private val PreviewApps =
    listOf(
        MoveApp(AppEntry("a1", "com.example.daily", "Daily Tasks", verifiedBy = "play"), done = false),
    )

@Preview(name = "Tester, 360dp", widthDp = 360, heightDp = 800)
@Composable
private fun MoveAskPreview() =
    TestTrackTheme(darkTheme = false) {
        GroupMoveDialog(GroupMoveUi.Ask(joinDone = false, emptyList(), MoveMoment.BEFORE, onOlder = false), GroupMoveActions())
    }

@Preview(name = "Owner, font 1.5", widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
private fun MoveOwnerPreview() =
    TestTrackTheme(darkTheme = false) {
        GroupMoveDialog(GroupMoveUi.Ask(joinDone = false, PreviewApps, MoveMoment.AFTER, onOlder = true), GroupMoveActions())
    }

@Preview(name = "App left, dark", widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MoveAppLeftPreview() =
    TestTrackTheme(darkTheme = true) {
        GroupMoveDialog(GroupMoveUi.Ask(joinDone = true, PreviewApps, MoveMoment.AFTER, onOlder = true), GroupMoveActions())
    }
