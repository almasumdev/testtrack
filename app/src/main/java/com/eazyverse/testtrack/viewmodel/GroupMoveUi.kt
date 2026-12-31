package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.domain.MoveMoment
import com.eazyverse.testtrack.domain.needsMove
import com.eazyverse.testtrack.ui.AppEntry

/** A verified closed app still on an older group: what the move card on its page asks about. */
val AppEntry.needsGroupMove: Boolean get() = needsMove(verified, live, TesterGroups.isBehind(testerGroup))

/** One line of the dialog's app step. */
data class MoveApp(
    val app: AppEntry,
    val done: Boolean,
)

/** What the new testers group dialog shows. */
sealed interface GroupMoveUi {
    data object Hidden : GroupMoveUi

    /**
     * What is left to do. [apps] is empty before the switch and for somebody with no app to move.
     * [onOlder] here and below: on an older group too, so the dialog may speak of it.
     */
    data class Ask(
        val joinDone: Boolean,
        val apps: List<MoveApp>,
        val moment: MoveMoment,
        val onOlder: Boolean,
    ) : GroupMoveUi {
        /** The first app not moved yet: where "Open app page" goes. */
        val openAppId: String? get() = apps.firstOrNull { !it.done }?.app?.id
    }

    /** "Don't show again" was tapped and is not saved yet. [ask] says what would be silenced. */
    data class ConfirmStop(
        val ask: Ask,
    ) : GroupMoveUi

    /** Back from Google, asking the server. */
    data class Checking(
        val apps: List<MoveApp>,
        val moment: MoveMoment,
        val onOlder: Boolean,
    ) : GroupMoveUi

    data class NotFound(
        val account: String,
    ) : GroupMoveUi

    data object CouldNotCheck : GroupMoveUi

    /** Everything is done. Shown once. */
    data class Done(
        val apps: List<MoveApp>,
        val moment: MoveMoment,
        val onOlder: Boolean,
    ) : GroupMoveUi
}
