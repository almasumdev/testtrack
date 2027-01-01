package com.eazyverse.testtrack.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.LaunchFacts
import com.eazyverse.testtrack.domain.LaunchItem
import com.eazyverse.testtrack.domain.NoticeTarget
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.GroupMoveUi
import com.eazyverse.testtrack.viewmodel.GroupMoveViewModel
import com.eazyverse.testtrack.viewmodel.MembershipViewModel
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.TopCardViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** The one model of the cards and the community dialog. */
@Composable
internal fun rememberTopCards(): TopCardViewModel = viewModel(LocalContext.current.findActivity() as ComponentActivity)

/** The page has to be clear this long before the community dialog, so it never slips in between two sheets. */
private const val COMMUNITY_CLEAR_MS = 700L

/** The screen settles this long before the rating. */
private const val RATING_SETTLE_MS = 1_500L

/**
 * What the main screen brings by itself: one dialog or one card an app open, in the order of
 * [LaunchItem], and beside them the volunteer card, which takes no turn. The tabs read it as their [TopCardHost]; [LaunchDialogs] shows the dialogs.
 */
@Stable
internal class MainLaunch(
    private val context: Context,
    private val cards: TopCardViewModel,
    private val move: GroupMoveViewModel,
    private val members: MembershipViewModel,
    private val restart: RestartDialogState,
    /** The forced update is up. */
    private val blocked: () -> Boolean,
    private val onOpenTab: (MainTab) -> Unit,
) : TopCardHost {
    /** The community dialog, opened from its card. */
    var communityOpened by mutableStateOf(false)

    val facts: LaunchFacts
        get() =
            cards.facts(
                LaunchFacts(
                    forcedUpdate = blocked(),
                    restart = restart.open,
                    newGroup = move.ui != GroupMoveUi.Hidden,
                    groupAnswer = move.answer,
                    groupLikely = move.mayCome(context, members),
                ),
            )

    fun may(item: LaunchItem): Boolean = cards.mayOpen(item, facts)

    override fun card(place: CardPlace): TopCard? = cards.card(place, facts)

    override val awaited: Boolean get() = cards.noticeAwaited

    override fun shown(card: TopCard) = cards.shown(card)

    override fun close(card: TopCard) = cards.close(card)

    override fun act(card: TopCard) {
        when (card) {
            TopCard.Community -> communityOpened = true
            is TopCard.Notice ->
                when (val target = card.notice.button?.target) {
                    is NoticeTarget.Link -> openUrl(context, target.url)
                    is NoticeTarget.Page ->
                        onOpenTab(
                            when (target.place) {
                                CardPlace.CIRCLE -> MainTab.CIRCLE
                                CardPlace.CREW -> MainTab.GROUPS
                                CardPlace.APPS -> MainTab.APPS
                            },
                        )
                    null -> Unit
                }
        }
    }

    override fun need(place: CardPlace): VolunteerNeed? = if (place == CardPlace.CIRCLE) cards.openNeed else null

    override fun seeSpot(need: VolunteerNeed) = cards.askSpot(need.crewId)

    override val offerMay: Boolean get() = may(LaunchItem.OFFER)

    override fun offerStoodBack() = cards.offerStoodBack()

    override fun offerCame() = cards.offerCame()

    override val spot: String? get() = cards.spotAsked

    override fun spotReached() = cards.spotReached()
}

@Composable
internal fun rememberMainLaunch(
    cards: TopCardViewModel,
    move: GroupMoveViewModel,
    blocked: Boolean,
    onOpenTab: (MainTab) -> Unit,
): MainLaunch {
    val context = LocalContext.current
    val members = rememberMembership()
    val restart = LocalRestartDialog.current
    val isBlocked by rememberUpdatedState(blocked)
    val openTab by rememberUpdatedState(onOpenTab)
    return remember(cards, move, members, restart, context) {
        MainLaunch(context, cards, move, members, restart, { isBlocked }, { openTab(it) })
    }
}

/**
 * The dialogs the main screen opens by itself, each in its turn: the new testers group, the rating
 * and the community. [free] is false while the main screen has a question of its own up.
 */
@Composable
internal fun LaunchDialogs(
    launch: MainLaunch,
    cards: TopCardViewModel,
    move: GroupMoveViewModel,
    free: Boolean,
    onOpenApp: (String) -> Unit,
) {
    val restart = LocalRestartDialog.current
    val context = LocalContext.current
    val activity = context.findActivity()
    // The restart follows the person's own download, so it asks nobody; it still is this open's one.
    LaunchedEffect(restart.open, cards.taken) { if (restart.open) cards.take(LaunchItem.RESTART) }

    var ratingAsk by remember { mutableStateOf(DebugLooks.showRatingAsk) }
    if (ratingAsk) RatingAsk(onClose = { ratingAsk = false })
    // A value moment earned an ask: a beat for the screen to settle,
    // then Play's own card, and only if Play has none to show, the app's own dialog.
    // Collected rather than keyed on: asking clears the flag, and a key change would cancel the very
    // ask that cleared it.
    LaunchedEffect(activity) {
        ReviewMoment.askDue.collect { due ->
            if (!due || !ReviewMoment.stillDue(activity)) return@collect
            // Behind a card or another dialog it waits for the next open, over the end of the process too.
            if (!launch.may(LaunchItem.RATING)) ReviewMoment.standBack(activity)
            do {
                snapshotFlow { launch.may(LaunchItem.RATING) }.first { it }
                delay(RATING_SETTLE_MS)
            } while (!launch.may(LaunchItem.RATING))
            cards.take(LaunchItem.RATING)
            if (!ReviewMoment.askWithCard(activity)) ratingAsk = true
        }
    }

    val clear = free && !restart.covered && !ratingAsk && !launch.communityOpened
    GroupMoveHost(
        move,
        free = clear && launch.may(LaunchItem.NEW_GROUP),
        onShown = {
            cards.take(LaunchItem.NEW_GROUP)
            move.shown()
        },
        onOpenApp = onOpenApp,
    )

    // Any other dialog, sheet or Android prompt is a window of its own, so the page is not focused under it.
    val turn = clear && LocalWindowInfo.current.isWindowFocused && !cards.communityOpen && launch.may(LaunchItem.COMMUNITY)
    LaunchedEffect(turn) {
        if (!turn) return@LaunchedEffect
        delay(COMMUNITY_CLEAR_MS)
        cards.askCommunity()
    }
    // The forced update has the screen to itself; the dialog is there again once it is gone.
    if (launch.facts.forcedUpdate) return
    if (cards.communityOpen) {
        CommunityAsk(
            face = if (cards.lastCommunityAsk) CommunityFace.LAST else CommunityFace.ASKED,
            onPlace = cards::endCommunity,
            onNever = cards::endCommunity,
            onDismiss = cards::laterCommunity,
        )
    } else if (launch.communityOpened) {
        CommunityAsk(
            face = CommunityFace.OPENED,
            onPlace = {
                launch.communityOpened = false
                cards.endCommunity()
            },
            onNever = {},
            onDismiss = { launch.communityOpened = false },
        )
    }
}
