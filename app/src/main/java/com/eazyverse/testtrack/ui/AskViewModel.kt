package com.eazyverse.testtrack.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.MOVE_NOT_VISIBLE
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Listing
import com.eazyverse.testtrack.net.PostIn
import com.eazyverse.testtrack.viewmodel.LiveReload
import com.eazyverse.testtrack.viewmodel.needsGroupMove
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Asking for feedback on one of your apps: what to look at, how many reviews and what each pays.
 *
 * Always for an app on My apps, picked from Circle or opened from the app's own page, so its name,
 * icon and track are known before this opens. Somebody signed out is asked to sign in before they
 * get here, which is what keeps every request tied to an app that has its icon.
 */
class AskViewModel : ViewModel() {
    var found by mutableStateOf<Listing?>(null)
        private set

    /** Live on Play, rather than in closed testing: from the app, never asked again here. */
    var isLive by mutableStateOf(true)
        private set

    var posting by mutableStateOf(false)
        private set

    /** The app is not verified yet. Said on the page so nobody forgets. */
    var unchecked by mutableStateOf(false)
        private set

    /** The session ran out while posting: sign in again, then post again. */
    var needsSignIn by mutableStateOf(false)
        private set
    var authPromptId by mutableStateOf(0)
        private set

    var ask by mutableStateOf("")
    var reward by mutableStateOf(FeedRules.MIN_REWARD)
        private set
    var reviewCount by mutableStateOf(FeedRules.REVIEWS_BOUGHT)
        private set

    /** What each reviewer gives. Written or detailed raises the least a review may pay. */
    var feedback by mutableStateOf(FeedRules.Feedback.STARS)
        private set

    /** A detailed request's ready-written reviews, as typed; blank ones are not sent. */
    val readyTexts = mutableStateListOf<String>()

    fun changeReward(value: Int) {
        reward = value.coerceIn(feedback.least, FeedRules.MAX_REWARD)
    }

    fun changeReviewCount(value: Int) {
        reviewCount = value.coerceIn(FeedRules.MIN_REVIEWS, FeedRules.MAX_REVIEWS)
        // Fewer reviews than ready ones: the empty ones go; written ones stay for the owner to choose.
        while (readyTexts.size > reviewCount && readyTexts.last().isBlank()) readyTexts.removeAt(readyTexts.lastIndex)
    }

    /** A level lifts the pay to its least; leaving detailed takes the ready reviews with it. */
    fun chooseFeedback(level: FeedRules.Feedback) {
        feedback = level
        if (reward < level.least) reward = level.least
        if (level != FeedRules.Feedback.DETAILED) readyTexts.clear()
    }

    fun addReady() {
        if (readyTexts.size < reviewCount) readyTexts.add("")
    }

    fun editReady(
        index: Int,
        text: String,
    ) {
        if (index in readyTexts.indices) readyTexts[index] = text
    }

    fun removeReady(index: Int) {
        if (index in readyTexts.indices) readyTexts.removeAt(index)
    }

    private val ready: List<String> get() = readyTexts.map { it.trim() }.filter { it.isNotEmpty() }

    /** What is wrong with each ready review, by its place in [readyTexts]; null where nothing is. */
    val readyErrors: List<String?> get() = readyErrors(readyTexts)

    /** Each filled one long enough, all different, and no more of them than reviews asked for. */
    private val readyOk: Boolean get() = ready.size <= reviewCount && readyErrors.all { it == null }

    /**
     * Read when the page opens and again whenever the balance changes, so the cost line can say
     * what you have. Null until the first read has answered.
     */
    var tix by mutableStateOf<Int?>(null)
        private set

    /** What stops the request going up, for the hint over the button; null while the balance is unknown. */
    val blockReason: AskBlock? get() = askBlock(tix, cost, readyOk, toMove)

    /** How many tix the request is short by, for the hint. */
    val shortBy: Int get() = tix?.let { (cost - it).coerceAtLeast(0) } ?: 0

    init {
        refreshBalance()
    }

    // The balance is the server's: a payout or a refund while this page is open shows at once.
    private val live =
        LiveReload("ask", viewModelScope) { it.channel.startsWith("user:") && it.type == "tix.changed" }

    fun startLive() {
        if (ApiSession.signedIn) live.start { refreshBalance() }
    }

    fun stopLive() = live.stop()

    private fun refreshBalance() {
        if (ApiSession.signedIn) viewModelScope.launch { runCatching { tix = Api.me().tix } }
    }

    private fun requestSignIn() {
        authPromptId++
        needsSignIn = true
    }

    fun dismissSignIn() {
        needsSignIn = false
    }

    fun signedIn() {
        needsSignIn = false
        if (!ApiSession.signedIn) {
            Snacks.show(
                Snack(
                    tr(R.string.circle_ask_sign_in_failed),
                    SnackTone.ERROR,
                    SnackAction(tr(R.string.circle_sign_in), ::requestSignIn),
                    key = SNACK,
                ),
            )
            return
        }
        refreshBalance()
    }

    val cost: Int get() = FeedRules.postCost(reward, reviewCount)

    private val inRange: Boolean get() = reward in FeedRules.MIN_REWARD..FeedRules.MAX_REWARD

    val canPost: Boolean
        get() = found != null && tix != null && blockReason == null && inRange && reward >= feedback.least && !posting

    /** The app on My apps this request is for. */
    var appId by mutableStateOf<String?>(null)
        private set

    /** The app on My apps this is for: its track known, nothing to look up. */
    fun useApp(app: AppEntry) {
        behind = app.needsGroupMove
        if (appId == app.id) return
        appId = app.id
        isLive = app.live
        found = Listing(`package` = app.pkg, name = app.name, icon = app.icon, developer = app.developer)
        unchecked = !app.verified
        moveFirst = null
        Snacks.dismiss(SNACK)
    }

