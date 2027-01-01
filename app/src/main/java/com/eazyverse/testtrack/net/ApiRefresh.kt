package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.coroutines.CoroutineContext

@Serializable
data class RefreshIn(
    @SerialName("refresh_token") val refreshToken: String,
)

/**
 * Swapping a refused access token for a new pair, for [Api] and its image client.
 *
 * Its own object because the rule is subtle and has bitten before: see [quietly].
 */
internal object ApiRefresh {
    /** What a swap came to: a new pair, a pair the server will never take, or no answer worth signing out for. */
    internal enum class Swap { Ok, Dead, Transient }

    /**
     * Try the refresh token once. [Swap.Dead] means the session is really gone; a server that
     * is busy or unreachable is [Swap.Transient] and must not read as signed out.
     *
     * One at a time, and only for the token that was refused. The server retires a refresh token
     * the moment it is used, so when a launch after the access token has lapsed sends five
     * requests at once and all five come back 401, five refreshes with the same token meant one
     * won and four were told to sign in again: the screen said the session had ended, and the next
     * launch, holding the winner's pair, worked. Now the first refreshes, and the rest find the
     * token they were refused with has already been replaced and simply retry with the new one.
     */
    fun quietly(refused: String?): Swap =
        synchronized(this) {
            val current = ApiSession.access
            if (current != null && current != refused) return Swap.Ok
            now()
        }

    /**
     * For a request that came back 401: true to send it again with the new pair, false when the
     * session is gone (the 401 stands and the screen says sign in). A swap that only failed to
     * reach the server throws an error that is not an auth one, so the screen shows offline and
     * retry instead of "Sign in".
     */
    fun retryAfter401(used: String?): Boolean =
        when (quietly(used)) {
            Swap.Ok -> true
            Swap.Dead -> false
            Swap.Transient -> throw (pausedWith ?: ApiError(503, "refresh_failed", tr(R.string.sys_error_server_unreachable)))
        }

    /**
     * The token an authenticated request goes out with, after a swap if one is due, for a request
     * made in [context] (which may be [SessionBound]). A session this request had that is gone
     * after the swap is the auth error, not a tokenless send: the server would answer a stranger,
     * and a screen would show that over what the member has. A phone with no session at all still
     * sends tokenless on purpose, for the lists a stranger may read.
     */
    internal fun tokenForRequest(context: CoroutineContext): String? {
        context.checkBound()
        val had = ApiSession.access != null
        ensureFresh()
        val token = ApiSession.access
        if (had && token == null) throw ApiError(401, "unauthenticated", tr(R.string.sys_error_session_ended))
        context.checkBound()
        return token
    }

    /** The token to send again with after a 401 was swapped, still for the sign-in [context] is bound to. */
    internal fun tokenAfterRetry(context: CoroutineContext): String? {
        context.checkBound()
        return ApiSession.access
    }

    /** How long after a refused swap (429, 5xx or any answer that is not ours) no other is tried: each request would otherwise cost the server two more. */
    internal const val COOLDOWN_MS = 30_000L

    // Guarded by the lock every swap runs under (the error is read outside it).
    private var pausedGeneration = -1L
    private var pausedUntil = 0L

    @Volatile private var pausedWith: ApiError? = null

    /**
     * What a refresh answered with [status] means. Only our own server can say the pair is dead:
     * a 401, or a 403 or 422 whose body is one of our errors ([code] is its code, "unknown" or null
     * when the body was not ours, such as a proxy's or a captive portal's page). Everything else,
     * including other 4xx, 429 and 5xx, is [Swap.Transient]: tokens are never deleted on a guess.
     * Pure, so it is tested on a desk.
     */
    internal fun outcomeOf(
        status: Int,
        code: String? = null,
    ): Swap =
        when {
            status == 401 -> Swap.Dead
            (status == 403 || status == 422) && code != null && code != "unknown" -> Swap.Dead
            else -> Swap.Transient
        }

    /** How long before it lapses a token already counts as due for a swap. */
    internal const val MARGIN_MS = 30_000L

    /** Whether a token that lapses at [expiresAt] is due for a swap at [nowMs]. Unknown expiry is never due. */
    internal fun due(
        expiresAt: Long?,
        nowMs: Long,
    ): Boolean = expiresAt != null && nowMs > expiresAt - MARGIN_MS

