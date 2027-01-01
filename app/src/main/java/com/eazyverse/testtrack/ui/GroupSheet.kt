package com.eazyverse.testtrack.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.GroupAddresses
import com.eazyverse.testtrack.viewmodel.GroupUi
import com.eazyverse.testtrack.viewmodel.MembershipViewModel
import com.eazyverse.testtrack.viewmodel.installedFromPlay
import kotlinx.coroutines.delay
import mkit.ui.KitSwap
import java.net.URLEncoder

/** The one membership check for the whole app, whichever screen asks. */
@Composable
fun rememberMembership(): MembershipViewModel = viewModel(LocalContext.current.findActivity() as ComponentActivity)

/** How long the joined face stays, and how long its line takes to fill. */
internal const val GROUP_JOINED_MS = 1_200

/**
 * For going to Play about an app: its group is asked for first, unless the copy on the phone is
 * already from Play, which only somebody on that group could have got.
 */
internal fun MembershipViewModel.requireToInstall(
    context: Context,
    packageName: String,
    group: String,
    action: () -> Unit,
) = if (installedFromPlay(context, packageName)) action() else require(listOf(group), action)

/**
 * The testers group, in one sheet whose inside changes as the answer comes in.
 *
 * It used to be a window per state, so each change closed one window and opened the next. Now it
 * opens once in the sign-in sheet's frame, waits calmly behind the browser while the group page is
 * open and ends one of two ways: by itself a moment after a yes, or when somebody puts it away.
 *
 * Nothing locks it. Swipe, Back and a tap outside close it at any time, and closing forgets what
 * was waiting. A yes that arrives after that is kept on the phone and not shown. See
 * [MembershipViewModel].
 *
 * Which sheet is up and which face it wears live in the view model, not here. Going to the group
 * page takes the app away, and the dialog window under the sheet can report a dismiss while that
 * happens. Such a dismiss is not somebody's hand: the view model refuses it, and the sheet is
 * built again from the state it still holds, so the person comes back to the same face.
 */
@Composable
fun GroupSheet(vm: MembershipViewModel = rememberMembership()) {
    val ui = vm.ui ?: return
    // Asked for the new group people are moved to, it says so.
    val moving = vm.group == rememberGroupMove().target
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watcher =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> vm.paused()
                    Lifecycle.Event.ON_RESUME -> vm.returned()
                    else -> Unit
                }
            }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }
    // Signed in as somebody else than the sheet was opened for: it is about the wrong account.
    LaunchedEffect(vm.email) { vm.accountChanged() }
    // Set just before the sheet closes itself after a yes, so that close ends in proceed rather
    // than in close, which would forget whatever was waiting.
    var done by remember { mutableStateOf(false) }
    // Set when the sheet is closed from one of its own buttons, which is always a hand.
    var byButton by remember { mutableStateOf(false) }
    // Bumped when a dismiss was refused, so the sheet is built again and slides back in.
    var rebuilt by remember { mutableIntStateOf(0) }
    key(rebuilt) {
        GroupSheetFrame(
            ui,
            onDismiss = {
                when {
                    done -> vm.proceed()
                    byButton -> vm.close()
                    !vm.dismiss() -> rebuilt++
                }
            },
            moving = moving,
            footer = { close ->
                GroupSheetActions(
                    ui = ui,
                    onOpenGroup = {
                        val page = GroupAddresses.urlOf(vm.group)
                        if (page.isEmpty()) {
                            // No address to open: the check ends on the failed face, with Try again.
                            vm.check()
                        } else {
                            vm.openGroup()
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(groupLink(page, vm.email))))
                        }
                    },
                    onCheck = vm::check,
                    onClose = {
                        byButton = true
                        close {}
                    },
                )
            },
        ) { close ->
            LaunchedEffect(ui is GroupUi.Joined) {
                if (ui is GroupUi.Joined) {
                    // Only while the app is in front, so a yes that lands behind the browser is
                    // still on the sheet when the person is back.
                    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        delay(GROUP_JOINED_MS.toLong())
                        // A second group to join: the sheet stays and asks about that one.
                        if (vm.advance()) return@repeatOnLifecycle
                        done = true
                        close {}
                    }
                }
            }
            GroupSheetBody(
                ui = ui,
                email = vm.email,
                address = GroupAddresses.emailOf(vm.group),
                moving = moving,
            )
        }
    }
}

