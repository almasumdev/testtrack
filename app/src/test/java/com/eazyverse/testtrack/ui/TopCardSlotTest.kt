package com.eazyverse.testtrack.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The card's place decides at an arrival, so nothing pushes a list down under its reader. */
class TopCardSlotTest {
    private val notice = TopCard.Notice(TeamNotice("n", "Title"))
    private val host = FakeTopCardHost()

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
}

/** A host that holds whatever a test gives it. */
internal class FakeTopCardHost(
    var now: TopCard? = null,
) : TopCardHost {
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
