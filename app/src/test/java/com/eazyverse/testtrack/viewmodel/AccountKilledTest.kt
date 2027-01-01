package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.content.Context
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.net.AccountMoved
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The process ends while the phone is put on the account a change or an undo ended on: the next start puts it right. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccountKilledTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before fun start() = reset()

    @After fun end() = reset()

    private fun reset() {
        AccountMoved.seen()
        AccountChangeStore.end(context)
        AccountChangeStore.arrived(context)
    }

    /** What MainActivity does first. */
    private fun startAgain(port: FakeAccount) {
        port.diesAfter = null
        port.held = false
        port.silent = { "google-${port.email}" }
        val switch = AccountSwitching(port)
        runBlocking {
            switch.settle(context)
            switch.followGoogle(context)
        }
    }

    private fun assertOn(
        email: String,
        port: FakeAccount,
        at: String,
    ) {
        assertEquals(at, email, port.email)
        assertEquals(at, email, port.googleEmail)
        assertEquals(at, "u1", port.userId)
        assertNull(at, AccountChangeStore.arriving(context))
        assertNull(at, AccountChangeStore.pending(context))
    }

    private fun killed(
        port: FakeAccount,
        step: String,
        block: suspend (AccountSwitching) -> Unit,
    ) {
        port.diesAfter = step
        val end = runCatching { runBlocking { block(AccountSwitching(port)) } }.exceptionOrNull()
        assertEquals(step, Killed::class, end?.let { it::class })
    }

    private val steps = listOf("remember", "release", "moveTo", "signInApp", "tellPush")

    @Test
    fun `an undo on a signed-in phone`() {
        for (step in steps) {
            val port = FakeAccount(NEW)
            killed(port, step) { it.apply(context, port.tokens(), google(OLD)) }
            startAgain(port)
            assertOn(OLD, port, step)
        }
    }

    @Test
    fun `an undo on a signed-out phone`() {
        for (step in steps) {
            val port = FakeAccount(null, null)
            killed(port, step) { it.apply(context, port.tokens(), google(OLD)) }
            startAgain(port)
            assertOn(OLD, port, step)
        }
    }

    @Test
    fun `before the new session was kept`() {
        // Signed in: the server did it, so the old address is wrong whatever became of the session.
        val port = FakeAccount(NEW)
        AccountChangeStore.arriving(context, OLD)
        startAgain(port)
        assertOn(OLD, port, "signed in")
        // Signed out: nobody is signed in by it.
        val out = FakeAccount(null, null)
        AccountChangeStore.arriving(context, OLD)
        startAgain(out)
        assertNull(out.email)
        assertNull(AccountChangeStore.arriving(context))
    }

    @Test
    fun `an undo found out by signing in`() {
        for (step in listOf("signInApp", "authenticate", "moveTo", "tellPush")) {
            val port = FakeAccount(NEW).apply { signedIn = false }
            killed(port, step) { it.signIn(context, google(OLD), "u1") }
            startAgain(port)
            assertOn(OLD, port, step)
        }
    }

    @Test
    fun `a change, which the server is asked about`() {
        for (step in steps) {
            val port = FakeAccount(OLD)
            AccountChangeStore.begin(context, AccountChangeStore.Pending("u1", OLD, NEW))
            killed(port, step) { it.apply(context, port.tokens(), google(NEW)) }
            port.me = { WhoAmI("u1", NEW) }
            startAgain(port)
            assertOn(NEW, port, step)
        }
    }

    @Test
    fun `one that finished leaves nothing to do`() {
        val port = FakeAccount(NEW)
        runBlocking { AccountSwitching(port).apply(context, port.tokens(), google(OLD)) }
        port.log.clear()
        startAgain(port)
        assertOn(OLD, port, "done")
        assertFalse(port.log.any { it.startsWith("google") || it.startsWith("silent") })
    }
}