    /**
     * Whether the socket should swap the pair before it opens. Unlike [due], an unknown expiry
     * counts: a session saved before expiry was tracked could hold a lapsed token that nothing
     * else would swap, since the socket only learns of it from a refusal. [refused] is a refusal
     * the last socket just got. Once a swap has run the expiry is known, so this is a one-off.
     */
    internal fun socketDue(
        expiresAt: Long?,
        nowMs: Long,
        refused: Boolean,
    ): Boolean = refused || expiresAt == null || due(expiresAt, nowMs)

    /**
     * Swap the pair before the access token lapses, so the first request after a pause is not
     * refused and sent twice. Does nothing when the expiry is not known or the token is not near
     * it; the 401 path in [Api] still covers those. Blocking: call it from the IO dispatcher, as
     * [Api.sendText] and the socket's token fetch do. False when a swap was needed and did not go through.
     *
     * Checked again inside the lock, so requests that all found the token due at once make one
     * swap between them: the server retires a refresh token the moment it is used.
     */
    fun ensureFresh(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!due(ApiSession.expiresAt, nowMs)) return true
        return synchronized(this) {
            if (!due(ApiSession.expiresAt, nowMs)) true else now() == Swap.Ok
        }
    }

    /** While set, no swap is tried: see [hold]. */
    @Volatile private var held = false

    /**
     * For a change of Google account, which ends every session on the server before the new pair
     * arrives: a request refused meanwhile reads as unreachable, never as signed out. Waits for a
     * swap already on its way, so call it from the IO dispatcher.
     */
    fun hold() = synchronized(this) { held = true }

    fun release() {
        held = false
    }

    /** A test's server: what it answers to a refresh token. */
    @Volatile internal var answerForTest: ((String) -> Pair<Int, String>)? = null

    private fun ask(token: String): Pair<Int, String> =
        answerForTest?.invoke(token)
            ?: Api.call(
                Request
                    .Builder()
                    .url(Api.url("/auth/refresh"))
                    .post(Api.json.encodeToString(RefreshIn(token)).toRequestBody(Api.JSON)),
                null,
            )

    private fun now(): Swap {
        if (held) return Swap.Transient
        val generation = ApiSession.generation
        val token = ApiSession.refresh ?: return Swap.Dead
        if (generation == pausedGeneration && System.currentTimeMillis() < pausedUntil) return Swap.Transient
        return try {
            val (status, text) = ask(token)
            when {
                // A change of Google account put its own pair here meanwhile: this answer is about the
                // old one, whatever it says, and the request goes again with the new.
                generation == ApiSession.generation && ApiSession.refresh != token ->
                    standing(generation)
                status in 200..299 -> {
                    ApiSession.remember(Api.json.decodeFromString<Tokens>(text), generation, replacing = token)
                    standing(generation)
                }
                else -> {
                    // A deleted account ends here too: failure() hands that on as a side effect.
                    val error = Api.failure(status, text)
                    val swap = outcomeOf(status, error.code)
                    if (swap == Swap.Dead) {
                        ApiSession.dropTokens(generation, refused = token) // Refused, not unreachable: the pair is dead.
                        return standing(generation)
                    }
                    if (status != 408) {
                        // The server answered but not with a new pair: leave it alone for a while. 429
                        // says why, in its own words; the rest is just "could not reach".
                        pause(generation, error.takeIf { status == 429 })
                    }
                    swap
                }
            }
        } catch (_: Exception) {
            // No answer at all (offline, a timeout, a page that is not ours): no pause, so the
            // first request after the network is back is not told to wait.
            pausedWith = null
            Swap.Transient
        }
    }

    /** Whether the sign-in of [generation] has a pair, whoever brought it. */
    private fun standing(generation: Long): Swap = if (generation == ApiSession.generation && ApiSession.signedIn) Swap.Ok else Swap.Dead

    private fun pause(
        generation: Long,
        because: ApiError?,
    ) {
        pausedGeneration = generation
        pausedUntil = System.currentTimeMillis() + COOLDOWN_MS
        pausedWith = because
    }
}
