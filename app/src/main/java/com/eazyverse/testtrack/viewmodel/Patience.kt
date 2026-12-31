package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.domain.answerLost
import com.eazyverse.testtrack.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException

/** A failed call that may still have been carried out. */
internal fun lost(e: Exception): Boolean = e !is ApiError || answerLost(e.status, e.code)

/**
 * How long an answer is waited for while somebody watches: a call is made again, with the same
 * proofs, for as long as none comes, and given up on after [totalMs] in all.
 */
internal class Patience(
    private val totalMs: Long = 40_000,
    private val oneCallMs: Long = 15_000,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /**
     * [call] takes the longest it may wait. [onLost] hears of every one without an answer, since the
     * next can be refused because that one went through.
     */
    suspend fun <T> askAgain(
        onLost: () -> Unit = {},
        call: suspend (limitMs: Long) -> T,
    ): T {
        val end = clock() + totalMs
        var wait = 1_000L
        while (true) {
            try {
                return call(minOf(oneCallMs, end - clock()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!lost(e)) throw e
                onLost()
                // Not for less than a call can be answered in.
                if (clock() + wait + SHORTEST_MS > end) throw e
            }
            pause(wait)
            wait *= 2
        }
    }

    private companion object {
        const val SHORTEST_MS = 2_000L
    }
}

/**
 * [block], where a cancellation that is not this job's own, such as a sign-in given up on because
 * the account moved under it, is a failure like any other.
 */
internal suspend fun <T> failing(block: suspend () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        throw IOException(e)
    }
