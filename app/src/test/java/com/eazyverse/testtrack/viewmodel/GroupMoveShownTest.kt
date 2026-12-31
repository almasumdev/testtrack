package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import com.eazyverse.testtrack.data.GateResult
import com.eazyverse.testtrack.data.GroupMoveStore
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.domain.MoveMemory
import com.eazyverse.testtrack.net.ApiTesterGroup
import com.eazyverse.testtrack.net.ApiTesterGroups
import com.eazyverse.testtrack.video.NoNetwork
import com.eazyverse.testtrack.video.setState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The testers group dialog is remembered once it is on the screen, not when it is decided. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GroupMoveShownTest {
    /** On [on], and asked by the server's word about the rest. */
    private class Port(
        val on: MutableSet<String> = mutableSetOf(),
    ) : GroupPort {
        override val email = ME
        override val current = "g1"
        override val inUse = listOf("g1", "g2")

        override fun member(group: String) = group in on

        override suspend fun refresh() = Unit

        override fun hasAddress(group: String) = true

        override suspend fun check(
            afterJoin: Boolean,
            group: String,
        ) = if (group in on) GateResult.Member(ME) else GateResult.NotMember(ME)

        override fun saveMember(
            group: String,
            value: Boolean,
        ) {
            if (value) on += group else on -= group
        }
    }

    private val app: Application = RuntimeEnvironment.getApplication()
    private val store = GroupMoveStore(app)

    @Before fun start() {
        NoNetwork.install()
        Session.init(app)
        Session.updateOnboardingDone()
        Session.updateEmail(ME)
        val groups = listOf("g1", "g2").map { ApiTesterGroup(it, "$it@googlegroups.com", "https://groups.google.com/g/$it") }
        TesterGroups.setState("listed", ApiTesterGroups("g1", groups))
        settle()
    }

    @After fun end() {
        TesterGroups.setState<ApiTesterGroups?>("listed", null)
        Session.signOut()
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun opened(port: Port): GroupMoveViewModel {
        val members = MembershipViewModel(port, CoroutineScope(Dispatchers.Unconfined + SupervisorJob()), 0)
        val move = GroupMoveViewModel(SavedStateHandle())
        move.appStarted()
        move.attach(app, members, AppsViewModel())
        settle()
        return move
    }

    @Test
    fun `an ask is remembered as it is shown`() {
        val move = opened(Port())
        assertTrue(move.ui is GroupMoveUi.Ask)
        assertEquals(MoveMemory(), store.read(ME, "g2"))
        move.shown()
        assertTrue(store.read(ME, "g2").seen)
    }

    @Test
    fun `so is the finished face, which would otherwise be lost for good`() {
        store.write(ME, "g2", MoveMemory(seen = true))
        val move = opened(Port(mutableSetOf("g2")))
        assertTrue(move.ui is GroupMoveUi.Done)
        assertEquals(false, store.read(ME, "g2").finishedShown)
        move.shown()
        assertTrue(store.read(ME, "g2").finishedShown)
    }

    private companion object {
        const val ME = "me@example.com"
    }
}
