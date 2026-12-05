package com.eazyverse.testtrack.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.domain.Case
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.firstName
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Live
import com.eazyverse.testtrack.net.PostPage
import com.eazyverse.testtrack.net.acceptLater
import com.eazyverse.testtrack.net.check
import com.eazyverse.testtrack.net.fixPost
import com.eazyverse.testtrack.viewmodel.FeedKept
import com.eazyverse.testtrack.viewmodel.FeedPart
import com.eazyverse.testtrack.viewmodel.KeptStamp
import com.eazyverse.testtrack.viewmodel.LiveReload
import com.eazyverse.testtrack.viewmodel.PhoneChecks
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.attempt
import com.eazyverse.testtrack.viewmodel.caseOf
import com.eazyverse.testtrack.viewmodel.feedPartsFor
import com.eazyverse.testtrack.viewmodel.firstFailure
import com.eazyverse.testtrack.viewmodel.myReviewOf
import com.eazyverse.testtrack.viewmodel.newFeedSeed
import com.eazyverse.testtrack.viewmodel.postOf
import com.eazyverse.testtrack.viewmodel.rejectWithPicture
import com.eazyverse.testtrack.viewmodel.requestOf
import com.eazyverse.testtrack.viewmodel.waitingOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Circle's server-backed lists and actions. Reviews, verdicts and tix stay server-authoritative. */
class FeedViewModel : ViewModel() {
    var tab by mutableStateOf(FeedTab.FEEDBACK)
        private set

    var posts by mutableStateOf<List<ApiPost>>(emptyList())
        private set

    /**
     * The Feedback list: requests this account has not started, started meaning the app is
     * installed for it (step 1 done). Until then a request stays here, unchanged, whether or not
     * Install was tapped. One only taken is also in My reviews, which counts it as a step to do;
     * once installed it leaves here for My reviews alone. One given up or run out is offered again.
     */
    val openPosts: List<ApiPost> get() = posts.filter { it.myState == null || it.myState in notStarted }

    private val notStarted = setOf("claimed", "abandoned", "expired")

    /** The post to open one of my reviews through; see [postOf]. */
    fun postFor(review: MyReview): ApiPost = postOf(posts, review)

    /**
     * This account's own reviews, for the Mine tab, every one taken on, claimed included: a review
     * taken and not yet installed is a step this account still owes, so it is listed and counted
     * there as well as being offered on Feedback.
     */
    var mine by mutableStateOf<List<MyReview>>(emptyList())
        private set

    var loading by mutableStateOf(true)
        private set

    /** Only the reader's pull shows the refresh indicator; live reloads stay quiet. */
    var pulling by mutableStateOf(false)
        private set

    /** Loads started, and the newest of them that has finished, answered or failed. */
    var loadsStarted = 0
        private set
    var loadsFinished by mutableIntStateOf(0)
        private set

    /**
     * Whether a fetch from the server has finished since the app started, answered or failed.
     *
     * Saved data with something in it shows at once, but saved data that is empty is only last
     * time's answer: each tab waits for this before it says it has nothing, so "nothing has
     * happened yet" is never shown from memory and then contradicted.
     */
    var answered by mutableStateOf(false)
        private set

    /** Set once the API has refused us for good, so the screen can say so rather than spin. */
    var offline by mutableStateOf(false)
        private set

    /**
     * Nobody is signed in, so the three personal halves of this tab are empty.
     *
     * The posts are not: they read without an account, and they are the whole reason somebody
     * without one is allowed in here at all.
     */
    var signedOut by mutableStateOf(false)
        private set

    fun show(next: FeedTab) {
        tab = next
    }

    /** The review or case last decided, by id, so its page knows to close. */
    var decided by mutableStateOf<String?>(null)
        private set

    /** Reviews of this account's apps, waiting to be accepted or refused. */
    var waiting by mutableStateOf<List<Waiting>>(emptyList())
        private set

    /** Cases this account is eligible to help decide. */
    var disputes by mutableStateOf<List<Case>>(emptyList())
        private set

    var busy by mutableStateOf(false)
        private set

    /** How many decisions are owed, for the badge on the tab. */
    val owed: Int get() = waiting.size + disputes.size

    /** Which app a waiting review is of, since a review only carries the post's id. */
    fun appNameFor(postId: String): String = posts.firstOrNull { it.id == postId }?.appName ?: "Your app"

