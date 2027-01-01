package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.viewmodel.CrewExtrasViewModel
import com.eazyverse.testtrack.viewmodel.FeedbackEnd
import com.eazyverse.testtrack.viewmodel.FeedbackRun
import com.eazyverse.testtrack.viewmodel.FeedbackStop
import com.eazyverse.testtrack.viewmodel.FeedbackUpload

/**
 * What the page after a run is about, kept while it is open: through a turn of the phone, and
 * through another run started from it, which clears [FeedbackRun.end].
 */
internal class FeedbackRunPageModel : ViewModel() {
    var end by mutableStateOf(FeedbackRun.end)
        private set

    /** The crews' other apps still owed when first seen, in page order, so a row stays once it is done. */
    private val others = LinkedHashMap<String, FeedbackStop>()

    /** Another run ended. One carried on from here adds to this page; one app on its own changes nothing but its row. */
    fun ended(next: FeedbackEnd) {
        if (next.failed) return
        val now = end
        end =
            when {
                now == null -> next
                next.stops.size < 2 -> now
                now.stops.containsAll(next.stops) -> now.copy(taken = now.taken + next.taken, cut = next.cut)
                else -> next
            }
    }

    fun othersWith(owed: List<FeedbackStop>): List<FeedbackStop> {
        owed.forEach { others.getOrPut(it.seatId) { it } }
        return others.values.toList()
    }

    /** The page is gone for good, so its pictures may go too. */
    override fun onCleared() = FeedbackRun.clearEnd()
}

/** Where an app stands, from its picture on the way and from what the crews say. */
internal fun feedbackStand(
    upload: FeedbackUpload?,
    sent: Boolean,
    installed: Boolean,
): FeedbackStand =
    when {
        upload?.failed == true -> FeedbackStand.FAILED
        upload?.sent == true -> FeedbackStand.SENT
        upload != null -> FeedbackStand.GOING
        sent -> FeedbackStand.SENT
        !installed -> FeedbackStand.NOT_INSTALLED
        else -> FeedbackStand.LEFT
    }

/** The page after a run of several apps. It steps back by itself when there is no run to show. */
@Composable
fun FeedbackRunPage(
    vm: CrewViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val extras: CrewExtrasViewModel = viewModel()
    val model: FeedbackRunPageModel = viewModel()
    val membership = rememberMembership()
    val start = rememberFeedbackStart(extras)

    val latest = FeedbackRun.end
    LaunchedEffect(latest) { latest?.let(model::ended) }
    LaunchedEffect(Unit) { extras.landed.collect { vm.load(context.applicationContext) } }
    WatchInstalls { vm.refreshInstalled(context) }

    val end = model.end
    if (end == null) {
        // Brought back by Android after the process ended: the crew itself shows what is left.
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val crews = vm.crews
    val inRun = end.stops.mapTo(HashSet()) { it.seatId }
    val others =
        remember(crews, end) {
            val ids = end.stops.mapTo(HashSet()) { it.crewId }
            model.othersWith(
                crews.filter { it.id in ids && it.volunteer == null }.flatMap { crew ->
                    crew.strip
                        .filter { it.id !in inRun && !it.out && !it.own && !it.reported && !it.feedbackSent }
                        .filter { !vm.copyOf(context, it.packageName).installed }
                        .map { app ->
                            FeedbackStop(app.id, crew.id, app.label, app.packageName, crew.seats.firstOrNull { it.id == app.id }?.icon)
                        }
                },
            )
        }
    val sent =
        remember(crews) {
            crews.flatMap { it.strip + it.apps + it.optional + it.left }.filter { it.feedbackSent }.mapTo(HashSet()) { it.id }
        }
    val results =
        (end.stops + others.filter { it.seatId !in inRun }).map { stop ->
            val upload = extras.upload(stop.seatId)
            val stand = feedbackStand(upload, stop.seatId in sent, vm.copyOf(context, stop.packageName).installed)
            FeedbackResult(stop, stand, upload?.uri)
        }

    FeedbackRunBody(
        FeedbackResults(results, end.cut),
        onBack = onBack,
        onCarryOn = start,
        onWrite = { start(listOf(it)) },
        onRetry = { stops ->
            val app = context.applicationContext
            if (stops.size > 1) extras.retryAllFeedback(app) else stops.forEach { extras.retryFeedback(app, it.seatId) }
        },
        onInstall = { stop ->
            val group = crews.flatMap { it.strip }.firstOrNull { it.id == stop.seatId }?.testerGroup ?: FIRST_GROUP
            membership.requireToInstall(context, stop.packageName, group) { openOnPlay(context, stop.packageName) }
        },
    )
    FeedbackAsks(extras)
}
