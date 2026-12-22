package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BellOff
import com.composables.icons.lucide.Lucide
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
            "Turn on reminders",
            "When apps are left at 8 pm",
            notify.tap,
            modifier,
            icon = Lucide.Bell,
            trailing = { RowPill("Turn on", PillKind.SOFT, touchTarget = false, onClick = notify.tap) },
        )
    } else {
        AskRow(
            "Reminders are off",
            "Off in Android settings",
            notify.tap,
            modifier,
            icon = Lucide.BellOff,
            trailing = { RowPill("Settings", PillKind.GHOST, touchTarget = false, onClick = notify.tap) },
        )
    }
}
