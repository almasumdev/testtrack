package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed

/** What the main screen brings by itself, as the tabs see it. See [MainLaunch]. */
@Stable
internal interface TopCardHost {
    /** The card with an X for the top of [place]'s list, or null. */
    fun card(place: CardPlace): TopCard?

    /** A tapped notification asked for the notice: it may come after the list is up. */
    val awaited: Boolean

    fun shown(card: TopCard)

    fun close(card: TopCard)

    /** The card's button. */
    fun act(card: TopCard)

    /** The volunteer spot [place] has a card for now, or null, and that the card was tapped. */
    fun need(place: CardPlace): VolunteerNeed?

    fun seeSpot(need: VolunteerNeed)

    /** Whether Circle's offer of notifications may come now, and what became of it. */
    val offerMay: Boolean

    fun offerStoodBack()

    fun offerCame()

    /** The crew whose volunteer spot the Crew tab is to bring into view, and that it has. */
    val spot: String?

    fun spotReached()
}

/** Null outside the main screen: no card, and nothing held back. */
internal val LocalTopCard = staticCompositionLocalOf<TopCardHost?> { null }

/**
 * The cards' place in one list: a [card] with an X, and the volunteer card for [need] under it.
 *
 * Which card with an X stands there is decided when the list first shows and each time the reader
 * comes back to it, never in between: nothing comes in over somebody reading, and a card whose reason
 * went away meanwhile stays until the next arrival. Only its X takes it away at once. The volunteer
 * card follows what our server says: it comes as soon as a spot is known and goes when it is taken.
 */
@Stable
internal class TopCardState(
    val host: TopCardHost?,
    val place: CardPlace,
) {
    /** The card of this arrival. */
    private var held by mutableStateOf(host?.card(place))

    /** How far the place has opened or closed. */
    var view by mutableStateOf(MutableTransitionState(held != null))
        private set

    /** The notice whose notification was tapped, which does not wait for an arrival. */
    private val asked: TopCard? get() = host?.takeIf { it.awaited }?.card(place)?.takeIf { it is TopCard.Notice }

    val need: VolunteerNeed? get() = host?.need(place)

    /** How far the volunteer card's place has opened or closed. */
    var needView by mutableStateOf(MutableTransitionState(need != null))
        private set

    /** The last spot, for while its place closes behind it. */
    var lastNeed: VolunteerNeed? = need
        private set

    /** The community card gives way to a volunteer spot heard of while it is up: never the two together. */
    val card: TopCard? get() = asked ?: held?.takeUnless { it == TopCard.Community && need != null }

    /** Whether the list has an item for them: with a card, and while a place closes behind one. */
    val inList: Boolean
        get() = card != null || need != null || listOf(view, needView).any { it.currentState || it.targetState }

    /** The last card, for while its place closes behind it. */
    var last: TopCard? = held
        private set

    /** What the host was told is up. */
    private var told: TopCard? = null
    private var wasInList = held != null

    /** A tapped notification brought the reader here to see the card. */
    private var toCard = false

    fun arrive() {
        told = null
        held = host?.card(place)
        if (held == null) view = MutableTransitionState(false)
        if (need == null) needView = MutableTransitionState(false)
        drawn()
    }

    /** Settles what the frame just drawn showed. */
    fun drawn() {
        val now = card ?: return
        val tapped = asked != null
        if (now == told && !tapped) return
        if (tapped) toCard = true
        told = now
        held = now
        last = now
        host?.shown(now)
    }

    /** The X. */
    fun close(card: TopCard) {
        held = null
        host?.close(card)
    }

    /** Keeps the spot for its closing. With the list scrolled past the cards, its place opens or closes at once. */
    fun needDrawn(list: LazyListState?) {
        val now = need
        if (now != null) lastNeed = now
        val past = list != null && (list.firstVisibleItemIndex > 0 || (!wasInList && list.firstVisibleItemScrollOffset > 0))
        if (past && needView.currentState != (now != null)) needView = MutableTransitionState(now != null)
    }

    /**
     * A card put in over a list that stands at its top would be out of sight above the first row, so
     * the list is taken up to it; for a tapped notification from wherever it stands.
     */
    fun bringIn(list: LazyListState?) {
        val now = inList
        if (list != null && now) {
            val atTop = list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0
            if (toCard || (atTop && !wasInList)) list.requestScrollToItem(0)
            toCard = false
        }
        wasInList = now
    }
}

