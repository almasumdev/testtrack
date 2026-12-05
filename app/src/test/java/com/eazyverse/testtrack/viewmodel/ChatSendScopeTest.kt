package com.eazyverse.testtrack.viewmodel

import android.app.Application
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.SendState
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Tokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A send stops when the sign-in or the crew it started under is gone, and a rebind carries nothing over. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ChatSendScopeTest {
    @Before fun signIn() {
        ApiSession.clear()
        ApiSession.remember(Tokens("access", "refresh", 900))
    }

    @After fun cleanUp() = ApiSession.clear()

    @Test fun `a send is in scope while the crew and the sign-in stand`() {
        val vm = CrewChatViewModel().apply { bind("c1") }
        assertTrue(vm.stillIn(vm.scopeNow()))
    }

    @Test fun `a send is out of scope once the view model is bound to another crew`() {
        val vm = CrewChatViewModel().apply { bind("c1") }
        val scope = vm.scopeNow()
        vm.bind("c2")
        assertFalse(vm.stillIn(scope))
        vm.bind("c1")
        assertFalse("the same crew again is a new binding", vm.stillIn(scope))
    }

    @Test fun `a send is out of scope after a sign-out, even into another account`() {
        val vm = CrewChatViewModel().apply { bind("c1") }
        val scope = vm.scopeNow()
        ApiSession.clear()
        assertFalse(vm.stillIn(scope))
        ApiSession.remember(Tokens("other", "other", 900))
        assertFalse(vm.stillIn(scope))
    }

    @Test fun `binding another crew drops the queue state of the last`() {
        val vm = CrewChatViewModel().apply { bind("c1") }
        vm.pending["m"] = ChatPending("hi", null)
        vm.posting.add("m")
        vm.draining = true
        vm.bind("c2")
        assertTrue(vm.pending.isEmpty())
        assertTrue(vm.posting.isEmpty())
        assertFalse(vm.draining)
        assertEquals(emptyList<ChatLine>(), vm.lines)
    }

    @Test fun `a line sending behind another waits its turn but one on its way does not`() {
        val vm = CrewChatViewModel().apply { bind("c1") }
        vm.lines =
            listOf(
                ChatLine(id = "a", mine = true, send = SendState.SENDING),
                ChatLine(id = "b", mine = true, send = SendState.SENDING),
            )
        vm.posting.add("a")
        assertEquals("b", vm.nextWaiting())
    }
}
