package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.data.Telemetry
import com.eazyverse.testtrack.data.UsageRepo
import com.eazyverse.testtrack.data.VisitPictures
import com.eazyverse.testtrack.data.VisitProgress
import com.eazyverse.testtrack.domain.AppNight
import com.eazyverse.testtrack.domain.RoundMachine
import com.eazyverse.testtrack.domain.RoundRules
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.PrivateVisitIn
import com.eazyverse.testtrack.net.privateVisit
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate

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
            // A retry can cross midnight: sent then, the visit would land on the wrong night with its picture thrown away.
            if (newNightFor(stop, startedAt)) return Outcome.Failed(NEW_NIGHT_LINE, endsRound = true)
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

/**
 * The member's own app, done: it counts on this phone only, kept in [VisitProgress]. No visit is
 * sent and no picture is taken. [entry] is tonight's progress, null when none was kept.
 */
internal fun keepOwn(
    context: Context,
    stop: RoundStore.Stop,
    entry: VisitProgress.Entry?,
): StopResult {
    val base = entry ?: VisitProgress.Entry(progressKey(stop), LocalDate.now().toString(), System.currentTimeMillis())
    if (!base.recorded) VisitProgress.put(context, base.copy(recorded = true))
    return StopResult(stop.label, StopEnd.COUNTED, ms = base.ranMs)
}

/**
 * Opens the member's own app, last in the round, and counts it on the phone. No timer and no
 * control over it. One that cannot be opened counts for nothing and is not told of.
 */
internal fun openOwn(
    context: Context,
    stop: RoundStore.Stop,
): StopResult {
    val entry = VisitProgress.get(context, progressKey(stop))
    return when (InstalledApps.openForRound(context, stop.packageName)) {
        InstalledApps.Opened.Yes -> keepOwn(context, stop, entry)
        else -> StopResult(stop.label, StopEnd.NOT_INSTALLED)
    }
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

/**
 * The app found on screen after a restart, recorded from tonight's first open of it, and the
 * line the round ends with when no later app could be recorded either. Null when another round
 * took over meanwhile, so nothing is sent for this one.
 */
internal suspend fun NightRound.restoredResult(
    app: Context,
    stop: RoundStore.Stop,
    saved: RoundStore.Round,
    today: Long,
): Pair<StopResult, Snack?>? {
    val entry = VisitProgress.get(app, progressKey(stop))
    if (stop.own) return keepOwn(app, stop, entry) to null
    // Its picture went with the process, so a counted crew app of a picture round has none.
    val counted = if (stop.pictured && saved.pictures) StopEnd.COUNTED_NO_PICTURE else StopEnd.COUNTED
    // Counted already tonight (an older build kept that as the held mark): the visit is not sent again.
    val already = entry?.recorded == true || stop.pictureOnly || saved.recordedIndex == saved.index
    if (already) return StopResult(stop.label, counted, ms = entry?.ranMs ?: 0L) to null
    // The whole day's use of the app counts, the tester's own included.
    val since = today
    // Looked at again just before sending: a round started since then owns the apps now.
    if (round?.startedAt != saved.startedAt) return null
    return try {
        when (val out = record(app, stop, since, saved.startedAt)) {
            Outcome.Counted -> {
                // Kept as recorded, with an entry made for a round from an older build, so it is never sent twice.
                val sent = entry ?: VisitProgress.Entry(progressKey(stop), LocalDate.now().toString(), since)
                VisitProgress.put(app, sent.copy(recorded = true))
                StopResult(stop.label, counted) to null
            }
            is Outcome.Refused -> StopResult(stop.label, StopEnd.REFUSED, out.message) to null
            is Outcome.Failed ->
                StopResult(stop.label, StopEnd.NOT_SAVED, out.message) to Snack(out.message, SnackTone.ERROR).takeIf { out.endsRound }
            is Outcome.Short -> StopResult(stop.label, StopEnd.SHORT, ms = out.ms) to null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Telemetry.broke("night_round_restore", e)
        StopResult(stop.label, StopEnd.BROKE) to null
    }
}