/** The sheet's frame: the sign-in sheet's, with the state's own title and tile. */
@Composable
internal fun GroupSheetFrame(
    ui: GroupUi,
    onDismiss: () -> Unit,
    moving: Boolean = false,
    footer: @Composable (close: (() -> Unit) -> Unit) -> Unit = {},
    content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    PickerSheet(
        title = groupTitle(ui, moving),
        onDismiss = onDismiss,
        leading = { GroupLead(ui) },
        titleLiveRegion = true,
        // Joined, there is nothing to press: the sheet goes by itself.
        footer = footer.takeIf { ui != GroupUi.Joined },
        content = content,
    )
}

/**
 * The group's page, opened on the account TestTrack is signed in as. Without it Google opens the
 * page on whichever of the phone's accounts it likes, and joining with the wrong one is the
 * commonest reason a check keeps saying no.
 */
internal fun groupLink(
    base: String,
    email: String,
): String = if (email.isBlank()) base else base + (if ('?' in base) "&" else "?") + "authuser=" + URLEncoder.encode(email, "UTF-8")

/** The sheet's title for a state; [moving] when it asks for the group people are being moved to. */
internal fun groupTitle(
    ui: GroupUi,
    moving: Boolean = false,
): String =
    when (ui) {
        GroupUi.Checking -> tr(R.string.sys_group_title_checking)
        is GroupUi.Join, GroupUi.Rechecking -> tr(if (moving) R.string.sys_move_title_join else R.string.sys_group_title_join)
        GroupUi.Joined -> tr(R.string.sys_group_title_joined)
        GroupUi.StillOut -> tr(R.string.sys_group_title_still_out)
        is GroupUi.Failed -> tr(R.string.sys_group_title_failed)
    }

/** What sits before the title: a toned tile, neutral until there is something to say. */
@Composable
internal fun GroupLead(ui: GroupUi) {
    when (ui) {
        GroupUi.Checking, is GroupUi.Join, GroupUi.Rechecking -> IconTile(Lucide.Users)
        GroupUi.Joined -> IconTile(Lucide.Check, tone = Tone.OK)
        GroupUi.StillOut -> IconTile(Lucide.Hourglass, tone = Tone.WARN)
        // A dropped connection reads as one; anything else is a message the server sent.
        is GroupUi.Failed ->
            IconTile(if (ui.offline) Lucide.WifiOff else Lucide.CircleAlert, danger = true)
    }
}

/**
 * The sheet's contents, given its state rather than holding it, so every face can be put in
 * front of a test. The title and tile are the frame's, from [groupTitle] and [GroupLead].
 * [address] names the group in every face, since two can be asked about one after the other.
 */
@Composable
fun GroupSheetBody(
    ui: GroupUi,
    email: String,
    address: String = "",
    moving: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = if (ui == GroupUi.Joined) 20.dp else 4.dp)) {
        // Crossed over rather than swapped, as in the sign-in sheet: the outgoing face goes first
        // and faster, the incoming one lifts a little, and the height follows. Keyed on the kind
        // of state so a change inside one kind does not play it again. The address goes with the
        // state, so a face on its way out keeps the group it was about.
        AnimatedContent(
            targetState = ui to address,
            contentKey = { it.first::class },
            // The sheet moves to the new height itself.
            transitionSpec = { faceSwap() using null },
            label = "group",
        ) { (state, about) ->
            // Its own Column: AnimatedContent lays its content out in a Box.
            Column { Face(state, email, about, moving) }
        }
    }
}

/** One face for the next in a window that stays: the old goes first and faster, the new lifts a little into place. */
internal fun <S> AnimatedContentTransitionScope<S>.faceSwap(): ContentTransform =
    (
        fadeIn(tween(durationMillis = 240, delayMillis = 70)) +
            slideInVertically(tween(durationMillis = 300, delayMillis = 110)) { it / 5 }
    ).togetherWith(fadeOut(tween(durationMillis = 150)))
        .using(SizeTransform(clip = false))

