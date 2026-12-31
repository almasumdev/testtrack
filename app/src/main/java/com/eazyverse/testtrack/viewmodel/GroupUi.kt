package com.eazyverse.testtrack.viewmodel

/**
 * What the testers group sheet shows. One value, so the sheet is one window whose inside changes.
 *
 * A failed check is its own face and never a [Join] or a [StillOut]: telling somebody who joined
 * an hour ago that they are not in the group is the answer most likely to make them give up.
 */
sealed interface GroupUi {
    /** Asking the server, in front of an action that needs the group. */
    data object Checking : GroupUi

    /** Not in the group (or not known yet): the way to join. [opened] once the group page was opened. */
    data class Join(
        val opened: Boolean,
    ) : GroupUi

    /** The way to join is still up and a check is running behind it. */
    data object Rechecking : GroupUi

    /** The server said yes. The sheet shows it for a moment, then closes. */
    data object Joined : GroupUi

    /** Checked again after a no, and the answer was still no. */
    data object StillOut : GroupUi

    /** The server could not be asked. [retrying] while another try is running. */
    data class Failed(
        val reason: String,
        val retrying: Boolean = false,
        /** A dropped connection, not a message the server sent. */
        val offline: Boolean = false,
    ) : GroupUi
}