/** Called where the list itself is composed, so a list that was loading decides as its rows come in. */
@Composable
internal fun rememberTopCard(
    place: CardPlace,
    /** The list the card is an item of; null for a page without one. */
    list: LazyListState? = null,
): TopCardState {
    val host = LocalTopCard.current
    val state = remember(host, place) { TopCardState(host, place) }
    // Read here, so this runs again, and before the list is laid out, when either changes.
    val card = state.card
    state.need
    state.inList
    SideEffect {
        if (card != null) state.drawn()
        state.needDrawn(list)
        state.bringIn(list)
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, state) {
        // The first resume belongs to the arrival the state was made for.
        var arrived = true
        val watcher =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    if (arrived) arrived = false else state.arrive()
                }
            }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }
    return state
}

/**
 * The cards as the first item of a list, with [before] and [after] around them. They share one item, so
 * the list does not move when one of them comes or goes. Without a card there is no item: an empty one
 * would hold the top of the list, and a new row would push the others down.
 * [shown] is for a list whose own spacing depends on it, so both change in the same frame.
 */
internal fun LazyListScope.topCard(
    state: TopCardState,
    before: Dp = 0.dp,
    after: Dp = 8.dp,
    gutter: Dp = Gutter,
    shown: Boolean = state.inList,
) {
    if (shown) item(key = "top-card") { TopCardSlot(state, before, after, gutter) }
}

@Composable
internal fun TopCardSlot(
    state: TopCardState,
    before: Dp = 0.dp,
    after: Dp = 8.dp,
    gutter: Dp = Gutter,
) {
    val host = state.host ?: return
    val card = state.card
    val need = state.need
    val sides = Modifier.padding(start = gutter, end = gutter, bottom = after)
    // Under another card it stands as near as the rows do; on its own it has the room above that one had.
    val over by animateDpAsState(if (card != null) CardGap else before, label = "over the volunteer card")
    Column {
        CardSpace(state.view, card != null) {
            (card ?: state.last)?.let {
                Box(sides.padding(top = before)) {
                    TopCardFace(it, onAct = { host.act(it) }, onClose = { state.close(it) }, place = state.place)
                }
            }
        }
        CardSpace(state.needView, need != null) {
            (need ?: state.lastNeed)?.let { Box(sides.padding(top = over)) { VolunteerTicket(it) { host.seeSpot(it) } } }
        }
    }
}

/** Opens and closes the room for one card, so what is under it glides. */
@Composable
private fun CardSpace(
    view: MutableTransitionState<Boolean>,
    open: Boolean,
    card: @Composable () -> Unit,
) {
    view.targetState = open
    AnimatedVisibility(
        visibleState = view,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) { card() }
}

private val CardGap = 8.dp

/**
 * A page with no list, such as an empty tab: the cards over it, and the page in what is left. On a short
 * screen the cards scroll, so the page always keeps some of it.
 */
@Composable
internal fun UnderTopCard(
    place: CardPlace,
    page: @Composable () -> Unit,
) {
    if (LocalTopCard.current == null) {
        page()
        return
    }
    val state = rememberTopCard(place)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val most = maxHeight * 0.6f
        Column {
            Box(Modifier.heightIn(max = most).verticalScroll(rememberScrollState())) {
                TopCardSlot(state, before = 12.dp, after = 0.dp)
            }
            Box(Modifier.weight(1f)) { page() }
        }
    }
}
