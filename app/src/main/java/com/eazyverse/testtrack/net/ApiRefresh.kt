package com.eazyverse.testtrack.net

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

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
            Swap.Transient -> throw (pausedWith ?: ApiError(503, "refresh_failed", "Could not reach the server. Try again in a moment."))
        }

    /** How long after a swap that came to nothing no other is tried: each request would otherwise cost the server two more. */
    internal const val COOLDOWN_MS = 30_000L

    // Guarded by the lock every swap runs under (the error is read outside it).
    private var pausedGeneration = -1L
    private var pausedUntil = 0L

    @Volatile private var pausedWith: ApiError? = null

    /**
     * What a refresh answered with [status] means. The server saying the pair is not good (401, 403,
     * or any other refusal that repeating cannot change) is [Swap.Dead]; a request timeout, a limit
     * (429), a server fault or anything unexpected is [Swap.Transient]. Pure, so it is tested on a desk.
     */
    internal fun outcomeOf(status: Int): Swap =
        when {
            status == 408 || status == 429 -> Swap.Transient
            status in 400..499 -> Swap.Dead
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

    private fun now(): Swap {
        val generation = ApiSession.generation
        val token = ApiSession.refresh ?: return Swap.Dead
        if (generation == pausedGeneration && System.currentTimeMillis() < pausedUntil) return Swap.Transient
        return try {
            val (status, text) =
                Api.call(
                    Request
                        .Builder()
                        .url(Api.url("/auth/refresh"))
                        .post(Api.json.encodeToString(RefreshIn(token)).toRequestBody(Api.JSON)),
                    null,
                )
            when {
                status in 200..299 ->
                    if (ApiSession.remember(Api.json.decodeFromString<Tokens>(text), generation)) Swap.Ok else Swap.Dead
                else -> {
                    val swap = outcomeOf(status)
                    // A deleted account ends here too: failure() hands that on as a side effect.
                    val error = Api.failure(status, text)
                    if (swap == Swap.Dead) {
                        ApiSession.dropTokens(generation) // Refused, not unreachable: the pair is dead.
                    } else {
                        // 429 says why, in its own words; the rest is just "could not reach".
                        pause(generation, error.takeIf { status == 429 })
                    }
                    swap
                }
            }
        } catch (_: Exception) {
            pause(generation, null)
            Swap.Transient
        }
    }

    private fun pause(
        generation: Long,
        because: ApiError?,
    ) {
        pausedGeneration = generation
        pausedUntil = System.currentTimeMillis() + COOLDOWN_MS
        pausedWith = because
    }
}
