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
) : SheetEdit(seat.signInChangesLeft) {
    private val before = signInDraft(seat.notes)

    /** An old note too long for the fields, shown as it is: what is saved replaces it. */
    val oldNote: String? = if (before == null) seat.notes else null

    /** What the crew has now, as the fields would write it. */
    private val had = before?.notes ?: seat.notes

    /** What the fields hold. The sheet of an app with no sign-in is opened to give one. */
    var draft by mutableStateOf(before?.takeIf { it.needed } ?: SignInDraft(needed = true))
        private set

    /** Something changed, and it is a sign-in the crew can use, or none. */
    override val changed: Boolean get() = draft.ready && draft.notes != had

    fun type(next: SignInDraft) {
        draft = next
        error = null
    }
}