    /** This account's own requests for feedback, with what each has had. */
    var requests by mutableStateOf<List<Request>>(emptyList())
        private set

    /** Where the next page of posts starts, or null when there is none. */
    private var cursor: String? = null
    private var paging = false

    /** Lists a server answer has filled, which a kept copy arriving late must never replace. */
    private val fresh = mutableSetOf<FeedPart>()

    /** The newest load that asked for each list; an older one's answer for it is dropped. */
    private val newest = mutableMapOf<FeedPart, Int>()

    /**
     * Fills lists that are still empty from what the phone kept; never replaces a server answer.
     * Read off the main thread; dropped if the session changed meanwhile, as it is then another account's.
     */
    private suspend fun seedFromPhone(afterFailure: Boolean = false) {
        val stamp = KeptStamp.take()
        val signedIn = ApiSession.signedIn
        val kept = withContext(Dispatchers.IO) { FeedKept.read(afterFailure, signedIn) }
        if (!stamp.holds()) return
        // Kept requests show at once. None kept means the tab waits for the server, so it never
        // says "nobody's asking" from memory and then has a card arrive under the words.
        if (FeedPart.POSTS !in fresh && posts.isEmpty()) {
            kept.posts?.takeIf { it.posts.isNotEmpty() }?.let {
                posts = it.posts
                cursor = it.nextCursor
                loading = false
            }
        }
        if (!signedIn) return
        if (FeedPart.MINE !in fresh && mine.isEmpty()) kept.mine?.let { mine = it.map { r -> myReviewOf(r, ::appNameFor) } }
        if (FeedPart.WAITING !in fresh && waiting.isEmpty()) {
            kept.waiting?.let { waiting = it.map { r -> waitingOf(r, posts, ::appNameFor) } }
        }
        if (FeedPart.DISPUTES !in fresh && disputes.isEmpty()) kept.disputes?.let { disputes = it.map(::caseOf) }
        if (FeedPart.REQUESTS !in fresh && requests.isEmpty()) kept.requests?.let { requests = it.map(::requestOf) }
    }

    init {
        viewModelScope.launch { seedFromPhone() }
    }

    /** Everything the tab shows, fetched together. Safe to call on every resume. */
    fun load(
        context: Context,
        fromPull: Boolean = false,
    ) = reload(context, FeedPart.entries.toSet(), fromPull)

