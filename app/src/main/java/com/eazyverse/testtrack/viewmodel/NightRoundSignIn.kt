package com.eazyverse.testtrack.viewmodel

import android.os.SystemClock
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.net.Api
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The sign-ins the control shows during a round. A round's stops are made when it starts, and an
 * owner may change theirs while it runs, so the crews are read again as apps open, at most once a
 * minute. Kept in memory for the round alone.
 */
internal object NightRoundSignIn {
    private const val GAP_MS = 60_000L

    private var notes: Map<String, String> = emptyMap()
    private var askedAt = 0L
    private var reading: Job? = null

    /** A new round starts from its own stops. */
    fun clear() {
        reading?.cancel()
        notes = emptyMap()
        askedAt = 0L
    }

    /** Reads them for the app opening now, unless that was just done; [then] draws the control again. */
    fun read(
        scope: CoroutineScope,
        stop: RoundStore.Stop,
        then: () -> Unit,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (stop.privateTestId.isNotBlank() || (askedAt != 0L && now - askedAt < GAP_MS)) return
        askedAt = now
        reading =
            scope.launch {
                try {
                    val crews = Api.crews().let { it.mine + it.volunteering }
                    notes = crews.flatMap { it.members }.associate { it.id to it.notes }
                    then()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // What the round started with stays, and the next app asks again.
                    askedAt = 0L
                }
            }
    }

    /** [stop] with its newest sign-in. */
    fun on(stop: RoundStore.Stop): RoundStore.Stop = notes[stop.seatId]?.let { stop.copy(notes = it) } ?: stop
}
