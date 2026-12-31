package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TopCardStore
import com.eazyverse.testtrack.domain.CommunityMemory
import com.eazyverse.testtrack.domain.LaunchFacts
import com.eazyverse.testtrack.domain.LaunchItem
import com.eazyverse.testtrack.domain.TopCardMemory
import com.eazyverse.testtrack.net.ApiNotice
import com.eazyverse.testtrack.net.KeptCards
import com.eazyverse.testtrack.video.NoNetwork
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What an account has answered outlives a sign-out, and signing in asks nothing new. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TopCardViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val store = TopCardStore(app)
    private val answered = TopCardMemory(closedNotices = listOf("n1"), community = CommunityMemory(since = 1, asks = 1, askedAt = 5))

    @Before fun start() {
        NoNetwork.install()
        Session.init(app)
        settle()
    }

    @After fun end() = Session.signOut()

    private fun settle() {
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun signIn(email: String) {
        Session.updateEmail(email)
        settle()
    }

    private fun TopCardViewModel.communityDue() = facts(LaunchFacts()).community

    @Test
    fun `a sign-out takes the cards and keeps the answers`() {
        store.keep(ME, KeptCards(1, listOf(ApiNotice(id = "n1", title = "Title"))))
        store.remember(ME, answered)
        forgetTopCards(app, ME)
        assertEquals(KeptCards(), store.kept(ME))
        assertEquals(answered, store.memory(ME))
    }

    @Test
    fun `a deleted account leaves nothing`() {
        store.keep(ME, KeptCards(1, listOf(ApiNotice(id = "n1", title = "Title"))))
        store.remember(ME, answered)
        forgetTopCards(app, ME, deleted = true)
        assertEquals(KeptCards(), store.kept(ME))
        assertEquals(TopCardMemory(), store.memory(ME))
    }

    @Test
    fun `the community dialog is due at an open, never right after signing in`() {
        store.remember(ME, answered)
        signIn(ME)
        val cards = TopCardViewModel(app, SavedStateHandle())
        cards.opened()
        assertTrue(cards.communityDue())

        store.remember(OTHER, answered)
        Session.signOut()
        settle()
        signIn(OTHER)
        assertFalse(cards.communityDue())
        cards.opened()
        assertTrue(cards.communityDue())
    }

    @Test
    fun `a card after a pop-up does not hide that the open has had one`() {
        signIn(ME)
        val cards = TopCardViewModel(app, SavedStateHandle())
        cards.opened()
        cards.take(LaunchItem.RESTART)
        cards.take(LaunchItem.NOTICE)
        assertFalse(cards.mayOpen(LaunchItem.NEW_GROUP, LaunchFacts(newGroup = true)))
        cards.opened()
        cards.take(LaunchItem.VOLUNTEER)
        assertTrue(cards.mayOpen(LaunchItem.NEW_GROUP, LaunchFacts(newGroup = true)))
        cards.take(LaunchItem.NEW_GROUP)
        assertEquals(LaunchItem.VOLUNTEER, cards.taken)
        assertFalse(cards.mayOpen(LaunchItem.RATING, LaunchFacts(rating = true)))
    }

    private companion object {
        const val ME = "me@example.com"
        const val OTHER = "other@example.com"
    }
}
