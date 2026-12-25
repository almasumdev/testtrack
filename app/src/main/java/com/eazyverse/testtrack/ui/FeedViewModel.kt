package com.eazyverse.testtrack.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.net.Answer
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Decided
import com.eazyverse.testtrack.net.KeptDecisions
import com.eazyverse.testtrack.net.Live
import com.eazyverse.testtrack.net.PostPage
import com.eazyverse.testtrack.net.fixPost
import com.eazyverse.testtrack.viewmodel.AnsweredHere
import com.eazyverse.testtrack.viewmodel.FeedAnswers
import com.eazyverse.testtrack.viewmodel.FeedKept
import com.eazyverse.testtrack.viewmodel.FeedPart
import com.eazyverse.testtrack.viewmodel.KeptStamp
import com.eazyverse.testtrack.viewmodel.LiveReload
import com.eazyverse.testtrack.viewmodel.PhoneChecks
import com.eazyverse.testtrack.viewmodel.ReviewAnswered
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.attempt
import com.eazyverse.testtrack.viewmodel.feedPartsFor
import com.eazyverse.testtrack.viewmodel.firstFailure
import com.eazyverse.testtrack.viewmodel.keepOnFailure
import com.eazyverse.testtrack.viewmodel.myReviewOf
import com.eazyverse.testtrack.viewmodel.newFeedSeed
import com.eazyverse.testtrack.viewmodel.postOf
import com.eazyverse.testtrack.viewmodel.requestOf
import com.eazyverse.testtrack.viewmodel.requestsAfter
import com.eazyverse.testtrack.viewmodel.waitingOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Circle's server-backed lists and actions. Reviews, decisions and tix stay server-authoritative. */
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

    /**
     * What the phone kept of the feed, never drawn in the list while online; only a lookup, so a
     * review opened or named before the posts answer lands still finds its post.
     */
    private var keptPosts: List<ApiPost> = emptyList()
    private val known: List<ApiPost> get() = posts.ifEmpty { keptPosts }

    /** The post to open one of my reviews through; see [postOf]. */
    fun postFor(review: MyReview): ApiPost = postOf(known, review)

    /**
     * This account's own reviews, for the Mine tab, every one taken on, claimed included: a review
     * taken and not yet installed is a step this account still owes, so it is listed and counted
     * there as well as being offered on Feedback.
     */
    var mine by mutableStateOf<List<MyReview>>(emptyList())
        private set

    /** True until the posts answer lands (or fails): the Feedback list's own shimmer, not held by the other lists. */
    var postsLoading by mutableStateOf(true)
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

    /** The reviews answered here, so an older answer does not bring a row back. */
    private val answeredHere = AnsweredHere()
    val decidedHere: Set<String> get() = answeredHere.ids

    /** Whether the server has said what is waiting, so a review missing from [waiting] is really gone. */
    val waitingAnswered: Boolean get() = FeedPart.WAITING in answers

    /** Reviews of this account's apps, waiting to be accepted or refused. */
    var waiting by mutableStateOf<List<Waiting>>(emptyList())
        private set

    var busy by mutableStateOf(false)
        private set

    /** Which app a waiting review is of, since a review only carries the post's id. */
    fun appNameFor(postId: String): String = known.firstOrNull { it.id == postId }?.appName ?: tr(R.string.circle_your_app)

    private fun hasAnswer(part: FeedPart) = answered || part in answers

    /** My reviews shimmer only with nothing kept and no answer yet; a kept copy, any age, shows at once. */
    val mineLoading: Boolean get() = !signedOut && mine.isEmpty() && !hasAnswer(FeedPart.MINE)

    /** To check, likewise: shimmer only while the list is empty and not yet answered. */
    val waitingLoading: Boolean get() = !signedOut && waiting.isEmpty() && !hasAnswer(FeedPart.WAITING)

    /** This account's own requests for feedback, with what each has had. */
    var requests by mutableStateOf<List<Request>>(emptyList())
        private set

    /** Where the next page of posts starts, or null when there is none. */
    private var cursor: String? = null
    private var paging = false

    /** Which lists a server answer has filled (a kept copy arriving late must never replace one), and the newest load for each. */
    private val answers = FeedAnswers()

    /**
     * Fills lists that are still empty from what the phone kept; never replaces a server answer.
     * Read off the main thread; dropped if the session changed meanwhile, as it is then another account's.
     */
    private suspend fun seedFromPhone(afterFailure: Boolean = false) {
        val stamp = KeptStamp.take()
        val signedIn = ApiSession.signedIn
        val kept = withContext(Dispatchers.IO) { FeedKept.read(afterFailure, signedIn) }
        if (!stamp.holds()) return
        kept.posts?.let { if (keptPosts.isEmpty()) keptPosts = it.posts }
        // Kept requests are drawn only offline or after a failed fetch. Online the tab shimmers until
        // the server answers, so it never says "nobody's asking" from memory and then has a card arrive.
        if (kept.showPosts && FeedPart.POSTS !in answers && posts.isEmpty()) {
            kept.posts?.takeIf { it.posts.isNotEmpty() }?.let {
                posts = it.posts
                cursor = it.nextCursor
                postsLoading = false
            }
        }
        if (!signedIn) return
        if (FeedPart.MINE !in answers && mine.isEmpty()) kept.mine?.let { mine = it.map { r -> myReviewOf(r, ::appNameFor) } }
        if (FeedPart.WAITING !in answers && waiting.isEmpty()) {
            kept.waiting?.let { waiting = answeredHere.keep(it, 0) { r -> r.id }.map { r -> waitingOf(r, known, ::appNameFor) } }
        }
        if (FeedPart.REQUESTS !in answers && requests.isEmpty()) kept.requests?.let { requests = it.map(::requestOf) }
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
        answers.asked(parts, load)
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            // Only the newest load speaks for the screen's state; an older one finishing late stays out of it.
            val newest = { load == loadsStarted }
            try {
                // The posts come either way. Everything after them is about one account, so a
                // stranger gets the feed and nothing else, rather than an error page in front of
                // content the server was perfectly willing to hand over. A session that could not
                // be made (no connection, a refused exchange) is not a stranger: it is raised before any
                // request, since posts fetched without a token would replace what the member has.
                val named = ApiAuth.ensure(context)
                if (newest()) signedOut = !named
                coroutineScope { fetch(context, parts, named, load) }
                if (newest()) offline = false
            } catch (e: ApiError) {
                // Only a pull to refresh answers back; a reload on open, resume or live update stays quiet.
                if (fromPull) Snacks.error(e.message)
                if (newest()) {
                    if (e.isAuth) signedOut = true else offline = true
                }
            } catch (e: Exception) {
                if (newest()) offline = true
                if (fromPull) Snacks.offline()
                // No connection on the very first fetch: the kept copy stands in. Not for a server fault.
                if (e is java.io.IOException && !answered) seedFromPhone(afterFailure = true)
            } finally {
                if (answers.newestFor(FeedPart.POSTS) == load) postsLoading = false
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
        // A personal list is applied the moment its own answer lands, so no tab waits on a slower sibling.
        val page = if (FeedPart.POSTS in parts) async { attempt { Api.posts(seed) } } else null
        val reviews =
            personal(named && FeedPart.MINE in parts, { Api.myReviews() }) {
                namesReady(it, page)
                applyMine(context, it, load)
            }
        val owed =
            personal(named && FeedPart.WAITING in parts, { Api.waiting() }) {
                namesReady(it, page)
                if (answers.took(FeedPart.WAITING, load)) {
                    waiting = answeredHere.keep(it, load) { w -> w.id }.map { w -> waitingOf(w, known, ::appNameFor) }
                }
            }
        val mineOwn =
            personal(named && FeedPart.REQUESTS in parts, { Api.myPosts() }) {
                if (answers.took(FeedPart.REQUESTS, load)) requests = it.map(::requestOf)
            }
        val pageResult = page?.await()
        pageResult?.getOrNull()?.let { applyPosts(it, load) }
        // The Feedback list stops shimmering the moment its own answer is in, whichever way it went.
        // Only the newest load that asked for the posts speaks for them: a partial or superseded one stays out of it.
        if (answers.newestFor(FeedPart.POSTS) == load) {
            pageResult?.exceptionOrNull()?.let { e ->
                if (!(e is ApiError && e.isAuth)) offline = true
                if (e is java.io.IOException && !answered) seedFromPhone(afterFailure = true)
            }
            postsLoading = false
        }
        if (!named) {
            mine = emptyList()
            waiting = emptyList()
            requests = emptyList()
        }
        val reviewsResult = reviews?.await()
        val owedResult = owed?.await()
        val mineOwnResult = mineOwn?.await()
        firstFailure(pageResult, reviewsResult, owedResult, mineOwnResult)?.let { throw it }
    }

    /** One personal list, fetched and applied on its own the moment its answer lands; null when not asked for. */
    private fun <T> CoroutineScope.personal(
        asked: Boolean,
        call: suspend () -> T,
        apply: suspend (T) -> Unit,
    ): Deferred<Result<T?>>? = if (asked) async { attempt { part(call) }.also { r -> r.getOrNull()?.let { apply(it) } } } else null

    /** A review that does not name its app is named from the posts, so wait for them; otherwise no need. */
    private suspend fun namesReady(
        rows: List<ApiReview>,
        page: Deferred<*>?,
    ) {
        if (rows.any { it.appName.isBlank() }) page?.await()
    }

    private fun applyPosts(
        page: PostPage,
        load: Int,
    ) {
        if (!answers.took(FeedPart.POSTS, load)) return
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
        if (!answers.took(FeedPart.MINE, load)) return
        mine = reviews.map { r -> myReviewOf(r, ::appNameFor) }
        PhoneChecks.report(context.applicationContext, reviews)
        // A review of yours the developer accepted is a value moment; only fresh answers count.
        ReviewMoment.noteAccepted(context, reviews.filter { it.state == "approved" }.map { it.id }.toSet())
    }

    // The feed's own events, and yours: reviews of your posts, decisions on yours, tix.
    private val live =
        LiveReload("circle", viewModelScope, every = LiveReload.SAFETY_NET_MS) { it.channel == "feed" || it.channel.startsWith("user:") }

    /**
     * The same news for a review or request opened on its own page, which borrows this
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
        val generation = answers.newestFor(FeedPart.POSTS)
        paging = true
        viewModelScope.launch {
            try {
                val page = if (shuffled) Api.posts(seed, after = from) else Api.posts(seed, before = from)
                if (generation != answers.newestFor(FeedPart.POSTS)) return@launch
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
                if (closed.refunded > 0) Snacks.done(trn(R.plurals.circle_snack_closed, closed.refunded))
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
                Snacks.done(tr(R.string.circle_snack_fixed))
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
    private suspend fun <T> part(block: suspend () -> T): T? = keepOnFailure(block) { if (!answered) seedFromPhone(afterFailure = true) }

    /**
     * One decision, one reload, one place failure is handled.
     *
     * Once the server has accepted it, and never before, the review comes off the lists here, so
     * they are right at once. Then reloaded as well, because a decision moves tix and counts that
     * this screen does not work out for itself.
     */
    internal fun decide(
        context: Context,
        id: String,
        answer: Answer,
        done: Snack?,
        block: suspend () -> Unit,
    ) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            val session = ApiSession.generation
            try {
                block()
                val decided = Decided(id, answer, waiting.firstOrNull { it.id == id }?.packageName.orEmpty())
                // The kept copies first, so nothing read from here on has the old row.
                withContext(Dispatchers.IO) { KeptDecisions.record(decided, session) }
                done?.let(Snacks::show)
                // Off the lists here, ahead of the reload.
                answeredHere.add(id, loadsStarted)
                waiting = waiting.filterNot { it.id == id }
                requests = requestsAfter(requests, decided)
                load(context)
                ReviewAnswered.tell(decided)
                MyAppsChanged.tell()
            } catch (e: ApiError) {
                Snacks.error(e.message)
                // It may be answered already, on another phone or by the clock: read again, so its row goes.
                load(context)
                MyAppsChanged.tell()
            } catch (_: Exception) {
                Snacks.offline { decide(context, id, answer, done, block) }
            } finally {
                busy = false
            }
        }
    }
}
