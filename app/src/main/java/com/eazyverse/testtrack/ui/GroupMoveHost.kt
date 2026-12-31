package com.eazyverse.testtrack.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.GroupMoveUi
import com.eazyverse.testtrack.viewmodel.GroupMoveViewModel
import kotlinx.coroutines.delay

/** The one model of the move to the new testers group, whichever screen asks. */
@Composable
internal fun rememberGroupMove(): GroupMoveViewModel = viewModel(LocalContext.current.findActivity() as ComponentActivity)

/** The same for the main screen, which hands it the two models its facts come from. */
@Composable
internal fun rememberGroupMove(apps: AppsViewModel): GroupMoveViewModel {
    val context = LocalContext.current
    val membership = rememberMembership()
    val move = rememberGroupMove()
    SideEffect { move.attach(context, membership, apps) }
    return move
}

/** The page has to be clear this long, so the dialog never slips in between one sheet and the next. */
private const val CLEAR_MS = 300L

/**
 * The dialog on the main screen. It waits for its turn: [free] is false while the main screen has a
 * question of its own up or this app open has brought something else, and any other dialog, sheet, menu or Android prompt is a window of its own,
 * so the page under it is not focused. Once up it stays until it is answered.
 */
@Composable
internal fun GroupMoveHost(
    move: GroupMoveViewModel,
    free: Boolean,
    onOpenApp: (String) -> Unit,
    /** It is up, on every composition while it is: what the app has brought in this open. */
    onShown: () -> Unit = {},
) {
    val wanted = free && move.ui != GroupMoveUi.Hidden
    val clear = LocalWindowInfo.current.isWindowFocused
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wanted, clear) {
        if (!wanted) {
            open = false
        } else if (clear && !open) {
            delay(CLEAR_MS)
            open = true
        }
    }
    if (!open || !wanted) return
    SideEffect(onShown)
    GroupMoveDialog(
        move.ui,
        GroupMoveActions(
            onJoin = move::join,
            onOpenApp = { move.openApp()?.let(onOpenApp) },
            onLater = move::later,
            onHide = move::ask,
            onStop = move::confirmStop,
            onCheckAgain = move::checkAgain,
            onDismiss = move::dismiss,
        ),
    )
}

/** The tabs with an amber mark: You while the group is to be joined, My apps while an app is to be moved. */
internal fun GroupMoveViewModel.alerts(): Set<MainTab> =
    buildSet {
        if (joinNeeded) add(MainTab.PROFILE)
        if (appsToMove.isNotEmpty()) add(MainTab.APPS)
    }