@Composable
private fun Face(
    state: GroupUi,
    email: String,
    address: String,
    moving: Boolean,
) {
    val t = Tt.colors
    when (state) {
        GroupUi.Checking -> {
            Why(tr(R.string.sys_group_checking_why))
            GroupAddress(address)
            Account(email, tr(R.string.sys_group_status_checking), t.text3, running = true)
        }

        is GroupUi.Join, GroupUi.Rechecking -> {
            val checking = state == GroupUi.Rechecking
            Why(tr(if (moving) R.string.sys_move_sheet_why else R.string.sys_group_join_why))
            GroupAddress(address)
            val status = if (checking) R.string.sys_group_status_checking else R.string.sys_group_status_out
            Account(email, tr(status), t.text3, running = checking)
            Spacer(Modifier.height(12.dp))
            GroupSteps(opened = checking || (state as? GroupUi.Join)?.opened == true)
        }

        GroupUi.Joined -> {
            Why(tr(R.string.sys_group_joined_why))
            GroupAddress(address)
            Account(email, tr(R.string.sys_group_status_in), t.ok, icon = Lucide.Check)
            Spacer(Modifier.height(14.dp))
            JoinedLine()
        }

        GroupUi.StillOut -> {
            Why(tr(R.string.sys_group_still_out_why))
            GroupAddress(address)
            Account(email, tr(R.string.sys_group_status_checked), t.warn)
            Spacer(Modifier.height(14.dp))
            GroupHints()
        }

        is GroupUi.Failed -> {
            Why(tr(R.string.common_join_sentences, state.reason, tr(R.string.sys_group_still_in)))
            GroupAddress(address)
            if (state.retrying) {
                Account(email, tr(R.string.sys_group_status_checking), t.text3, running = true)
            } else {
                Account(email, tr(R.string.sys_group_status_failed), t.bad, icon = Lucide.CircleAlert)
            }
        }
    }
}

/** What each face ends with, under the words that scroll: the thing to do, then the quiet way round it. */
@Composable
internal fun GroupSheetActions(
    ui: GroupUi,
    onOpenGroup: () -> Unit = {},
    onCheck: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    KitSwap(ui, Modifier.fillMaxWidth(), contentKey = { it::class }) { state ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (state) {
                GroupUi.Checking -> InlineAction(tr(R.string.sys_not_now), fullWidth = true, onClick = onClose)

                is GroupUi.Join, GroupUi.Rechecking -> {
                    val checking = state == GroupUi.Rechecking
                    if (checking) {
                        Primary(tr(R.string.sys_group_button_checking), busy = true, busyKeepsFill = true) {}
                    } else {
                        Primary(
                            tr(R.string.sys_group_open),
                            mark = rememberVectorPainter(Lucide.ExternalLink.mirrored()),
                            onClick = onOpenGroup,
                        )
                    }
                    InlineAction(tr(R.string.sys_group_already_joined), enabled = !checking, fullWidth = true, onClick = onCheck)
                }

                GroupUi.StillOut -> {
                    Primary(tr(R.string.sys_group_check_again), onClick = onCheck)
                    InlineAction(tr(R.string.sys_group_open_again), fullWidth = true, onClick = onOpenGroup)
                }

                is GroupUi.Failed -> {
                    if (state.retrying) {
                        Primary(tr(R.string.sys_group_button_checking), busy = true, busyKeepsFill = true) {}
                    } else {
                        Primary(tr(R.string.common_try_again), onClick = onCheck)
                    }
                    InlineAction(tr(R.string.sys_not_now), fullWidth = true, onClick = onClose)
                }

                GroupUi.Joined -> Unit
            }
        }
    }
}

/** The account row, 16 under the line above it. */
@Composable
private fun Account(
    email: String,
    status: String,
    tone: Color,
    icon: ImageVector? = null,
    running: Boolean = false,
) {
    Spacer(Modifier.height(16.dp))
    GroupAccountRow(email, status, tone, icon, running)
}

/** A thin determinate line that fills while the joined face is up, the time the sheet then waits. */
@Composable
private fun JoinedLine() {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fill.animateTo(1f, tween(GROUP_JOINED_MS, easing = LinearEasing)) }
    ThinBar(progress = { fill.value })
}
