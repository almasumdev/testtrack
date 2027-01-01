package com.eazyverse.testtrack.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.network.HttpException
import coil.request.ImageRequest
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.viewmodel.NotifySwitch
import com.eazyverse.testtrack.viewmodel.proofSource
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * What each list adds above its first card.
 *
 * Half a gutter rather than a whole one, and the missing half is not missing: the tab row keeps
 * its own space below the pill, and the two together are the single gutter that shows on screen.
 * Every list here uses it, so switching tabs does not move the first card. Signed out there is no
 * tab row, and the first card sits this far below the app bar.
 */
private val ListTop = 12.dp

/** The room between two cards of the list. */
private val ListGap = 8.dp

/**
 * Circle: the community front page.
 *
 * Feedback, your own reviews and what is waiting on you sit under one heading rather than as places
 * in the bar, so the bottom nav stays at five tabs.
 *
 * Everything here runs against [FeedViewModel]'s in-memory list. See its own note for why that is
 * deliberate rather than unfinished.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    onAsk: () -> Unit = {},
    /** The list of apps that [onAsk] opens is on its way. */
    askBusy: Boolean = false,
    onReview: (String) -> Unit = {},
    onSignIn: () -> Unit = {},
    /** Signed out and tapped Review on a card: asked for an account with that reason. */
    onSignInToReview: () -> Unit = onSignIn,
    /** Open a review of your app, or a case, on a page of its own, by id. */
    onCheck: (String) -> Unit = {},
    /** The requests were asked for again by hand: what stands over them is asked for again too. */
    onReload: () -> Unit = {},
    vm: FeedViewModel = viewModel(),
) {
    val membership = rememberMembership()
    val context = LocalContext.current

    // Reloaded on every arrival rather than once. Coming back from a review is the commonest way
    // to reach this screen, and the counts on it have just changed.
    LaunchedEffect(Unit) { vm.load(context) }
    // New requests, reviews of yours and their answers arrive while the tab is open.
    WhileShown(onShow = { vm.startLive(context) }, onHide = vm::stopLive)

    var feedbackRefresh by remember { mutableIntStateOf(0) }
    val feedbackList = key(feedbackRefresh) { rememberLazyListState() }

    // Near the end of the list, the next page: the first twenty were all there ever was.
    val nearEnd by remember(feedbackList) {
        derivedStateOf {
            val info = feedbackList.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, vm.pulling) { if (nearEnd && !vm.pulling) vm.loadMore() }

    // Notifications, offered once and only once there is something of this account's in
    // Feedback to hear about: a request out, or a review taken on. Offered in our own words
    // first, and the system's question only follows an Allow: a prompt out of nowhere is a
    // permission for nothing in particular, which is the one people refuse.
    val notify = rememberTurnOnNotifications()
    val involved = vm.requests.isNotEmpty() || vm.mine.isNotEmpty()
    var offeringNotify by rememberSaveable { mutableStateOf(false) }
    // One thing by itself an app open: behind a card or another dialog the offer waits for the next one.
    val launch = LocalTopCard.current
    val offerMay = launch?.offerMay ?: true
    LaunchedEffect(involved, offerMay) {
        if (!involved || !notify.canAsk) return@LaunchedEffect
        val prefs = context.getSharedPreferences("feedback_notify", Context.MODE_PRIVATE)
        if (NotifySwitch.on || prefs.getBoolean("asked", false)) return@LaunchedEffect
        if (offerMay) {
            prefs.edit().putBoolean("asked", true).apply()
            launch?.offerCame()
            offeringNotify = true
        } else {
            launch?.offerStoodBack()
        }
    }
    if (offeringNotify) {
        Ask(
            title = tr(R.string.circle_notify_title),
            icon = Lucide.Bell,
            body = tr(R.string.circle_notify_body),
            confirm = tr(R.string.circle_notify_allow),
            dismiss = tr(R.string.circle_notify_not_now),
            onConfirm = {
                offeringNotify = false
                notify.tap()
            },
            onDismiss = { offeringNotify = false },
        )
    }

    // Mine and Waiting are this account's own; signed out there is no account, so no tabs for them.
    val shownTabs = if (vm.signedOut) listOf(FeedTab.FEEDBACK) else FeedTab.entries
    val tab = if (vm.tab in shownTabs) vm.tab else FeedTab.FEEDBACK

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // The tabs sit on the page rather than in a bar, with no title and no rule: the bottom bar
        // already says Circle, and space is what separates them from the first card. They are in
        // the topBar slot only so they stay put while the list moves under them.
        topBar = {
            Column {
                // The count is the one thing on this screen genuinely owed: reviews of this
                // account's apps. It shows from whichever tab you
                // are on rather than only from Waiting, because it is an alert, and an alert you
                // have to go looking for is not one. The tabs bring their own gutter and touch
                // padding, so nothing wraps them.
                // Signed out there is only Feedback, and one lone segment is not a choice: no row.
                if (shownTabs.size > 1) {
                    SegmentedTabs(
                        labels = shownTabs.map { it.label },
                        selected = shownTabs.indexOf(tab),
                        counts =
                            shownTabs.map {
                                when (it) {
                                    FeedTab.WAITING -> vm.waiting.size
                                    // Taken on and not yet sent, claimed included: each one is the reader's own next step.
                                    FeedTab.MINE -> vm.mine.count { r -> r.owesAction }
                                    else -> 0
                                }
                            },
                    ) { vm.show(shownTabs[it]) }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                FeedTab.FEEDBACK -> {
                    // Not a sign in prompt. The posts come back for anybody, so nothing here and
                    // offline means the server could not be got at.
                    val waiting = DebugLooks.holdLoading || vm.pulling || (vm.postsLoading && vm.posts.isEmpty())
                    RefreshBox(
                        isRefreshing = vm.pulling,
                        onRefresh = {
                            if (!vm.pulling) {
                                feedbackRefresh++
                                vm.load(context, fromPull = true)
                                onReload()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // A new pull starts on placeholders with a fresh list position. Reusing
                        // old keyed rows would anchor to an app after the shuffle moves it down.
                        key(feedbackRefresh) {
                            LoadSwap(waiting) { hold ->
                                val unreached = !hold && vm.offline && vm.posts.isEmpty()
                                val none = !hold && !vm.postsLoading && !unreached && vm.openPosts.isEmpty()
                                if (unreached) {
                                    UnderTopCard(CardPlace.CIRCLE) {
                                        RobotOffline(tr(R.string.circle_feed_offline), onRetry = {
                                            vm.load(context)
                                            onReload()
                                        })
                                    }
                                } else if (none) {
                                    UnderTopCard(CardPlace.CIRCLE) {
                                        RobotState(
                                            Prop.Music,
                                            tr(R.string.circle_feed_empty_title),
                                            tr(R.string.circle_feed_empty_body),
                                            action = tr(R.string.circle_ask_for_feedback),
                                            onAction = onAsk,
                                            actionBusy = askBusy,
                                        )
                                    }
                                } else {
                                    val rows = if (hold) rememberLazyListState() else feedbackList
                                    val card = rememberTopCard(CardPlace.CIRCLE, rows)
                                    val carded = card.inList
                                    LazyColumn(
                                        Modifier.fillMaxSize(),
                                        state = rows,
                                        contentPadding =
                                            PaddingValues(
                                                start = Gutter,
                                                // The cards' own item brings the gap under it, and its room above.
                                                top = if (carded) ListTop - ListGap else ListTop,
                                                end = Gutter,
                                                bottom = Gutter + dockRoom(),
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(ListGap),
                                    ) {
                                        topCard(card, before = ListGap, after = 0.dp, gutter = 0.dp, shown = carded)
                                        if (hold) items(SKELETON_ROWS) { FeedRequestLoadingCard() }
                                        items(if (hold) emptyList() else vm.openPosts, key = { it.id }) { post ->
                                            // Fades in, fades out and glides to its new place when the list changes.
                                            Box(Modifier.animateItem()) {
                                                // Group membership is required for closed testing only.
                                                FeedRequestCard(post) {
                                                    // Signed out, a review cannot be claimed: ask for the account first.
                                                    if (vm.signedOut) {
                                                        onSignInToReview()
                                                    } else if (post.isLive) {
                                                        onReview(Json.encodeToString(post))
                                                    } else {
                                                        membership.requireToInstall(context, post.packageName, post.testerGroup) {
                                                            onReview(Json.encodeToString(post))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                FeedTab.MINE ->
                    LoadSwap(DebugLooks.holdLoading || vm.mineLoading) { waiting ->
                        if (waiting) {
                            TicketLoadingList()
                            return@LoadSwap
                        }
                        MineBody(
                            reviews = vm.mine,
                            loading = vm.mineLoading,
                            signedOut = vm.signedOut,
                            onSignIn = onSignIn,
                            offline = vm.offline,
                            onRetry = { vm.load(context) },
                            onFind = { vm.show(FeedTab.FEEDBACK) },
                            onOpen = { review -> onReview(Json.encodeToString(vm.postFor(review))) },
                        )
                    }

                FeedTab.WAITING ->
                    LoadSwap(DebugLooks.holdLoading || vm.waitingLoading) { waiting ->
                        if (waiting) {
                            TicketLoadingList()
                            return@LoadSwap
                        }
                        WaitingBody(
                            reviews = vm.waiting,
                            loading = vm.waitingLoading,
                            onAsk = onAsk,
                            askBusy = askBusy,
                            offline = vm.offline,
                            onRetry = { vm.load(context) },
                            signedOut = vm.signedOut,
                            onOpenReview = { onCheck(it.id) },
                            onSignIn = onSignIn,
                        )
                    }
            }
        }
    }
}

/**
 * A proof screenshot, fetched with the session on it.
 *
 * Served by our API and refused without a token, so it cannot be an ordinary image URL. The
 * loader borrows the same OkHttp client every other call uses, which is what puts the token on
 * the request and refreshes it when it has expired.
 */
@Composable
fun ProofImage(
    ref: String,
    whole: Boolean = false,
) {
    val context = LocalContext.current
    // The one token-carrying loader the chat pictures use too, so they share a cache. An older
    // proof kept at Google needs no token: it is shared by link.
    val loader = rememberChatLoader()
    // In a thread's picture bubble the bubble has the corners, and hears when the file is gone.
    val frame = LocalProofFrame.current
    val corner = if (frame != null) 0.dp else 14.dp

    SubcomposeAsyncImage(
        model =
            ImageRequest
                .Builder(context)
                .data(proofSource(ref))
                .crossfade(true)
                .build(),
        contentDescription = tr(R.string.circle_proof_picture),
        imageLoader = loader,
        // A screenshot takes a moment on mobile data: its shape shimmers meanwhile.
        loading = {
            if (whole) {
                Skeleton(height = 320.dp, corner = corner)
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) { Skeleton(maxWidth, maxHeight, 10.dp) }
            }
        },
        // On a review's own page it is shown whole, at the width of the page. Anywhere smaller it
        // is cropped to its top, where the review is, since a shrunk-to-fit screenshot is
        // unreadable.
        modifier =
            if (whole) {
                Modifier.fillMaxWidth().clip(RoundedCornerShape(corner))
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(10.dp))
            },
        contentScale = if (whole) ContentScale.FillWidth else ContentScale.Crop,
        // Not found: the server deleted it once the review was over.
        onError = { error -> if (frame != null && (error.result.throwable as? HttpException)?.response?.code in GoneCodes) frame.onGone() },
    )
}

/** What the server answers for a picture whose file it no longer has. */
private val GoneCodes = setOf(404, 410)

/** One token-carrying loader for chat pictures, so a thumbnail and its viewer share one cache. */
private var chatLoader: ImageLoader? = null

@Composable
internal fun rememberChatLoader(): ImageLoader {
    val context = LocalContext.current.applicationContext
    return remember {
        chatLoader ?: ImageLoader
            .Builder(context)
            .okHttpClient { Api.images }
            .build()
            .also { chatLoader = it }
    }
}
