package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.app.Application
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.domain.FixedAccount
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.net.ApiSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** The change itself where its answer is lost, what the next start makes of it, and how long it is waited for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccountChangeFlowTest {
    private val words = EnglishWords()
    private val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
    private val activity = Robolectric.buildActivity(Activity::class.java).get()
    private val context = activity.applicationContext
    private val port = FakeAccount()
    private val switch = AccountSwitching(port)
    private val vm = AccountChangeViewModel(port, switch, scope, scope)

    @Before fun start() {
        words.locale
        ApiSession.load(context)
        AccountMoved.seen()
        AccountChangeStore.end(context)
    }

    @After fun end() {
        scope.cancel()
        AccountMoved.seen()
        AccountChangeStore.end(context)
    }

    private fun next() = vm.next(activity) { error("no lock on this phone") }

    /** Both accounts picked and checked, up to the last look. */
    private fun reviewed() {
        port.picks += listOf(google(OLD), google(NEW))
        vm.start(context)
        next()
        next()
        assertTrue(vm.ui is AccountChangeUi.Review)
    }

    /** The change sent, with no answer to any try. */
    private fun lostAll() {
        repeat(20) { port.changes += { port.lost() } }
        port.me = { port.lost() }
        next()
        port.changes.clear()
        assertEquals(AccountNote.NoAnswer, (vm.ui as AccountChangeUi.Review).note)
    }

    private fun note() = (vm.ui as AccountChangeUi.Review).note

    // ------------------------------------------------------------------ a refusal after a lost answer

    @Test
    fun `wrong_account after a lost answer means it was changed`() {
        reviewed()
        port.changes += { port.lost() }
        port.changes += { throw refused(403, "wrong_account") }
        next()
        assertEquals(NEW, (vm.ui as AccountChangeUi.Done).account.email)
        assertEquals(NEW, port.email)
        assertFalse(port.held)
        assertNull(AccountChangeStore.pending(context))
    }

    @Test
    fun `it is not Done when the new account opens another TestTrack account`() {
        reviewed()
        port.changes += { port.lost() }
        port.changes += { throw refused(403, "wrong_account") }
        port.signIn = { "u2" }
        next()
        assertEquals(AccountNote.Failed(), note())
        assertEquals("signed out", port.log.last())
    }

    @Test
    fun `a refusal that only an unchanged account gets lets go and is shown`() {
        for (code in listOf("account_in_use", "account_change_wait", "account_fixed")) {
            val port = FakeAccount()
            val vm = AccountChangeViewModel(port, AccountSwitching(port), scope, scope)
            port.picks += listOf(google(OLD), google(NEW))
            vm.start(context)
            repeat(2) { vm.next(activity) {} }
            port.changes += { port.lost() }
            port.changes += { throw refused(409, code) }
            // Not asked: the refusal is enough.
            port.me = { error("not needed") }
            vm.next(activity) {}
            val expected =
                when (code) {
                    "account_in_use" -> AccountChangeUi.Choose::class
                    "account_change_wait" -> AccountChangeUi.TooSoon::class
                    else -> AccountChangeUi.NotPossible::class
                }
            assertEquals(code, expected, vm.ui!!::class)
            assertFalse(code, port.held)
            // The lost one may be made yet, and is then this phone's own.
            assertEquals(code, true, AccountChangeStore.pending(context)?.told)
            assertEquals(code, NEW, AccountChangeStore.answered(context, OLD))
        }
    }

    @Test
    fun `an account that can't be changed says whose it is, as the page opens and when refused`() {
        val reasons =
            mapOf(
                "super_admin" to FixedAccount.SUPER_ADMIN,
                "staff" to FixedAccount.TEAM,
                "banned" to FixedAccount.GENERAL,
                "something_new" to FixedAccount.GENERAL,
            )
        for ((reason, whose) in reasons) {
            val opened = FakeAccount()
            opened.profile = { fixedProfile(reason) }
            val page = AccountChangeViewModel(opened, AccountSwitching(opened), scope, scope)
            page.start(context)
            assertEquals(reason, AccountChangeUi.NotPossible(whose), page.ui)

            val port = FakeAccount()
            val vm = AccountChangeViewModel(port, AccountSwitching(port), scope, scope)
            port.picks += listOf(google(OLD), google(NEW))
            vm.start(context)
            repeat(2) { vm.next(activity) {} }
            port.changes += { throw refused(403, "account_fixed", details = mapOf("reason" to reason)) }
            vm.next(activity) {}
            assertEquals(reason, AccountChangeUi.NotPossible(whose), vm.ui)
        }
    }

    private fun fixedProfile(reason: String) =
        ApiProfile(
            id = "u1",
            email = OLD,
            displayName = "Sam",
            timezone = "Asia/Dhaka",
            tix = 0,
            opens = 0,
            reviews = 0,
            points = 0,
            place = 0,
            crewsRunning = 0,
            crewsFinished = 0,
            joinedAt = "2026-09-01T00:00:00Z",
            accountFixed = reason,
        )

    @Test
    fun `a first try that is refused leaves nothing pending`() {
        reviewed()
        port.changes += { throw refused(409, "account_in_use") }
        next()
        assertNull(AccountChangeStore.pending(context))
    }

    @Test
    fun `told that it was not changed, the next look says nothing and ends it`() {
        AccountChangeStore.begin(context, AccountChangeStore.Pending("u1", OLD, NEW))
        runBlocking { switch.settle(context) }
        assertEquals(Settled.NOT_CHANGED to NEW, switch.takeNews())
        assertEquals(true, AccountChangeStore.pending(context)?.told)
        runBlocking { switch.settle(context) }
        assertNull(switch.takeNews())
        assertNull(AccountChangeStore.pending(context))
    }

    @Test
    fun `made after all, the next look finds it`() {
        AccountChangeStore.begin(context, AccountChangeStore.Pending("u1", OLD, NEW, told = true))
        port.me = { WhoAmI("u1", NEW) }
        runBlocking { switch.settle(context) }
        assertEquals(Settled.CHANGED to NEW, switch.takeNews())
        assertEquals(NEW, port.email)
    }

    @Test
    fun `Google leading to another account than the one being changed is signed out`() {
        AccountChangeStore.begin(context, AccountChangeStore.Pending("u1", OLD, NEW))
        port.alive = false
        port.ensured = {
            port.userId = "u2"
            true
        }
        runBlocking { switch.settle(context) }
        assertEquals("signed out", port.log.last())
        assertEquals(Settled.SIGNED_OUT to NEW, switch.takeNews())
        assertNull(AccountChangeStore.pending(context))
    }

    @Test
    fun `a sign-in that fails does not leave Google on an address the app is not on`() {
        port.signIn = { port.lost() }
        val end = runCatching { runBlocking { switch.signIn(context, google(NEW), "u1") } }
        assertTrue(end.isFailure)
        assertNull(port.googleEmail)
        assertEquals(OLD, port.email)
    }

    @Test
    fun `wrong_account to a first try is only a refusal`() {
        reviewed()
        port.changes += { throw refused(403, "wrong_account") }
        next()
        assertTrue(note() is AccountNote.Failed)
        assertFalse("authenticate" in port.log)
    }

    @Test
    fun `the day's limit leaves nothing to try again`() {
        reviewed()
        port.changes += { throw refused(429, "rate_limited", "limit.account_change") }
        next()
        assertEquals(AccountNote.Limited("said: rate_limited"), note())
    }

    @Test
    fun `a refused proof starts over at the first account`() {
        reviewed()
        port.changes += { throw refused(401, "unauthenticated") }
        next()
        assertEquals(AccountNote.TookTooLong, (vm.ui as AccountChangeUi.Confirm).note)
    }

    // ------------------------------------------------------------------ the outcome unknown

    @Test
    fun `try again asks what happened and does not send it again`() {
        reviewed()
        lostAll()
        assertTrue(port.held)
        port.me = { WhoAmI("u1", OLD) }
        port.log.clear()
        next()
        assertEquals(AccountNote.Failed(), note())
        assertFalse("change" in port.log)
        // Known now: the button changes it again.
        port.changes += { port.tokens() }
        next()
        assertTrue(vm.ui is AccountChangeUi.Done)
    }

    @Test
    fun `try again finds that it was changed`() {
        reviewed()
        lostAll()
        port.me = { WhoAmI("u1", NEW) }
        next()
        assertEquals(NEW, (vm.ui as AccountChangeUi.Done).account.email)
        assertEquals(NEW, port.email)
    }

    @Test
    fun `nothing is held in the background, and coming back asks`() {
        reviewed()
        lostAll()
        vm.hidden()
        assertFalse(port.held)
        port.me = { WhoAmI("u1", OLD) }
        vm.shown(context)
        assertEquals(AccountNote.Failed(), note())
    }

    @Test
    fun `signed out by the change, the page leaves`() {
        reviewed()
        lostAll()
        port.alive = false
        port.signedIn = false
        AccountMoved.heard(movedNotice(OLD, changedTo = NEW))
        next()
        assertEquals(AccountChangeUi.SignedOut, vm.ui)
    }

    @Test
    fun `the refusal of the pending old address names the new one, once`() {
        AccountChangeStore.begin(context, AccountChangeStore.Pending("u1", OLD, NEW))
        assertNull(AccountChangeStore.answered(context, "third@x.com"))
        assertNotNull(AccountChangeStore.pending(context))
        assertEquals(NEW, AccountChangeStore.answered(context, "Old@x.com"))
        assertNull(AccountChangeStore.pending(context))
    }

    // ------------------------------------------------------------------ Google's sign-in at launch

    @Test
    fun `a missing Google sign-in is made quietly, for the same address`() {
        port.googleEmail = null
        port.silent = { "google-$OLD" }
        runBlocking { switch.followGoogle(context) }
        assertEquals(listOf("silent $OLD", "google $OLD"), port.log)
    }

    @Test
    fun `signed out or changed while Google was signing in, it is signed out again`() {
        for (now in listOf(null, "third@x.com")) {
            port.email = OLD
            port.googleEmail = null
            port.silent = { "google-$OLD" }
            port.meanwhile = { port.email = now }
            runBlocking { switch.followGoogle(context) }
            assertNull(port.googleEmail)
        }
    }

    @Test
    fun `another account's Google sign-in goes when the right one can't be had`() {
        port.googleEmail = "third@x.com"
        runBlocking { switch.followGoogle(context) }
        assertNull(port.googleEmail)
    }

    @Test
    fun `offline it is left for the next launch`() {
        port.googleEmail = "third@x.com"
        port.online = false
        port.silent = { port.lost() }
        runBlocking { switch.followGoogle(context) }
        assertEquals("third@x.com", port.googleEmail)
    }

    @Test
    fun `the right one, or nobody signed in, is left alone`() {
        runBlocking { switch.followGoogle(context) }
        port.signOut()
        port.log.clear()
        runBlocking { switch.followGoogle(context) }
        assertTrue(port.log.isEmpty())
    }

    // ------------------------------------------------------------------ how long it is waited for

    private fun waited(slowMs: Long): Pair<Int, Long> {
        var now = 0L
        var calls = 0
        val patience = Patience(clock = { now }, pause = { now += it })
        val failure =
            runCatching {
                runBlocking {
                    patience.askAgain { limit ->
                        calls++
                        now += minOf(slowMs, limit)
                        throw IOException("no answer")
                    }
                }
            }.exceptionOrNull()
        assertTrue(failure is IOException)
        return calls to now
    }

    @Test
    fun `no answer is given up on within 40 seconds, however slow each call is`() {
        for (slow in listOf(0L, 100L, 5_000L, 14_000L, 90_000L)) {
            val (calls, took) = waited(slow)
            assertTrue("$slow took $took", took <= 40_000)
            assertTrue("$slow called $calls", calls > 1)
        }
    }

    @Test
    fun `an answer that is a no is not asked again`() {
        var calls = 0
        val failure =
            runCatching {
                runBlocking {
                    Patience().askAgain<Unit> {
                        calls++
                        throw refused(403, "wrong_account")
                    }
                }
            }.exceptionOrNull()
        assertEquals("said: wrong_account", failure?.message)
        assertEquals(1, calls)
    }
}
