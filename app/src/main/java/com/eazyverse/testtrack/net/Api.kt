package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.EmulatorGate
import com.eazyverse.testtrack.domain.cacheUsable
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.domain.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Our own API, over the wire.
 *
 * The one place that knows about HTTP. Everything above works in the types from Wire.kt and in
 * [ApiError], and never sees a status code.
 *
 * An expired access token is refreshed once and the call retried, inside [send]. Doing that here
 * rather than in every caller is the whole reason this object exists: a fifteen minute token means
 * refreshing is ordinary rather than exceptional, and a screen that has to think about it is a
 * screen that will forget to.
 */
object Api {
    /** A null where a field has a default, such as a *_key, takes the default rather than failing the whole answer. */
    @PublishedApi internal val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    @PublishedApi internal val JSON = "application/json; charset=utf-8".toMediaType()

    /**
     * Shared, because an image loader needs the same client and the same token.
     *
     * A proof screenshot is served by this API and refused without a session, so it is fetched
     * through [images], which puts the session on it. See [ProofImage].
     */
    val http =
        OkHttpClient
            .Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .addInterceptor(EmulatorGate.stopWhileBlocked)
            .addInterceptor(ApiFeatures.header)
            .build()

    /**
     * The client for proof screenshots: [http] with the session's token added to every request,
     * and refreshed once on a 401, the same as [send] does for JSON.
     *
     * The image loader used to be handed [http] itself, which carries no token, so every proof
     * request was refused and no screenshot ever showed.
     */
    val images: OkHttpClient =
        http
            .newBuilder()
            .addInterceptor { chain ->
                // Our token is for our server only. An older proof kept at Google loads through
                // this client too, and Google has no business being handed it.
                if (!chain
                        .request()
                        .url
                        .toString()
                        .startsWith(BuildConfig.API_BASE)
                ) {
                    return@addInterceptor chain.proceed(chain.request())
                }

                fun withToken(token: String?) =
                    chain
                        .request()
                        .newBuilder()
                        .apply { token?.let { header("Authorization", "Bearer $it") } }
                        .build()
                val used = ApiSession.access
                val first = chain.proceed(withToken(used))
                if (first.code != 401 || ApiRefresh.quietly(used) != ApiRefresh.Swap.Ok) return@addInterceptor first
                first.close()
                chain.proceed(withToken(ApiSession.access))
            }.build()

    @PublishedApi internal fun url(path: String) = BuildConfig.API_BASE + path

    // ---------------------------------------------------------------- auth

    /** Trade a Google sign-in for our own pair, and remember it. */
    suspend fun signIn(
        idToken: String,
        deviceFp: String,
        inviteCode: String = "",
        generation: Long = ApiSession.generation,
    ): Tokens {
        val tokens =
            post<SessionIn, Tokens>(
                "/auth/session",
                SessionIn(idToken = idToken, deviceFp = deviceFp, timezone = TimeZone.getDefault().id, inviteCode = inviteCode),
                authed = false,
            )
        if (!ApiSession.remember(tokens, generation)) throw kotlinx.coroutines.CancellationException("Session changed")
        return tokens
    }

    fun signOut() {
        ApiSession.queueRevocation()
        ApiSession.clear()
        Live.reset()
    }

    internal suspend fun revoke(refresh: String) {
        sendText(
            Request
                .Builder()
                .url(url("/auth/logout"))
                .post(json.encodeToString(RefreshIn(refresh)).toRequestBody(JSON)),
            authed = false,
        )
    }

    // ---------------------------------------------------------------- me

    suspend fun me(): Me = get("/me")

    // ---------------------------------------------------------------- apps

    // ---------------------------------------------------------------- group

    /** The testers groups and their addresses. Public, so it is asked signed out too. */
    suspend fun testerGroups(): ApiTesterGroups = send(Request.Builder().url(url("/tester-groups")).get(), authed = false)

    /**
     * Whether this account is on the Google Group Play gates closed testing behind.
     *
     * Asked of our own server rather than of the Apps Script behind it. The server keeps a copy
     * of the member list, so this is usually a database read; when it is not, the server refreshes
     * the whole list and answers from that. The phone knowing the script's address at all was the
     * older arrangement, and it put the group's name, the failure wording and the retry policy in
     * two places. Only your own address is accepted, which is the server's rule, not a convenience here.
     * [afterJoin] marks a check that follows the person acting on the join steps. [group] is the
     * key of the group asked about.
     */
    suspend fun groupCheck(
        email: String,
        afterJoin: Boolean = false,
        group: String? = null,
    ): GroupOut = post("/group/check", GroupIn(email, afterJoin, group))

    // ---------------------------------------------------------------- feed

