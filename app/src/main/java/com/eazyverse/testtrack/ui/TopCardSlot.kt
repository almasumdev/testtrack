package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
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
 * The card's place in one list. Whether there is a card is decided when the list first shows and
 * each time the reader comes back to it, never in between, so nothing pushes the list down under
 * somebody reading it. A card heard of later is there at the next arrival.
 */
@Stable
internal class TopCardState(
    val host: TopCardHost?,
    val place: CardPlace,
) {
    private var open by mutableStateOf(host?.card(place) != null)

    val card: TopCard?
        get() = host?.card(place)?.takeIf { open || (host.awaited && it is TopCard.Notice) }

    fun arrive() {
        open = host?.card(place) != null
    }

    /** Settles what the frame just drawn showed. */
    fun drawn() {
        val now = card
        if (now != null) host?.shown(now)
        if (open != (now != null)) open = now != null
    }

    /** The last card, for while its place closes behind it. */
    var last: TopCard? = null
}

/** Called where the list itself is composed, so a list that was loading decides as its rows come in. */
@Composable
internal fun rememberTopCard(place: CardPlace): TopCardState {
    val host = LocalTopCard.current
    val state = remember(host, place) { TopCardState(host, place) }
    val card = state.card
    SideEffect {
        if (card != null) state.last = card
        state.drawn()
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
 * The card as the first item of a list, with [before] and [after] around it only while it is there.
 * The item stays when there is no card, with no height, so closing one draws the list up smoothly.
 */
internal fun LazyListScope.topCard(
    state: TopCardState,
    before: Dp = 0.dp,
    after: Dp = 8.dp,
    gutter: Dp = Gutter,
) {
    if (state.host != null) item(key = "top-card") { TopCardSlot(state, before, after, gutter) }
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
    AnimatedVisibility(
        visible = card != null,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        (card ?: state.last)?.let {
            Box(Modifier.padding(start = gutter, end = gutter, top = before, bottom = after)) {
                TopCardFace(it, onAct = { host.act(it) }, onClose = { host.close(it) }, place = state.place)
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