    /** Just [parts]: a live update only refetches the lists it touched. */
    private fun reload(
        context: Context,
        parts: Set<FeedPart>,
        fromPull: Boolean = false,
    ) {
        if (fromPull && pulling) return
        if (fromPull) {
            pulling = true
            seed = newFeedSeed()
        }
        val load = ++loadsStarted
        parts.forEach { newest[it] = load }
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            try {
                // The posts come either way. Everything after them is about one account, so a
                // stranger gets the feed and nothing else, rather than an error page in front of
                // content the server was perfectly willing to hand over.
                val named = ApiAuth.ensure(context)
                signedOut = !named
                coroutineScope { fetch(context, parts, named, load) }
                offline = false
            } catch (e: ApiError) {
                // Only a pull to refresh answers back; a reload on open, resume or live update stays quiet.
                if (fromPull) Snacks.error(e.message)
                if (e.isAuth) signedOut = true else offline = true
            } catch (e: Exception) {
                offline = true
                if (fromPull) Snacks.offline()
                // No connection on the very first fetch: the kept copy stands in. Not for a server fault.
                if (e is java.io.IOException && !answered) seedFromPhone(afterFailure = true)
            } finally {
                loading = false
                answered = true
                if (load > loadsFinished) loadsFinished = load
                if (fromPull) {
                    holdShimmer(startedAt)
                    pulling = false
                }
            }
        }
    }

    /** All the asked-for lists in flight together; the posts are applied first, as the rest name apps from them. */
    private suspend fun CoroutineScope.fetch(
        context: Context,
        parts: Set<FeedPart>,
        named: Boolean,
        load: Int,
    ) {
        // Each is caught where it fails, so one failing cannot cancel the rest; the first failure is raised last.
        val page = if (FeedPart.POSTS in parts) async { attempt { Api.posts(seed) } } else null
        val reviews = if (named && FeedPart.MINE in parts) async { attempt { part { Api.myReviews() } } } else null
        val owed = if (named && FeedPart.WAITING in parts) async { attempt { part { Api.waiting() } } } else null
        val cases = if (named && FeedPart.DISPUTES in parts) async { attempt { part { Api.disputes() } } } else null
        val mineOwn = if (named && FeedPart.REQUESTS in parts) async { attempt { part { Api.myPosts() } } } else null
        val pageResult = page?.await()
        pageResult?.getOrNull()?.let { applyPosts(it, load) }
        if (!named) {
            mine = emptyList()
            waiting = emptyList()
            disputes = emptyList()
            requests = emptyList()
        }
        val reviewsResult = reviews?.await()
        val owedResult = owed?.await()
        val casesResult = cases?.await()
        val mineOwnResult = mineOwn?.await()
        reviewsResult?.getOrNull()?.let { applyMine(context, it, load) }
        owedResult?.getOrNull()?.let { if (took(FeedPart.WAITING, load)) waiting = it.map { r -> waitingOf(r, posts, ::appNameFor) } }
        casesResult?.getOrNull()?.let { if (took(FeedPart.DISPUTES, load)) disputes = it.map(::caseOf) }
        mineOwnResult?.getOrNull()?.let { if (took(FeedPart.REQUESTS, load)) requests = it.map(::requestOf) }
        firstFailure(pageResult, reviewsResult, owedResult, casesResult, mineOwnResult)?.let { throw it }
    }

    /** Whether [load] is still the newest to ask for [part]; if so its answer is the server's word on it. */
    private fun took(
        part: FeedPart,
        load: Int,
    ): Boolean {
        if (newest[part] != load) return false
        fresh += part
        return true
    }

    private fun applyPosts(
        page: PostPage,
        load: Int,
    ) {
        if (!took(FeedPart.POSTS, load)) return
        posts = page.posts
        cursor = page.next ?: page.nextCursor
        shuffled = page.next != null || page.nextCursor == null
        pagedPast = false
    }

    private suspend fun applyMine(
        context: Context,
        reviews: List<ApiReview>,
        load: Int,
    ) {
        if (!took(FeedPart.MINE, load)) return
        mine = reviews.map { r -> myReviewOf(r, ::appNameFor) }
        PhoneChecks.report(context.applicationContext, reviews)
        // A review of yours the developer accepted is a value moment; only fresh answers count.
        ReviewMoment.noteAccepted(context, reviews.filter { it.state == "approved" }.map { it.id }.toSet())
    }

    // The feed's own events, and yours: reviews of your posts, verdicts on yours, tix.
    private val live =
        LiveReload("circle", viewModelScope, every = LiveReload.SAFETY_NET_MS) { it.channel == "feed" || it.channel.startsWith("user:") }

    /**
     * The same news for a review, case or request opened on its own page, which borrows this
     * model. Its own listener rather than Circle's, so leaving one page and arriving at the other
     * cannot stop the one that has just started.
     */
    private val pageLive =
        LiveReload("check", viewModelScope, every = LiveReload.SAFETY_NET_MS) { it.channel == "feed" || it.channel.startsWith("user:") }

    fun startPageLive(context: Context) {
        if (!signedOut) pageLive.startBatched { onLive(context, it, quietPosts = false) }
    }

    fun stopPageLive() = pageLive.stop()

    /** Stable through paging and live updates; an explicit pull asks for a fresh shuffle. */
    private var seed = newFeedSeed()

    /** The server shuffles and pages with `after`; false for one that still pages newest first. */
    private var shuffled = true

    /** Somebody scrolled past the first page; a live refetch would cut the list back under them. */
    private var pagedPast = false

    fun startLive(context: Context) = live.startBatched { onLive(context, it, quietPosts = true) }

    /** Refetches only the lists the news touched. A reader scrolled past the first page keeps their posts. */
    private fun onLive(
        context: Context,
        events: List<Live.Event>,
        quietPosts: Boolean,
    ) {
        var parts = feedPartsFor(events, requests.map { it.id }.toSet())
        if (quietPosts && pagedPast) parts = parts - FeedPart.POSTS
        if (parts.isNotEmpty()) reload(context, parts)
    }

    fun stopLive() = live.stop()

    /** The next page of posts, when the list reaches its end. */
    fun loadMore() {
        val from = cursor ?: return
        if (paging || pulling) return
        pagedPast = true
        val generation = newest[FeedPart.POSTS]
        paging = true
        viewModelScope.launch {
            try {
                val page = if (shuffled) Api.posts(seed, after = from) else Api.posts(seed, before = from)
                if (generation != newest[FeedPart.POSTS]) return@launch
                val seen = posts.map { it.id }.toSet()
                posts = posts + page.posts.filter { it.id !in seen }
                cursor = if (shuffled) page.next else page.nextCursor
            } catch (_: Exception) {
                // The next scroll to the end asks again.
            } finally {
                paging = false
            }
        }
    }

    /** Close one of your requests and take back what was held for the slots nobody took. */
    fun closeRequest(
        context: Context,
        id: String,
    ) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val closed = Api.closePost(id)
                // The tix coming back is the one thing the screen does not show.
                if (closed.refunded > 0) Snacks.done("Closed. Your ${closed.refunded} tix are back.")
                load(context)
                MyAppsChanged.tell()
            } catch (e: ApiError) {
                Snacks.error(e.message)
            } catch (_: Exception) {
                Snacks.offline { closeRequest(context, id) }
            } finally {
                busy = false
            }
        }
    }

    /** The app testers could not install is fixed: tell them, and put a paused request back on the feed. */
    fun fixRequest(
        context: Context,
        id: String,
        unlisted: Boolean,
    ) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                Api.fixPost(id, unlisted)
                Snacks.done("Done. The testers were told.")
                load(context)
            } catch (e: ApiError) {
                Snacks.error(e.message)
            } catch (_: Exception) {
                Snacks.offline { fixRequest(context, id, unlisted) }
            } finally {
                busy = false
            }
        }
    }

    /** One personal part: null when it failed and the list keeps what it had. An auth refusal ends the load. */
    private suspend fun <T> part(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: ApiError) {
            if (e.isAuth) throw e
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Kept as it was; the next load tries again. With no connection on the first load, the kept copy.
            if (e is java.io.IOException && !answered) seedFromPhone(afterFailure = true)
            null
        }

    /** Accept a review of your app. The reviewer is paid and the post is one closer to done. */
    fun approve(
        context: Context,
        review: Waiting,
    ) = decide(context, review.id, Snack("Accepted. ${review.firstName} has been paid.", SnackTone.DONE)) { Api.approve(review.id) }

    /**
     * Refuse one, which is not free.
     *
     * Three members decide it and the loser funds them, so the screen says the stake before the
     * button is pressed rather than after the tix have gone.
     */
    fun reject(
        context: Context,
        review: Waiting,
        reason: String,
        picture: Uri? = null,
    ) = decide(context, review.id, Snack("Refused. Three members will decide it.")) {
        rejectWithPicture(context, review.id, reason, picture)
    }

    /** Can't find it on Play: ask its reviewer for a new screenshot. Once per review. */
    fun askAgain(
        context: Context,
        review: Waiting,
    ) = decide(context, review.id, Snack("Asked for a new screenshot. They have ${FeedRules.RECHECK_HOURS} hours.")) {
        Api.check(review.id)
    }

    /** Accept a review you refused, while the members are still deciding. The reviewer is paid. */
    fun acceptLater(
        context: Context,
        reviewId: String,
        name: String = "The reviewer",
    ) = decide(context, reviewId, Snack("Accepted. $name has been paid.", SnackTone.DONE)) { Api.acceptLater(reviewId) }

    /** Come down on one side of a case between two other people. */
    fun vote(
        context: Context,
        dispute: Case,
        forReviewer: Boolean,
    ) = decide(context, dispute.id, null) { Api.vote(dispute.id, forReviewer) }

    /**
     * One decision, one reload, one place failure is handled.
     *
     * Reloaded rather than patched, because a vote can close a case and a case closing moves
     * somebody's tix, and neither of those is one row on this screen.
     */
    private fun decide(
        context: Context,
        id: String,
        done: Snack?,
        block: suspend () -> Unit,
    ) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
                done?.let(Snacks::show)
                // Decided, so its page has nothing left to ask; it closes on this.
                decided = id
                load(context)
                MyAppsChanged.tell()
            } catch (e: ApiError) {
                Snacks.error(e.message)
            } catch (_: Exception) {
                Snacks.offline { decide(context, id, done, block) }
            } finally {
                busy = false
            }
        }
    }
}