    /**
     * The feed in this reader's own shuffled order for [seed], which stays the same while it pages
     * ([after]). [before] pages a server that does not shuffle, which answers without `next`. The
     * first page is kept on the phone (see [lastPosts]); later pages are not.
     */
    suspend fun posts(
        seed: String,
        after: String? = null,
        before: String? = null,
    ): PostPage =
        when {
            after != null -> get("$POSTS?seed=$seed&after=$after")
            before != null -> get("$POSTS?seed=$seed&before=$before")
            else -> kept("$POSTS?seed=$seed", key = POSTS)
        }

    /** One number a tab for what waits on this account. Refused signed out. */
    suspend fun actions(): ApiActions = kept(ACTIONS)

    suspend fun feedbackOptions(): FeedbackOptions = get("/feed/options")

    suspend fun createPost(body: PostIn): ApiPost = post("/feed/posts", body)

    /** The reader's own requests, open or closed, each with every review it has had. */
    suspend fun myPosts(): List<ApiMyPost> = kept(MY_POSTS)

    /** Stop taking reviews; the tix held for slots nobody took come back. */
    suspend fun closePost(postId: String): ClosedPost = post("/feed/posts/$postId/close", Empty())

    // ---------------------------------------------------------------- the guided review

    suspend fun claim(
        postId: String,
        deviceFp: String,
    ): ApiReview = post("/feed/posts/$postId/claim", ClaimIn(deviceFp, knowsFeedback = true))

    suspend fun installed(reviewId: String): ApiReview = post("/reviews/$reviewId/installed", Empty())

    suspend fun used(
        reviewId: String,
        usedMs: Long,
        days: Int = 0,
    ): ApiReview = post("/reviews/$reviewId/used", UsedIn(usedMs, days))

    suspend fun submit(
        reviewId: String,
        proofRef: String = "",
        written: String = "",
        noBox: Boolean = false,
    ): ApiReview = post("/reviews/$reviewId/submit", SubmitIn(proofRef, written, noBox))

    suspend fun abandon(reviewId: String): ApiReview = post("/reviews/$reviewId/abandon", Empty())

    /** This app would not install: tell its owner why, and give the slot back with nothing against you. */
    suspend fun reportPost(
        postId: String,
        reason: String,
        note: String,
    ): ApiReview = post("/feed/posts/$postId/report", PostReportIn(reason, note))

    /** Put your request back in the feed after two testers could not install it. */
    suspend fun relistPost(postId: String): ApiMyPost = post("/feed/posts/$postId/relist", Empty())

    /** Whether a live app is still installed a few days after its review was sent. */
    suspend fun kept(
        reviewId: String,
        installed: Boolean,
    ): ApiReview = post("/reviews/$reviewId/kept", KeptIn(installed))

    suspend fun myReviews(): List<ApiReview> = kept(MY_REVIEWS)

    // ---------------------------------------------------------------- the owner's side

    suspend fun waiting(): List<ApiReview> = kept(WAITING)

    suspend fun approve(reviewId: String): ApiReview = post("/reviews/$reviewId/approve", Empty())

    suspend fun reject(
        reviewId: String,
        reason: String,
        proofRef: String = "",
    ) {
        post<RejectIn, Empty>("/reviews/$reviewId/reject", RejectIn(reason, proofRef))
    }

    // ---------------------------------------------------------------- crews

    suspend fun crews(): CrewList = kept(CREWS)

    /** One crew and everybody in it. Members only; the API refuses anybody else. */
    suspend fun crew(crewId: String): ApiCrew = get("/crews/$crewId")

    /**
     * Check the app on Play for the testers group and put it into the crew nearest to starting.
     *
     * Slow on purpose: the server opens the listing in a signed-in browser before it answers.
     * Which crew it lands in stays the server's decision. A client that names its own crew is a
     * client picking which fourteen people test its app.
     */
    suspend fun takeSeat(body: SeatIn): ApiSeat = post("/crews/seats", body)

    /** Say whether an app the Play check could not look at installed for you. */
    suspend fun vote(
        seatId: String,
        installed: Boolean,
        reason: String = "",
    ): ApiSeat = post("/crews/seats/$seatId/vote", SeatVoteIn(installed, reason))

    /** Tell an app's owner it will not install, and why. */
    suspend fun report(
        seatId: String,
        reason: String,
    ): ApiSeat = post("/crews/seats/$seatId/report", ReportIn(reason))

    /**
     * Note that this member opened somebody's app tonight.
     *
     * The one row the fortnight is actually made of. Sent when the other app comes to the
     * foreground rather than when a button is pressed: a button records an intention, and what
     * is owed is the opening.
     */
    suspend fun visit(
        seatId: String,
        usedMs: Long,
        versionCode: Long? = null,
        installer: String? = null,
    ): ApiSeat = post("/crews/seats/$seatId/visit", VisitIn(usedMs, pictures = true, versionCode = versionCode, installer = installer))