    private var pendingRequest: PostIn? = null

    /** The app is on an older testers group, as My apps has it. */
    private var behind by mutableStateOf(false)

    /** The server's sentence once it refused because this app has to move to the current group. */
    var moveFirst by mutableStateOf<String?>(null)
        private set

    /** The app has to be given our new testers group before anything can be asked for it. */
    val toMove: Boolean get() = behind || moveFirst != null

    /** Play shows the app to the new group: what was typed is still here to send. */
    fun moved() {
        behind = false
        moveFirst = null
    }

    fun post(onDone: () -> Unit) {
        val app = found
        if (app == null || !canPost) return
        val request =
            PostIn(
                appName = app.name,
                packageName = app.`package`,
                ask = ask.trim(),
                reward = reward,
                reviewsBought = reviewCount,
                isLive = isLive,
                appId = appId,
                feedback = feedback.wire,
                readyTexts = if (feedback == FeedRules.Feedback.DETAILED) ready else emptyList(),
            )
        val operation =
            pendingRequest?.takeIf { it.copy(requestId = null) == request }
                ?: request
                    .copy(
                        requestId =
                            java.util.UUID
                                .randomUUID()
                                .toString(),
                    ).also { pendingRequest = it }
        posting = true
        moveFirst = null
        Snacks.dismiss(SNACK)
        viewModelScope.launch {
            runCatching {
                // Older servers silently ignore unknown fields; never charge an unintended review count.
                val options =
                    try {
                        Api.feedbackOptions()
                    } catch (error: ApiError) {
                        if (error.status != 404) throw error
                        null
                    }
                // An older server would take the request as stars and say nothing.
                check(request.feedback == FeedRules.Feedback.STARS.wire || (options?.version ?: 0) >= FeedRules.FEEDBACK_OPTIONS) {
                    tr(R.string.circle_ask_no_written)
                }
                if (options == null) {
                    check(request.reviewsBought == FeedRules.REVIEWS_BOUGHT) {
                        trn(R.plurals.circle_ask_no_custom_count, FeedRules.REVIEWS_BOUGHT)
                    }
                    // The previous API requires a question, even for general feedback.
                    Api.createPost(operation.copy(ask = request.ask.ifBlank { GENERAL_ASK }))
                } else {
                    check(options.version >= 2 && request.reviewsBought in options.minReviews..options.maxReviews) {
                        trn(R.plurals.circle_ask_bad_count, options.maxReviews, options.minReviews, options.maxReviews)
                    }
                    Api.createPost(operation)
                }
            }.onSuccess {
                pendingRequest = null
                MyAppsChanged.tell()
                onDone()
            }.onFailure {
                if (it is CancellationException) throw it
                if (it is ApiError && it.isAuth) {
                    requestSignIn()
                } else if (it is ApiError && it.key == MOVE_NOT_VISIBLE) {
                    moveFirst = it.message
                } else {
                    // A refusal this version can't get past says so, with nothing to try again.
                    val stuck = it is IllegalStateException
                    val why = if (stuck) it.message.orEmpty() else whyNot(it)
                    val said = tr(R.string.common_join_sentences, tr(R.string.circle_ask_failed), why)
                    say(said, if (stuck) null else ({ post(onDone) }))
                }
            }
            posting = false
        }
    }

    /**
     * What to say about a failure. The app is on My apps already, so nothing here is looked up on
     * Play; the server's own sentence is shown as it is.
     */
    private fun whyNot(error: Throwable): String = if (error is ApiError) error.message else tr(R.string.circle_check_connection)

    /** Why the last try did not post, said once; the next try or another app takes it away. */
    private fun say(
        text: String,
        retry: (() -> Unit)?,
    ) = Snacks.show(Snack(text, SnackTone.ERROR, retry?.let { SnackAction(Snacks.TRY_AGAIN, it) }, key = SNACK))

    private companion object {
        const val SNACK = "ask"
    }
}

/** Why the button waits, for the hint over it. */
enum class AskBlock {
    /** The app still has to be given our new testers group. */
    GROUP,

    /** A ready review is too short or the same as another, or there are more than reviews. */
    READY,

    /** The request costs more than the balance. */
    SHORT,
}

/**
 * What stops a request going up, the first one on the page first: the app's testers group is at the
 * top, and the ready reviews sit above the price. Nothing else while the balance is still unknown,
 * when the button simply waits.
 */
internal fun askBlock(
    tix: Int?,
    cost: Int,
    readyOk: Boolean,
    toMove: Boolean = false,
): AskBlock? =
    when {
        toMove -> AskBlock.GROUP
        tix == null -> null
        !readyOk -> AskBlock.READY
        cost > tix -> AskBlock.SHORT
        else -> null
    }

/**
 * Each ready review's problem, in place: blank is fine (it is not sent), short says how far it got,
 * and one the same as an earlier one (ignoring case and the ends) names that one.
 */
internal fun readyErrors(texts: List<String>): List<String?> {
    val least = FeedRules.Feedback.DETAILED.chars
    val seen = mutableMapOf<String, Int>()
    return texts.mapIndexed { i, text ->
        val key = text.trim().lowercase(Locale.ROOT)
        if (key.isEmpty()) return@mapIndexed null
        val first = seen.getOrPut(key) { i }
        val length = plainLength(text)
        when {
            length < least -> trn(R.plurals.circle_ready_short, least, length, least)
            first != i -> tr(R.string.circle_ready_same, first + 1)
            else -> null
        }
    }
}
