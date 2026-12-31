package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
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

/** What the main screen brings by itself, as the tabs see it. See [MainLaunch]. */
@Stable
internal interface TopCardHost {
    /** The card for the top of [place]'s list, or null. */
    fun card(place: CardPlace): TopCard?

    /** A tapped notification asked for the notice: it may come after the list is up. */
    val awaited: Boolean

    fun shown(card: TopCard)

    fun close(card: TopCard)

    /** The card's button. */
    fun act(card: TopCard)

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
 * The card's place in one list. What stands there is decided when the list first shows and each time
 * the reader comes back to it, never in between: nothing comes in over somebody reading, and a card
 * whose reason went away meanwhile stays until the next arrival. Only its X takes it away at once.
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

    val card: TopCard? get() = asked ?: held

    /** Whether the list has an item for it: with a card, and while the place closes behind one. */
    val inList: Boolean get() = card != null || view.currentState || view.targetState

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
    state.inList
    SideEffect {
        if (card != null) state.drawn()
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
 * The card as the first item of a list, with [before] and [after] around it. Without a card there is
 * no item: an empty one would hold the top of the list, and a new row would push the others down.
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
    val view = state.view
    view.targetState = card != null
    AnimatedVisibility(
        visibleState = view,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        (card ?: state.last)?.let {
            Box(Modifier.padding(start = gutter, end = gutter, top = before, bottom = after)) {
                TopCardFace(it, onAct = { host.act(it) }, onClose = { state.close(it) }, place = state.place)
            }
        }
    }
}

/** A page with no list, such as an empty tab: the card over it, and the page in what is left. */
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
    Column(Modifier.fillMaxSize()) {
        TopCardSlot(state, before = 12.dp, after = 0.dp)
        Box(Modifier.weight(1f)) { page() }
    }
}