    suspend fun withdraw(seatId: String): ApiSeat = delete("/crews/seats/$seatId")

    // ------------------------------------------- standing, apps and the profile

    suspend fun board(): ApiBoard = kept(BOARD)

    /** Not kept here: the You page keeps it ([ProfileCache.keep]) only while it is the newest answer. */
    suspend fun profile(): ApiProfile = get(PROFILE)

    /** Change this account's name or face. Nothing else about it is ours to set. */
    suspend fun updateMe(body: MeIn): Me = patch("/me", body)

    /** Every app added to My apps, and where each is with crews and feedback. */
    suspend fun apps(): AppsOut = kept(APPS)

    /** Where a piece of proof lives. Needs the token, so it is fetched, never linked. */
    fun proofUrl(ref: String): String = url("/uploads/$ref")

    // ---------------------------------------------------------------- kept on the phone

    // What each screen's main question returned last time, or null when nothing is kept. [last] is
    // for offline: online it returns null, and [afterFailure] reads it anyway, for a request that
    // has just failed for want of a connection. [recent] is for drawing a first frame while online:
    // it also hands back a kept answer that is young enough, so a screen is never blank while the
    // server thinks. See [ApiCache]. Plain reads, not suspending, but they do touch the disk (a few
    // kilobytes): call them from Dispatchers.IO, not from the main thread.
    fun lastPosts(afterFailure: Boolean = false): PostPage? = last(POSTS, afterFailure)

    fun lastMyPosts(afterFailure: Boolean = false): List<ApiMyPost>? = last(MY_POSTS, afterFailure)

    fun lastMyReviews(afterFailure: Boolean = false): List<ApiReview>? = last(MY_REVIEWS, afterFailure)

    fun lastWaiting(afterFailure: Boolean = false): List<ApiReview>? = last(WAITING, afterFailure)

    fun lastCrews(afterFailure: Boolean = false): CrewList? = last(CREWS, afterFailure)

    fun lastBoard(afterFailure: Boolean = false): ApiBoard? = last(BOARD, afterFailure)

    fun lastApps(afterFailure: Boolean = false): AppsOut? = last(APPS, afterFailure)

    /** How old a kept feed or review list may be and still be drawn first, online. */
    private const val SIX_HOURS_MS = 6 * 60 * 60 * 1000L

    /** Today's crews only: a crew list from yesterday names last night's nights as tonight's. */
    fun recentCrews(): CrewList? = recent(CREWS, Long.MAX_VALUE, sameDay = true)

    /** The kept apps list, at any age. */
    fun recentApps(): AppsOut? = recent(APPS, Long.MAX_VALUE, sameDay = false)

    fun recentPosts(): PostPage? = recent(POSTS, SIX_HOURS_MS, sameDay = false)

    fun recentMyReviews(): List<ApiReview>? = recent(MY_REVIEWS, SIX_HOURS_MS, sameDay = false)

    fun recentWaiting(): List<ApiReview>? = recent(WAITING, SIX_HOURS_MS, sameDay = false)

    fun recentMyPosts(): List<ApiMyPost>? = recent(MY_POSTS, SIX_HOURS_MS, sameDay = false)

    /** The tab counts of today; a count from yesterday would badge work that is already done. */
    fun recentActions(): ApiActions? = recent(ACTIONS, Long.MAX_VALUE, sameDay = true)

    private const val POSTS = "/feed/posts"
    internal const val MY_POSTS = "/feed/posts/mine"
    private const val MY_REVIEWS = "/reviews/mine"
    internal const val WAITING = "/reviews/waiting"
    private const val CREWS = "/crews"
    private const val BOARD = "/board"
    internal const val PROFILE = "/me/profile"
    internal const val APPS = "/apps"
    private const val ACTIONS = "/me/actions"

    /** A GET whose answer is also kept on the phone, for [last] to hand back next time. */
    @PublishedApi
    internal suspend inline fun <reified T> kept(
        path: String,
        key: String = path,
    ): T {
        val generation = ApiSession.generation
        val asked = KeptDecisions.mark()
        val text = sendText(Request.Builder().url(url(path)).get())
        withContext(Dispatchers.IO) { KeptDecisions.write(key, text, asked, generation) }
        return json.decodeFromString<T>(text)
    }

