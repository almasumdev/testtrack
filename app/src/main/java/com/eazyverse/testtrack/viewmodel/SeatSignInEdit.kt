package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.SignInDraft
import com.eazyverse.testtrack.ui.signInDraft

/** The owner's change to the sign-in their crew uses for [seat], from the sheet opening to the server having it. */
class SeatSignInEdit(
    val seat: CrewSeat,
) {
    private val before = signInDraft(seat.notes)

    /** An old note too long for the fields, shown as it is: what is saved replaces it. */
    val oldNote: String? = if (before == null) seat.notes else null

    /** What the crew has now, as the fields would write it. */
    private val had = before?.notes ?: seat.notes

    /** What the fields hold. */
    var draft by mutableStateOf(before ?: SignInDraft(needed = true))
        private set

    /** Why the last save did not happen; it goes once something is changed. */
    var error by mutableStateOf<String?>(null)
        internal set

    /** The server has it: the sheet can close. */
    var saved by mutableStateOf(false)
        internal set

    /** Something changed, and it is a sign-in the crew can use, or none. */
    val canSave: Boolean get() = !saved && draft.ready && draft.notes != had

    fun type(next: SignInDraft) {
        draft = next
        error = null
    }
}
