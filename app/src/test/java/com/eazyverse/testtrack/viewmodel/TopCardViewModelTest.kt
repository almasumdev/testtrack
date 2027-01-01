package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TopCardStore
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.CommunityMemory
import com.eazyverse.testtrack.domain.LaunchFacts
import com.eazyverse.testtrack.domain.LaunchItem
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.TopCardMemory
import com.eazyverse.testtrack.net.ApiActions
import com.eazyverse.testtrack.net.ApiNotice
import com.eazyverse.testtrack.net.ApiVolunteerNeed
import com.eazyverse.testtrack.net.KeptCards
import com.eazyverse.testtrack.video.NoNetwork
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun `an account already signed in is asked about the community at the first open after an update`() {
        signIn(ME)
        val cards = TopCardViewModel(app, SavedStateHandle())
        cards.opened()
        assertTrue(cards.communityDue())
        // The new testers group goes first, and the community waits for the next open.
        cards.take(LaunchItem.NEW_GROUP)
        assertFalse(cards.mayOpen(LaunchItem.COMMUNITY, cards.facts(LaunchFacts())))
        cards.opened()
        assertTrue(cards.mayOpen(LaunchItem.COMMUNITY, cards.facts(LaunchFacts())))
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
        cards.take(LaunchItem.COMMUNITY_CARD)
        assertTrue(cards.mayOpen(LaunchItem.NEW_GROUP, LaunchFacts(newGroup = true)))
        cards.take(LaunchItem.NEW_GROUP)
        assertEquals(LaunchItem.COMMUNITY_CARD, cards.taken)
        assertFalse(cards.mayOpen(LaunchItem.RATING, LaunchFacts(rating = true)))
    }

    /** The community has been answered, unless the test says otherwise, so its dialog does not come first. */
    private fun open(state: SavedStateHandle = SavedStateHandle()): TopCardViewModel {
        if (store.memory(ME).community.since == 0L) store.remember(ME, TopCardMemory(community = CommunityMemory(since = 1, over = true)))
        signIn(ME)
        return TopCardViewModel(app, state).apply { opened() }
    }

    /** What our server has now: these notices, the newest first, and a volunteer spot if [spot]. */
    private fun TopCardViewModel.hear(
        vararg notices: String,
        spot: Boolean = true,
    ) = learn(
        ApiActions(
            notices = notices.map { ApiNotice(id = it, title = "Title $it") },
            volunteerNeed =
                ApiVolunteerNeed(
                    crewId = "c1",
                    name = "Crew",
                    nights = 3,
                    tixNight = 5,
                    tixTotal = 15,
                    free = 1,
                ).takeIf { spot },
        ),
    )

    private fun TopCardViewModel.now(place: CardPlace = CardPlace.CIRCLE): TopCard? = card(place, facts(LaunchFacts()))

    private val TopCard?.noticeId: String? get() = (this as? TopCard.Notice)?.notice?.id

    /** The card the list arrives at, which the view model is then told of. */
    private fun TopCardViewModel.arrive(): TopCard? = now()?.also { shown(it) }

    @Test
    fun `the volunteer spot is there at every open beside a notice, until the server has none`() {
        val cards = open()
        cards.hear("n1")
        assertEquals("n1", cards.arrive().noticeId)
        assertEquals(15, cards.openNeed?.totalTix)
        cards.close(checkNotNull(cards.now()))
        assertEquals("c1", cards.openNeed?.crewId)
        repeat(3) {
            cards.opened()
            assertEquals("c1", cards.openNeed?.crewId)
        }
        cards.hear(spot = false)
        assertNull(cards.openNeed)
    }

    @Test
    fun `the volunteer spot takes nothing from the open, and stays after the community dialog`() {
        store.remember(ME, answered)
        val cards = open()
        cards.hear()
        assertNull(cards.arrive())
        assertNull(cards.taken)
        assertFalse(cards.closed)
        val facts = cards.facts(LaunchFacts())
        assertTrue(facts.volunteer)
        assertTrue(cards.mayOpen(LaunchItem.NEW_GROUP, facts))
        assertTrue(cards.mayOpen(LaunchItem.COMMUNITY, facts))
        cards.askCommunity()
        assertEquals("c1", cards.openNeed?.crewId)
        cards.laterCommunity()
        assertEquals("c1", cards.openNeed?.crewId)
        cards.opened()
        assertTrue(cards.mayOpen(LaunchItem.OFFER, cards.facts(LaunchFacts())))
    }

    @Test
    fun `the community card comes only without a volunteer spot`() {
        store.remember(ME, TopCardMemory(community = CommunityMemory(since = 1, asks = CommunityMemory.MOST_ASKS, askedAt = 5)))
        val cards = open()
        cards.hear()
        assertNull(cards.arrive())
        cards.hear(spot = false)
        assertEquals(TopCard.Community, cards.arrive())
    }

    @Test
    fun `a volunteer card closed in an older version is back, and the rest of its memory holds`() {
        app
            .getSharedPreferences("testtrack.topcard", Context.MODE_PRIVATE)
            .edit()
            .putString(
                "$ME|memory",
                """{"closedNotices":["n1"],"community":{"since":1,"over":true},"volunteer":{"crews":["c1"],"closes":3,"closedAt":9}}""",
            ).commit()
        val cards = open()
        cards.hear("n1")
        assertEquals("c1", cards.openNeed?.crewId)
        assertNull(cards.now())
    }

    @Test
    fun `a notice takes the community card's place, and shows after the community dialog`() {
        store.remember(ME, TopCardMemory(community = CommunityMemory(since = 1, asks = CommunityMemory.MOST_ASKS, askedAt = 5)))
        val cards = open()
        assertEquals(TopCard.Community, cards.arrive())
        cards.hear("n1", spot = false)
        assertEquals("n1", cards.arrive().noticeId)

        cards.opened()
        cards.close(checkNotNull(cards.arrive()))
        cards.opened()
        cards.askCommunity()
        cards.hear("n2", "n1", spot = false)
        assertEquals("n2", cards.now().noticeId)
    }

    @Test
    fun `closing a notice hides it for good, holds the older ones and lets a new one in`() {
        val cards = open()
        cards.hear("n2", "n1")
        cards.close(checkNotNull(cards.arrive()))
        // The older notice does not jump into its place.
        assertNull(cards.now())
        cards.hear("n3", "n2", "n1")
        assertEquals("n3", cards.arrive().noticeId)
        cards.close(checkNotNull(cards.now()))
        assertNull(cards.now())
        cards.opened()
        assertEquals("n1", cards.now().noticeId)
        cards.close(checkNotNull(cards.now()))
        cards.opened()
        assertNull(cards.now())
    }

    @Test
    fun `a closed community card hides no notice, heard of before or later`() {
        val cards = open()
        cards.hear("n1", spot = false)
        cards.close(TopCard.Community)
        assertEquals("n1", cards.now().noticeId)
        cards.hear("n2", "n1", spot = false)
        assertEquals("n2", cards.now().noticeId)
    }

    @Test
    fun `a restored process gives the same answer`() {
        val state = SavedStateHandle()
        val cards = open(state)
        cards.hear("n2", "n1")
        cards.close(checkNotNull(cards.arrive()))
        val restored = TopCardViewModel(app, state)
        assertNull(restored.now())
        restored.hear("n3", "n2", "n1")
        assertEquals("n3", restored.now().noticeId)
    }

    @Test
    fun `a tapped notification brings a waiting notice, which then stays`() {
        val cards = open()
        cards.hear("n2", "n1")
        cards.close(checkNotNull(cards.arrive()))
        cards.expectNotice()
        assertEquals("n1", cards.arrive().noticeId)
        assertEquals("n1", cards.now().noticeId)
    }

    private companion object {
        const val ME = "me@example.com"
        const val OTHER = "other@example.com"
    }
}
