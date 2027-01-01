package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TopCardStore
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.CommunityMemory
import com.eazyverse.testtrack.domain.LaunchFacts
import com.eazyverse.testtrack.domain.LaunchItem
import com.eazyverse.testtrack.domain.NoticeButton
import com.eazyverse.testtrack.domain.ServerClock
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.TopCardMemory
import com.eazyverse.testtrack.domain.VolunteerNeed
import com.eazyverse.testtrack.domain.cardTurn
import com.eazyverse.testtrack.domain.dialogTurn
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.noticeTarget
import com.eazyverse.testtrack.domain.toShow
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiActions
import com.eazyverse.testtrack.net.ApiNotice
import com.eazyverse.testtrack.net.ApiVolunteerNeed
import com.eazyverse.testtrack.net.KeptCards
import com.eazyverse.testtrack.net.closeNotice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * The one card at the top of the lists and the community dialog: what there is to show, what this
 * account has closed, and what this app open has had already. The order is in `domain/LaunchTurn.kt`.
 * A notice closed once never comes back. Closing one makes the others known at that moment wait for
 * the next open, and one first heard of afterwards comes in this one. Closing a volunteer or community
 * card holds no notice back.
 *
 * One per activity, which tells it of every new open ([opened]). The facts come with the bottom
 * bar's counts ([learn]), and the last ones are kept on the phone.
 */