    /** What [kept] last stored for [path], or null if none, unreadable, or online and not [afterFailure]. */
    @PublishedApi
    internal inline fun <reified T> last(
        path: String,
        afterFailure: Boolean,
    ): T? {
        if (!afterFailure && ApiCache.online()) return null
        return ApiCache.read(path)?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() }
    }

    /**
     * What [kept] stored for [path], to draw before the server answers: the offline copy when the
     * phone is offline, else the kept answer only if [cacheUsable] says it is young enough
     * ([maxAgeMs]) and, with [sameDay], from today. Null when missing, unreadable, too old, from
     * the future or another day. A disk read: call it from Dispatchers.IO.
     */
    @PublishedApi
    internal inline fun <reified T> recent(
        path: String,
        maxAgeMs: Long,
        sameDay: Boolean,
    ): T? {
        if (!ApiCache.online()) return last(path, afterFailure = true)
        if (!cacheUsable(ApiCache.writtenAt(path), System.currentTimeMillis(), maxAgeMs, sameDay)) return null
        return ApiCache.read(path)?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() }
    }

    // ---------------------------------------------------------------- plumbing

    @PublishedApi
    internal suspend inline fun <reified T> get(path: String): T = send(Request.Builder().url(url(path)).get())

    @PublishedApi
    internal suspend inline fun <reified In, reified Out> patch(
        path: String,
        body: In,
    ): Out = send(Request.Builder().url(url(path)).patch(json.encodeToString(body).toRequestBody(JSON)))

    @PublishedApi
    internal suspend inline fun <reified In, reified Out> put(
        path: String,
        body: In,
    ): Out = send(Request.Builder().url(url(path)).put(json.encodeToString(body).toRequestBody(JSON)))

    @PublishedApi
    internal suspend inline fun <reified T> delete(path: String): T = send(Request.Builder().url(url(path)).delete())

    @PublishedApi
    internal suspend inline fun <reified In, reified Out> post(
        path: String,
        body: In,
        authed: Boolean = true,
    ): Out =
        send(
            Request.Builder().url(url(path)).post(json.encodeToString(body).toRequestBody(JSON)),
            authed = authed,
        )

    /**
     * One request, with the token on it, refreshed once if it has expired.
     *
     * One retry, and only on a 401. A second failure means the refresh token is gone as well, and
     * retrying past that turns a signed-out person into a loop.
     */
    @PublishedApi
    internal suspend inline fun <reified T> send(
        builder: Request.Builder,
        authed: Boolean = true,
    ): T = json.decodeFromString<T>(sendText(builder, authed))

    /** [send], up to the body: the answer's text, for a caller that keeps it as well as reads it. */
    @PublishedApi
    internal suspend fun sendText(
        builder: Request.Builder,
        authed: Boolean = true,
    ): String =
        withContext(Dispatchers.IO) {
            val used = if (authed) ApiRefresh.tokenForRequest(coroutineContext) else null
            var attempt = call(builder, used)
            if (attempt.first == 401 && authed && ApiRefresh.retryAfter401(used)) {
                attempt = call(builder, ApiRefresh.tokenAfterRetry(coroutineContext))
            }
            val (status, text) = attempt
            if (status !in 200..299) throw failure(status, text)
            text
        }

    /** A request answered with 204 and no body. Refreshed once on a 401, like [send]. */
    suspend fun sendEmpty(builder: Request.Builder) =
        withContext(Dispatchers.IO) {
            val used = ApiRefresh.tokenForRequest(coroutineContext)
            var attempt = call(builder, used)
            if (attempt.first == 401 && ApiRefresh.retryAfter401(used)) {
                attempt = call(builder, ApiRefresh.tokenAfterRetry(coroutineContext))
            }
            val (status, text) = attempt
            if (status !in 200..299) throw failure(status, text)
        }

    @PublishedApi
    internal fun call(
        builder: Request.Builder,
        token: String?,
    ): Pair<Int, String> {
        if (token != null) builder.header("Authorization", "Bearer $token") else builder.removeHeader("Authorization")
        http.newCall(builder.build()).execute().use { response ->
            return response.code to (response.body?.string().orEmpty())
        }
    }

    /**
     * Turn the API's error body into something the app can match on. An account the team deleted
     * is ended on the spot, from whichever request found out first.
     */
    @PublishedApi
    internal fun failure(
        status: Int,
        text: String,
    ): ApiError {
        val error =
            try {
                val body = json.decodeFromString<ApiErrorOut>(text).error
                GroupRefusal.from(body)
                val said = serverText(body.message, body.key, body.args)
                ApiError(status, body.code, said, body.plainDetails(), english = body.message, key = body.key)
            } catch (_: Exception) {
                ApiError(status, "unknown", tr(R.string.sys_error_generic))
            }
        if (error.code == AccountGone.CODE) AccountGone.deleted(error.message)
        return error
    }
}
