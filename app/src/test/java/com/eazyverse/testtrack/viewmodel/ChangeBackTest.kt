package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.RefusedAccountException
import com.eazyverse.testtrack.data.WrongPickException
import com.eazyverse.testtrack.data.refusePick
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.ApiSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/** Changing back: an answer that was lost may never be guessed at, on a signed-in phone or a signed-out one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ChangeBackTest {
    private val words = EnglishWords()
    private val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
    private val activity = Robolectric.buildActivity(Activity::class.java).get()
    private val until = Instant.parse("2027-01-15T12:00:00Z").toEpochMilli()
    private var now = Instant.parse("2027-01-05T12:00:00Z").toEpochMilli()

    private fun undoing(port: FakeAccount) = AccountUndoing(port, AccountSwitching(port), scope) { now }

    /** A phone still signed in with the new account, asked from the You page, with [picks] chosen in turn. */
    private fun fromYou(
        port: FakeAccount,
        vararg picks: String,
    ) = undoing(port).also {
        port.picks += picks.map(::google)
        it.ask(until)
        it.changeBack(activity)
    }

    /** A phone where signing in with the old account was just refused. */
    private fun fromSignIn(port: FakeAccount): AccountUndoing {
        AccountMoved.heard(movedNotice(OLD))
        return undoing(port).also {
            it.hold(google(OLD))
            it.changeBack(activity)
        }
    }

    private fun note(undoing: AccountUndoing) = (undoing.ui as MovedUi.CanChangeBack).note

    private fun FakeAccount.loseAll() = repeat(20) { undos += { lost() } }

    private fun FakeAccount.answer(answer: () -> com.eazyverse.testtrack.net.AccountTokens) {
        undos.clear()
        undos += answer
    }

    @Before fun start() {
        words.locale
        ApiSession.load(activity.applicationContext)
        AccountMoved.seen()
    }

    @After fun end() {
        scope.cancel()
        AccountMoved.seen()
    }

    @Test
    fun `it is changed back, and nothing is held after`() {
        val port = FakeAccount(NEW)
        port.answer { port.tokens() }
        val undoing = fromYou(port, OLD)
        assertEquals(MovedUi.ChangedBack(google(OLD).face()), undoing.ui)
        assertEquals(OLD, port.email)
        assertFalse(port.held)
        assertEquals("u1", port.undoBodies.single().userId)
    }

    @Test
    fun `a session that still stands means it was not changed back, and Google is left alone`() {
        val port = FakeAccount(NEW)
        port.loseAll()
        val undoing = fromYou(port, OLD)
        assertEquals(AccountNote.NoAnswer, note(undoing))
        assertFalse(port.held)
        port.answer { throw refused(409, "undo_over") }
        undoing.changeBack(activity)
        assertEquals(AccountNote.NotTheOldAccount, note(undoing))
        assertEquals(NEW, port.googleEmail)
        assertEquals(NEW, port.email)
        assertFalse("authenticate" in port.log)
    }

    @Test
    fun `a session that ended means it was, and the old account signs in`() {
        val port = FakeAccount(NEW)
        port.loseAll()
        val undoing = fromYou(port, OLD)
        port.me = { throw refused(401, "unauthenticated") }
        port.answer { throw refused(409, "undo_over") }
        undoing.changeBack(activity)
        assertTrue(undoing.ui is MovedUi.ChangedBack)
        assertEquals(OLD, port.email)
        assertFalse(port.held)
        // The one picked for the lost try was still in hand.
        assertEquals(1, port.log.count { it == "choose" })
    }

    @Test
    fun `no word on the session stays unknown`() {
        val port = FakeAccount(NEW)
        port.loseAll()
        val undoing = fromYou(port, OLD)
        port.me = { port.lost() }
        port.answer { throw refused(409, "undo_over") }
        undoing.changeBack(activity)
        assertEquals(AccountNote.NoAnswer, note(undoing))
        assertFalse("authenticate" in port.log)
    }

    @Test
    fun `an account other than the one the lost try was sent with is never signed in`() {
        val port = FakeAccount(NEW)
        port.loseAll()
        port.me = { throw refused(401, "unauthenticated") }
        val undoing = fromYou(port, OLD, "third@x.com")
        // Its proof ran out, so the next try asks Google again and another account is picked.
        port.answer { throw refused(403, "fresh_sign_in_needed") }
        port.undos += { throw refused(409, "undo_over") }
        undoing.changeBack(activity)
        assertEquals(AccountNote.NotTheOldAccount, note(undoing))
        assertFalse("authenticate" in port.log)
        assertFalse("google third@x.com" in port.log)
    }

    @Test
    fun `only undo_over can mean that it was done`() {
        val port = FakeAccount(NEW)
        port.loseAll()
        port.me = { throw refused(401, "unauthenticated") }
        val undoing = fromYou(port, OLD)
        port.answer { throw refused(429, "rate_limited", "limit.account_change") }
        undoing.changeBack(activity)
        assertEquals(AccountNote.Limited("said: rate_limited"), note(undoing))
        assertFalse("authenticate" in port.log)
    }

    @Test
    fun `a refused repeat inside one try is judged the same way`() {
        val port = FakeAccount(email = null, userId = null)
        port.undos += { port.lost() }
        port.undos += { throw refused(409, "undo_over") }
        val undoing = fromSignIn(port)
        assertTrue(undoing.ui is MovedUi.ChangedBack)
        assertEquals(OLD, port.email)
    }

    @Test
    fun `another TestTrack account behind the sign-in is signed out again`() {
        val port = FakeAccount(email = null, userId = null)
        port.undos += { port.lost() }
        port.undos += { throw refused(409, "undo_over") }
        port.signIn = { "u2" }
        val undoing = fromSignIn(port)
        assertEquals(AccountNote.Failed(), note(undoing))
        assertEquals("signed out", port.log.last())
        assertNull(port.email)
        // Which account it is about is still known, and Google is asked again.
        port.picks += google(OLD)
        port.answer { port.tokens() }
        undoing.changeBack(activity)
        assertEquals("u1", port.undoBodies.last().userId)
        assertEquals(1, port.log.count { it == "choose" })
    }

    @Test
    fun `the refused sign-in only proves the account it was for`() {
        val port = FakeAccount(email = null, userId = null)
        AccountMoved.heard(movedNotice(OLD))
        val undoing = undoing(port)
        undoing.hold(google("third@x.com"))
        port.picks += google(OLD)
        port.answer { port.tokens() }
        undoing.changeBack(activity)
        assertEquals(1, port.log.count { it == "choose" })
        assertEquals("proof-google-$OLD", port.undoBodies.single().idToken)
    }

    @Test
    fun `too late names the date only once it has passed`() {
        val port = FakeAccount(email = null, userId = null)
        port.answer { throw refused(409, "undo_over") }
        val undoing = fromSignIn(port)
        assertNull((undoing.ui as MovedUi.Over).undoUntil)
        undoing.dismiss()
        val late = FakeAccount(email = null, userId = null)
        late.answer {
            now = until
            throw refused(409, "undo_over")
        }
        assertEquals(until, (fromSignIn(late).ui as MovedUi.Over).undoUntil)
    }

    @Test
    fun `another pick for signing in is said, and signing in stays the thing to do`() {
        AccountMoved.heard(movedNotice(OLD, changedTo = NEW))
        val undoing = undoing(FakeAccount(null, null))
        undoing.notThatOne("third@x.com")
        assertEquals(AccountNote.WrongAccount("third@x.com", NEW), note(undoing))
        AccountMoved.heard(movedNotice(OLD, until = null, changedTo = NEW))
        undoing.notThatOne("third@x.com")
        assertEquals(AccountNote.WrongAccount("third@x.com", NEW), (undoing.ui as MovedUi.Over).note)
    }

    @Test
    fun `only the named address may be signed in`() {
        refusePick("New@x.com", never = null, only = NEW)
        refusePick("third@x.com", never = OLD, only = null)
        assertEquals("third@x.com", assertThrows(WrongPickException::class.java) { refusePick("third@x.com", null, NEW) }.chosen)
        assertThrows(WrongPickException::class.java) { refusePick(OLD, OLD, NEW) }
        assertThrows(RefusedAccountException::class.java) { refusePick(OLD, OLD, null) }
    }

    @Test
    fun `a signed-in phone asks for its lock first, a signed-out one does not`() {
        val undoing = undoing(FakeAccount(NEW))
        assertFalse(undoing.asksLock)
        undoing.ask(until)
        assertTrue(undoing.asksLock)
        AccountMoved.heard(movedNotice(OLD))
        assertFalse(undoing(FakeAccount(null, null)).asksLock)
    }

    @Test
    fun `nothing is sent until the lock was passed`() {
        shadowOf(activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        MovedAccount.dismiss()
        MovedAccount.ask(until)
        val vm = AuthViewModel()
        var asked = 0
        vm.changeBack(activity) { asked++ }
        vm.changeBack(activity) { asked++ }
        assertEquals(1, asked)
        assertFalse(MovedAccount.busy)
        vm.lockAnswered(activity, passed = false)
        assertFalse(MovedAccount.busy)
        // An answer nobody is waiting for, such as after the sheet was closed.
        vm.lockAnswered(activity, passed = true)
        assertFalse(MovedAccount.busy)
        MovedAccount.dismiss()
    }

    @Test
    fun `an undo refused outright signs nobody in`() {
        val port = FakeAccount(email = null, userId = null)
        port.answer { throw refused(409, "undo_over") }
        val undoing = fromSignIn(port)
        assertTrue(undoing.ui is MovedUi.Over)
        assertFalse("authenticate" in port.log)
    }

    @Test
    fun `another account's change is not the one meant`() {
        val port = FakeAccount(NEW)
        port.answer { throw refused(403, "wrong_account") }
        assertEquals(AccountNote.NotTheOldAccount, note(fromYou(port, "third@x.com")))
    }

    @Test
    fun `a refused proof asks Google once more, then says it took too long`() {
        val port = FakeAccount(email = null, userId = null)
        port.answer { throw refused(401, "unauthenticated") }
        port.undos += { throw refused(401, "unauthenticated") }
        port.picks += google(OLD)
        val undoing = fromSignIn(port)
        assertEquals(AccountNote.TookTooLong, note(undoing))
        assertEquals(1, port.log.count { it == "choose" })
        // Both are forgotten: the next try starts at Google.
        port.answer { port.tokens() }
        port.picks += google(OLD)
        undoing.changeBack(activity)
        assertEquals(2, port.log.count { it == "choose" })
        assertTrue(undoing.ui is MovedUi.ChangedBack)
    }

    @Test
    fun `from the You page it is over once the time is`() {
        val port = FakeAccount(NEW)
        port.answer { throw refused(409, "undo_over") }
        now = until
        assertTrue(fromYou(port, OLD).ui is MovedUi.Over)
    }

    @Test
    fun `a change made on this phone offers the new account first`() {
        AccountMoved.heard(movedNotice(OLD, changedTo = NEW))
        assertEquals(NEW, (undoing(FakeAccount(null, null)).ui as MovedUi.CanChangeBack).signInWith)
    }

    @Test
    fun `the account it was changed back from is told so`() {
        AccountMoved.heard(movedNotice(NEW, until = null, undone = true))
        assertEquals("ne***@x.com", (undoing(FakeAccount(null, null)).ui as MovedUi.Undone).backTo)
    }
}
