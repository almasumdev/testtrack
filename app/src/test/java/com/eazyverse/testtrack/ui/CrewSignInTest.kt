package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.viewmodel.RequestNoteEdit
import com.eazyverse.testtrack.viewmodel.SeatSignInEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrewSignInTest {
    @Test
    fun aSignInReadsBackAsItWasWritten() {
        val notes = signInNotes(" test@example.com ", "hunter2", "Code is 1234\nthen tap Skip")
        assertEquals(SignIn("test@example.com", "hunter2", "Code is 1234\nthen tap Skip"), readSignIn(notes))
    }

    @Test
    fun emptyPartsAreLeftOut() {
        assertEquals("Password: pw", signInNotes("", "pw", " "))
        assertEquals(SignIn("", "pw", ""), readSignIn("Password: pw"))
    }

    @Test
    fun theLongestSignInStillFitsTheSeatNote() {
        val notes = signInNotes("u".repeat(500), "p".repeat(500), "a".repeat(500))
        assertTrue(notes.length <= 280)
    }

    @Test
    fun aNoteWrittenAnyOtherWayIsNotReadAsASignIn() {
        assertNull(readSignIn("Test account: demo@example.com / demo"))
        assertNull(readSignIn("Also: only instructions"))
        assertNull(readSignIn("Username: a\nsomething else"))
    }

    @Test
    fun aSignInComesBackIntoTheFieldsItWasTypedIn() {
        val draft = SignInDraft(true, "test@example.com", "budget-demo", "Tap Skip")
        assertEquals(draft, signInDraft(draft.notes))
        assertEquals(SignInDraft(true, also = "Tap Skip"), signInDraft(SignInDraft(true, also = "Tap Skip").notes))
        assertEquals(SignInDraft(), signInDraft(" "))
    }

    @Test
    fun anOldNoteIsKeptWholeOrShownNeverCut() {
        val old = "Test account: demo@example.com / demo"
        assertEquals(SignInDraft(true, also = old), signInDraft(old))
        val long = "Open the menu. ".repeat(10).trim()
        assertNull(signInDraft(long))
        assertNull(signInDraft("Username: " + "u".repeat(SIGN_IN_USER_MAX + 1) + "\nPassword: demo"))
        assertEquals(long, SeatSignInEdit(seat(long)).oldNote)
        assertEquals("Tap Skip", plainNote("Also: Tap Skip"))
    }

    @Test
    fun saveWaitsForAChangeTheCrewCanUse() {
        val edit = SeatSignInEdit(seat(signInNotes("test@example.com", "budget-demo", "")))
        assertFalse(edit.canSave)
        edit.type(edit.draft.copy(password = ""))
        assertFalse(edit.canSave)
        edit.type(edit.draft.copy(password = "budget-new"))
        assertTrue(edit.canSave)
        edit.type(edit.draft.copy(needed = false))
        assertTrue(edit.canSave)
        assertEquals("", edit.draft.notes)

        val none = SeatSignInEdit(seat(""))
        assertFalse(none.canSave)
        val old = SeatSignInEdit(seat("x".repeat(200)))
        assertFalse(old.canSave)
        old.type(old.draft.copy(needed = false))
        assertTrue(old.canSave)
    }

    @Test
    fun aRequestsNoteSavesOnlyAChangeAndStopsAtTheLimit() {
        val edit = RequestNoteEdit(Request("r1", "Pocket Budget", ask = "Try the monthly total", askChangesLeft = 1))
        assertFalse(edit.canSave)
        edit.type("Try the monthly total ")
        assertFalse(edit.canSave)
        edit.type("x".repeat(300))
        assertEquals(FeedRules.ASK_MAX, edit.text.length)
        assertTrue(edit.canSave)
        edit.type("")
        assertTrue(edit.canSave)
        assertEquals("", Request("r2", "Pocket Budget", ask = GENERAL_ASK).testersNote)
    }

    @Test
    fun addAsksForTheSignInAtOnce() {
        val edit = SeatSignInEdit(seat(""))
        assertTrue(edit.draft.needed)
        edit.type(edit.draft.copy(username = "test@example.com"))
        assertFalse(edit.canSave)
        edit.type(edit.draft.copy(password = "budget-demo"))
        assertTrue(edit.canSave)
        edit.type(edit.draft.copy(needed = false))
        assertFalse(edit.canSave)
    }

    @Test
    fun aTappedNoteOpensTheSheetItsRowWould() {
        val mine = seat("")
        val other = CrewSeat("s2", "Sample App", "Kenji", state = SeatState.CONFIRMED)
        val lobby = Crew("c1", "Crew 63", CrewPhase.LOBBY, seats = listOf(mine, other))
        assertEquals(SheetKind.INSTALL, rowSheetOf(lobby, "s2")?.kind)
        assertNull(rowSheetOf(lobby, "s1"))
        assertNull(rowSheetOf(lobby, "gone"))

        val app = CrewApp("s2", "Sample App", "com.example.sample", "Kenji", "Crew 63", day = 6)
        val run = lobby.copy(phase = CrewPhase.RUN, day = 6, apps = listOf(app))
        assertEquals(RowSheet(other, SheetKind.TONIGHT, app), rowSheetOf(run, "s2"))
        assertEquals(SheetKind.DONE, rowSheetOf(run.copy(apps = listOf(app.copy(done = true))), "s2")?.kind)
        assertNull(rowSheetOf(run.copy(apps = emptyList()), "s2"))
    }

    private fun seat(notes: String) = CrewSeat("s1", "Pocket Budget", "Lina", notes = notes, mine = true)
}
