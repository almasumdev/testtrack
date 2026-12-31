package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Something testers were given that its owner is changing in a sheet, until the server has it. */
abstract class SheetEdit(
    /** How often it can still be changed today; null when the server does not say. */
    val left: Int?,
) {
    /** Changed as often as today allows: shown, not editable. */
    val locked: Boolean = left != null && left <= 0

    /** Why the last save did not happen; it goes once something is changed. */
    var error by mutableStateOf<String?>(null)
        internal set

    /** The server has it: the sheet can close. */
    var saved by mutableStateOf(false)
        internal set

    /** What is typed is a change worth sending. */
    protected abstract val changed: Boolean

    val canSave: Boolean get() = !locked && !saved && changed
}