class TopCardViewModel(
    app: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(app) {
    private val store = TopCardStore(app)

    private var account by mutableStateOf<String?>(null)
    private var memory by mutableStateOf(TopCardMemory())
    private var kept by mutableStateOf(KeptCards())

    private var takenState by mutableStateOf(LaunchItem.entries.firstOrNull { it.name == saved.get<String>(TAKEN) })

    /** What this open has brought by itself so far. */
    var taken: LaunchItem?
        get() = takenState
        private set(value) {
            takenState = value
            saved[TAKEN] = value?.name
        }

    private var popUpState by mutableStateOf(LaunchItem.entries.firstOrNull { it.name == saved.get<String>(POP_UP) })

    /** The pop-up this open has had, whatever card came after it. */
    var popUp: LaunchItem?
        get() = popUpState
        private set(value) {
            popUpState = value
            saved[POP_UP] = value?.name
        }

    private var closedState by mutableStateOf(saved.get<Boolean>(CLOSED) == true)

    /** A card was closed in this open: from then on only a notice fills its place. */
    var closed: Boolean
        get() = closedState
        private set(value) {
            closedState = value
            saved[CLOSED] = value
        }

    private var waitingState by mutableStateOf(saved.get<ArrayList<String>>(WAITING).orEmpty().toSet())

    /** The notices known when a notice was closed in this open: they wait for the next one. */
    private var waiting: Set<String>
        get() = waitingState
        set(value) {
            waitingState = value
            saved[WAITING] = ArrayList(value)
        }

    private var dialogState by mutableStateOf(saved.get<Boolean>(DIALOG) == true)

    /** The community dialog is up. */
    var communityOpen: Boolean
        get() = dialogState
        private set(value) {
            dialogState = value
            saved[DIALOG] = value
        }

    /** When this open began. Null after a restored process and after signing in, which ask nothing new. */
    private var openedAt: Long? = null

    /** A value moment waits for its rating. */
    private var ratingDue by mutableStateOf(false)

    /** This open is kept free for the offer of notifications, which stood back for a card. */
    private var offerHeld by mutableStateOf(false)

    /** The crew whose volunteer spot the Crew tab is to bring into view. */
    var spotAsked by mutableStateOf<String?>(null)
        private set

    /** A tapped notification asked for the notice, which is not here yet. */
    var noticeAwaited by mutableStateOf(false)
        private set

    /** Notices our server has been told are closed, or is being told, in this run. */
    private val told = mutableSetOf<String>()

    init {
        load(Session.email)
        viewModelScope.launch {
            // The session is read again here: a sign-out tells of itself twice, and the first may still name the account.
            combine(
                snapshotFlow { Session.email },
                TopCardStore.changes,
            ) { email, change -> email to change }.collect { load(Session.email) }
        }
        ReviewMoment.recall(app)
        ratingDue = ReviewMoment.askDue.value
        viewModelScope.launch { ReviewMoment.askDue.collect { ratingDue = it } }
    }

    private val mine: Boolean get() = account != null && account == Session.email

    private fun load(email: String?) {
        if (email != account) {
            told.clear()
            // Somebody who has just signed in is in the middle of something: not in this open.
            openedAt = null
            // What the last account put off is not put off for this one. No account yet is a restart, which keeps it.
            if (account != null) waiting = emptySet()
        }
        account = email
        if (email == null) {
            memory = TopCardMemory()
            kept = KeptCards()
            communityOpen = false
            spotAsked = null
            return
        }
        kept = store.kept(email)
        memory = store.memory(email)
        // The first time this account is seen here. Somebody signing in now is asked about the community at the next open.
        if (memory.community.since == 0L) community { it.copy(since = System.currentTimeMillis()) }
    }

    private fun remember(next: TopCardMemory) {
        memory = next
        account?.let { store.remember(it, next) }
    }

    private fun community(change: (CommunityMemory) -> CommunityMemory) = remember(memory.copy(community = change(memory.community)))

    // ------------------------------------------------------------ what the app tells it

    /** A new open of the app: it may bring one thing again. */
    fun opened() {
        openedAt = SystemClock.elapsedRealtime()
        taken = if (communityOpen) LaunchItem.COMMUNITY else null
        popUp = taken
        closed = false
        waiting = emptySet()
        noticeAwaited = false
        offerHeld = memory.offerWaits
        if (offerHeld) remember(memory.copy(offerWaits = false))
    }

    /** The notification of a notice was tapped: its card comes as soon as it is known, even one that was waiting. */
    fun expectNotice() {
        noticeAwaited = true
    }

    /** What our server has now. Null, before an answer, changes nothing. */
    fun learn(actions: ApiActions?) {
        if (actions == null || !mine) return
        val email = account ?: return
        // Closed here, and our server has not heard: the call was lost.
        actions.notices.filter { it.id in memory.closedNotices && it.id !in told }.forEach { tellClosed(it.id) }
        val next = KeptCards(System.currentTimeMillis(), actions.notices, actions.volunteerNeed)
        if (next.notices == kept.notices && next.need == kept.need && next.at - kept.at in 0 until KEEP_AGAIN_MS) return
        kept = next
        store.keep(email, next)
    }

    // ------------------------------------------------------------ what there is

    private val notice: TeamNotice?
        get() {
            if (!mine) return null
            // A tapped notification asks for it by hand, so nothing waits then.
            val held = if (noticeAwaited) emptySet() else waiting
            return kept.notices.mapNotNull { it.toNotice() }.toShow(memory.closedNotices + held, Instant.now())
        }

    /** A running crew that needs a volunteer now, whatever was closed: for the rows where tix are short. */
    val openNeed: VolunteerNeed?
        get() = if (mine && System.currentTimeMillis() - kept.at in 0 until NEED_FRESH_MS) kept.need?.toNeed() else null

    private val cardNeed: VolunteerNeed?
        get() = openNeed?.takeIf { memory.volunteer.due(it.crewId, System.currentTimeMillis()) }

    /** Fills in what this model knows; [outside] holds the updates and the testers group. */
    fun facts(outside: LaunchFacts): LaunchFacts {
        val early = openedAt?.let { SystemClock.elapsedRealtime() - it < LAUNCH_MS } == true
        return outside.copy(
            notice = notice != null,
            rating = ratingDue,
            offer = offerHeld,
            community = mine && early && memory.community.dialogDue(System.currentTimeMillis()),
            volunteer = cardNeed != null,
            communityCard = mine && (memory.community.cardDue || (taken == LaunchItem.COMMUNITY_CARD && !memory.community.over)),
        )
    }

    /** The card for the top of [place]'s list now. Only a notice stands anywhere but on Circle. */
    fun card(
        place: CardPlace,
        facts: LaunchFacts,
    ): TopCard? =
        when (cardTurn(facts, taken, closed)) {
            LaunchItem.NOTICE -> notice?.let { TopCard.Notice(it) }
            LaunchItem.VOLUNTEER -> cardNeed?.takeIf { place == CardPlace.CIRCLE }?.let { TopCard.Volunteer(it) }
            LaunchItem.COMMUNITY_CARD -> TopCard.Community.takeIf { place == CardPlace.CIRCLE }
            else -> null
        }

    fun mayOpen(
        item: LaunchItem,
        facts: LaunchFacts,
    ): Boolean = dialogTurn(item, facts, taken, closed, popUp)

    // ------------------------------------------------------------ what was brought

    /**
     * [item] is on the screen: this open has had its one. A notice may follow anything, and the group
     * dialog a card.
     */
    fun take(item: LaunchItem) {
        if (popUp == null && !item.isCard) popUp = item
        if (taken == null || (item == LaunchItem.NOTICE && taken != item)) taken = item
    }

    fun shown(card: TopCard) {
        when (card) {
            is TopCard.Notice -> {
                take(LaunchItem.NOTICE)
                // One that was waiting and came by a tap stays up.
                if (card.notice.id in waiting) waiting = waiting - card.notice.id
                noticeAwaited = false
            }
            is TopCard.Volunteer -> take(LaunchItem.VOLUNTEER)
            TopCard.Community -> {
                take(LaunchItem.COMMUNITY_CARD)
                if (!memory.community.carded) community { it.copy(carded = true) }
            }
        }
    }

    /** The X. */
    fun close(card: TopCard) {
        closed = true
        when (card) {
            is TopCard.Notice -> {
                // No other notice already known jumps into its place.
                waiting = waiting + kept.notices.map { it.id }
                remember(memory.closeNotice(card.notice.id))
                tellClosed(card.notice.id)
            }
            is TopCard.Volunteer ->
                remember(memory.copy(volunteer = memory.volunteer.close(card.need.crewId, System.currentTimeMillis())))
            TopCard.Community -> Unit
        }
    }

    private fun tellClosed(id: String) {
        told += id
        viewModelScope.launch {
            try {
                Api.closeNotice(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Closed on this phone either way; told again with the next answer that lists it.
                told -= id
            }
        }
    }

    /** The offer of notifications could not come in this open: the next one is kept for it. */
    fun offerStoodBack() {
        if (!memory.offerWaits && !offerHeld) remember(memory.copy(offerWaits = true))
    }

    /** The offer of notifications is up. */
    fun offerCame() {
        take(LaunchItem.OFFER)
        offerHeld = false
        if (memory.offerWaits) remember(memory.copy(offerWaits = false))
    }

    // ------------------------------------------------------------ the community

    /** This showing of the dialog is the last one: it has no Later. */
    val lastCommunityAsk: Boolean get() = memory.community.lastAsk

    /** The dialog comes by itself. Counted as it opens, so an app closed under it does not ask twice. */
    fun askCommunity() {
        take(LaunchItem.COMMUNITY)
        community { it.asked(System.currentTimeMillis()) }
        communityOpen = true
    }

    /** Later, Back or a tap outside. */
    fun laterCommunity() {
        communityOpen = false
    }

    /** "Don't show again", or a place was opened. */
    fun endCommunity() {
        communityOpen = false
        community { it.copy(over = true) }
    }

    // ------------------------------------------------------------ the volunteer spot

    fun askSpot(crewId: String) {
        spotAsked = crewId
    }

    /** The Crew tab has it in view, or was left. */
    fun spotReached() {
        spotAsked = null
    }

    private companion object {
        const val TAKEN = "launch_taken"
        const val POP_UP = "launch_pop_up"
        const val CLOSED = "launch_closed"
        const val WAITING = "launch_waiting"
        const val DIALOG = "launch_community"

        /** The community dialog belongs to the start of an open, never to the middle of something. */
        const val LAUNCH_MS = 60_000L

        /** A spot last heard of longer ago has most likely gone. */
        const val NEED_FRESH_MS = 24 * 60 * 60_000L

        /** The same answer is written down again only this often. */
        const val KEEP_AGAIN_MS = 60 * 60_000L
    }
}

/** A community place was opened from a page of its own, the About page: the dialog never asks again. */
fun noteCommunityOpened(context: Context) {
    val email = Session.email ?: return
    val store = TopCardStore(context)
    val memory = store.memory(email)
    if (memory.community.over) return
    store.remember(email, memory.copy(community = memory.community.copy(over = true)))
    TopCardStore.tell()
}

/** [account] signed out: its cards go from the phone. [deleted] takes what it closed and answered too. */
fun forgetTopCards(
    context: Context,
    account: String?,
    deleted: Boolean = false,
) {
    if (account == null) return
    val store = TopCardStore(context)
    if (deleted) store.forget(account) else store.signedOut(account)
}

private fun ApiNotice.toNotice(): TeamNotice? {
    if (id.isBlank() || title.isBlank()) return null
    val target = noticeTarget(buttonTarget)
    return TeamNotice(
        id = id,
        title = title.trim(),
        text = body.trim(),
        button = if (target != null && buttonLabel.isNotBlank()) NoticeButton(buttonLabel.trim(), target) else null,
        endsAt = instantOf(endsAt)?.let { ServerClock.onPhone(it) },
    )
}

private fun ApiVolunteerNeed.toNeed(): VolunteerNeed? =
    if (crewId.isBlank() || free < 1 || nights < 1 || tixNight < 1) null else VolunteerNeed(crewId, name, nights, tixNight, free)
