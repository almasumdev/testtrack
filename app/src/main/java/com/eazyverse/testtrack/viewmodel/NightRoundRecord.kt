package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.data.UsageRepo
import com.eazyverse.testtrack.data.VisitPictures
import com.eazyverse.testtrack.domain.AppNight
import com.eazyverse.testtrack.domain.RoundMachine
import com.eazyverse.testtrack.domain.RoundRules
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.PrivateVisitIn
import com.eazyverse.testtrack.net.privateVisit
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/*
 * Recording one app of the round with the server, how that went, and queuing its picture. Beside
 * [NightRound], which decides what to do with each answer.
 */

internal sealed interface Outcome {
    data object Counted : Outcome

    data class Short(
        val ms: Long,
    ) : Outcome

    /** Not sent, after the retries. [endsRound] when no later app could be sent either (the session is gone, a new night). */
    data class Failed(
        val message: String,
        val endsRound: Boolean = false,
    ) : Outcome

    /** The server will not count this app's open as it is: skipped, and the round goes on. */
    data class Refused(
        val message: String,
    ) : Outcome
}

private val recordingNow = MutableStateFlow<AppNight?>(null)

/** The app being recorded right now, with its picture on the way: its row says "Uploading screenshot" meanwhile. */
internal val NightRound.recording: StateFlow<AppNight?> get() = recordingNow

/**
 * Measures [stop] from [since] and sends the visit, trying again per [RoundRules.retryRecord], each
 * try held to [RoundMachine.RECORD_TIMEOUT_MS]. Never throws but for cancellation.
 */
internal suspend fun NightRound.record(
    context: Context,
    stop: RoundStore.Stop,
    since: Long,
    startedAt: Long,
): Outcome {
    // The visit is dated by the night it is recorded on, and the stop's picture by the night
    // the round began: across midnight the two differ, so nothing is recorded.
    if (newNightFor(stop, startedAt)) return Outcome.Failed(NEW_NIGHT_LINE, endsRound = true)
    // A private test takes no picture, so its row never says one is uploading.
    val night = AppNight(stop.seatId, stop.day).takeIf { stop.privateTestId.isBlank() }
    if (night != null) recordingNow.value = night
    try {
        val used = UsageRepo.measure(context, stop.packageName, since, needMs = COUNT_MS, source = "crew")
        if (used < COUNT_MS) return Outcome.Short(used)
        var attempt = 0
        while (true) {
            attempt++
            // A try that hangs is a try that failed, as if offline.
            val tried =
                withTimeoutOrNull(RoundMachine.RECORD_TIMEOUT_MS) { send(context, stop, used) }
                    ?: Sent.Failed(null, false, Snacks.OFFLINE_LINE)
            when (tried) {
                Sent.Counted -> return Outcome.Counted
                is Sent.Refused -> return Outcome.Refused(tried.message)
                is Sent.Failed -> {
                    if (RoundRules.endsRound(tried.status, tried.auth)) return Outcome.Failed(tried.message, endsRound = true)
                    if (!RoundRules.retryRecord(tried.status, tried.auth, attempt)) return Outcome.Failed(tried.message)
                    delay(RoundMachine.backoffMs(attempt))
                }
            }
        }
    } finally {
        if (night != null) recordingNow.compareAndSet(night, null)
    }
}

/** One try at sending the visit. */
private sealed interface Sent {
    data object Counted : Sent

    data class Refused(
        val message: String,
    ) : Sent

    /** [status] null when the server could not be reached. */
    data class Failed(
        val status: Int?,
        val auth: Boolean,
        val message: String,
    ) : Sent
}

private suspend fun send(
    context: Context,
    stop: RoundStore.Stop,
    used: Long,
): Sent =
    try {
        // Which copy was opened: a copy Play did not put here, or one older than the owner's
        // newest past its 24 hours, is refused with what to do.
        val copy = InstalledApps.info(context, stop.packageName)
        // A private test counts on its own ask, from the seconds and the copy, and nothing else.
        if (stop.privateTestId.isNotBlank()) {
            Api.privateVisit(stop.privateTestId, PrivateVisitIn(used, copy.installer.orEmpty()))
        } else {
            Api.visit(stop.seatId, used, versionCode = copy.versionCode.takeIf { copy.installed }, installer = copy.installer.orEmpty())
        }
        Sent.Counted
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiError) {
        if (RoundRules.refusedOpen(e.status, e.isAuth)) Sent.Refused(e.message) else Sent.Failed(e.status, e.isAuth, e.message)
    } catch (_: Exception) {
        Sent.Failed(null, false, Snacks.OFFLINE_LINE)
    }

/** Puts a picture on the send queue for [stop]; one crew visit, one picture. */
internal fun NightRound.queuePicture(
    context: Context,
    stop: RoundStore.Stop,
    file: File,
) {
    VisitPictures.add(context, VisitPictures.Waiting(stop.seatId, stop.label, file.path, day = stop.day))
    scope.launch { VisitPictures.send(context) }
}
