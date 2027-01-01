package com.eazyverse.testtrack.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The card's place decides at an arrival, so nothing pushes a list down under its reader. */
class TopCardSlotTest {
    private val notice = TopCard.Notice(TeamNotice("n", "Title"))
    private val host = FakeTopCardHost()
    private val spot = VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20)

    @Test
    fun `a card known with the first frame is there`() {
        host.now = notice
        val state = TopCardState(host, CardPlace.CIRCLE)
        assertEquals(notice, state.card)
        state.drawn()
        assertEquals(notice, host.wasShown)
    }

    @Test
    fun `a card heard of later waits for the next arrival`() {
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        host.now = TopCard.Community
        assertNull(state.card)
        state.arrive()
        assertEquals(TopCard.Community, state.card)
    }

    @Test
    fun `a notice whose notification was tapped comes as soon as it is known`() {
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        host.awaited = true
        host.now = TopCard.Community
        assertNull(state.card)
        host.now = notice
        assertEquals(notice, state.card)
        state.drawn()
        host.awaited = false
        assertEquals(notice, state.card)
    }

    @Test
    fun `once closed the place does not fill again by itself`() {
        host.now = notice
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        state.close(notice)
        assertEquals(notice, host.wasClosed)
        assertNull(state.card)
        host.now = TopCard.Community
        assertNull(state.card)
    }

    @Test
    fun `a card whose reason went away stays until the next arrival`() {
        host.now = notice
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        host.now = null
        state.drawn()
        assertEquals(notice, state.card)
        // Nor does another take its place under the reader.
        host.now = TopCard.Community
        assertEquals(notice, state.card)
        host.now = null
        state.arrive()
        assertNull(state.card)
        assertFalse(state.inList)
    }

    @Test
    fun `a card still there at the next arrival is told of again`() {
        host.now = notice
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        host.wasShown = null
        state.drawn()
        assertNull(host.wasShown)
        state.arrive()
        assertEquals(notice, host.wasShown)
    }

    @Test
    fun `the volunteer spot comes and goes as it is heard of, without an arrival`() {
        val state = TopCardState(host, CardPlace.CIRCLE)
        assertFalse(state.inList)
        host.need = spot
        assertEquals(spot, state.need)
        assertTrue(state.inList)
        host.need = null
        assertNull(state.need)
    }

    @Test
    fun `a notice and the volunteer spot stand together, and the spot stays when the notice is closed`() {
        host.now = notice
        host.need = spot
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        assertEquals(notice, state.card)
        assertEquals(spot, state.need)
        state.close(notice)
        assertNull(state.card)
        assertEquals(spot, state.need)
    }

    @Test
    fun `the community card gives way to a volunteer spot`() {
        host.now = TopCard.Community
        val state = TopCardState(host, CardPlace.CIRCLE)
        state.drawn()
        assertEquals(TopCard.Community, state.card)
        host.need = spot
        assertNull(state.card)
    }
}

/** A host that holds whatever a test gives it. */
internal class FakeTopCardHost(
    var now: TopCard? = null,
    need: VolunteerNeed? = null,
) : TopCardHost {
    var need by mutableStateOf(need)
    var seen = 0

    override fun need(place: CardPlace): VolunteerNeed? = need

    override fun seeSpot(need: VolunteerNeed) {
        seen++
    }

    var wasShown: TopCard? = null

    override fun card(place: CardPlace): TopCard? = now

    override var awaited = false

    override fun shown(card: TopCard) {
        wasShown = card
    }

    var wasClosed: TopCard? = null

    override fun close(card: TopCard) {
        wasClosed = card
        now = null
    }

    override fun act(card: TopCard) = Unit

    override val offerMay = false

    override fun offerStoodBack() = Unit

    override fun offerCame() = Unit

    override var spot by mutableStateOf<String?>(null)

    override fun spotReached() {
        spot = null
    }
}
