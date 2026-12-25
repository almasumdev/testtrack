package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BellOff
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.viewmodel.NotifySwitch

/**
 * An opt-in tile above the crew tabs while a crew is running, never a launch or sign-in
 * requirement. Drawn only while notifications are off.
 *
 * While Android can still show its own dialog it says "Turn on". After that, and on Android 12 and
 * lower where there is no such dialog, it says "Settings". See [rememberTurnOnNotifications].
 */
@Composable
fun TestingNotifications(modifier: Modifier = Modifier) {
    val notify = rememberTurnOnNotifications()
    if (NotifySwitch.on) return
    if (notify.canAsk) {
        AskRow(
            tr(R.string.sys_remind_turn_on_title),
            tr(R.string.sys_remind_turn_on_why),
            notify.tap,
            modifier,
            icon = Lucide.Bell,
            trailing = { RowPill(tr(R.string.sys_remind_turn_on), PillKind.SOFT, touchTarget = false, onClick = notify.tap) },
        )
    } else {
        AskRow(
            tr(R.string.sys_remind_off_title),
            tr(R.string.sys_remind_off_why),
            notify.tap,
            modifier,
            icon = Lucide.BellOff,
            trailing = { RowPill(tr(R.string.sys_remind_settings), PillKind.GHOST, touchTarget = false, onClick = notify.tap) },
        )
    }
}
