package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.domain.DockEdge
import com.eazyverse.testtrack.domain.DockSpot
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Tonight's round, kept on the phone rather than only in memory.
 *
 * Android may close TestTrack while somebody is inside the app being tested, which used to lose
 * the visit however long they stayed. The round is written here as it moves, so whatever opens
 * TestTrack next can still measure the app that was on screen and record it. Usage records last
 * days, so a visit measured an hour later is measured the same.
 *
 * Also where the testing control was left on screen, so it opens there on the next app.
 */
object RoundStore {
    private const val PREFS = "testtrack.round"
    private const val ROUND = "round"
    private const val EDGE = "dock_edge"
    private const val ALONG = "dock_along"

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class Stop(
        val seatId: String,
        val packageName: String,
        val label: String,
        val notes: String = "",
        /** The member's own night in that app's crew, which its picture is kept and sent for. */
        val day: Int = 0,
        /** A private test's open rather than a crew's: recorded on that ask, with no picture. */
        val privateTestId: String = "",
        /** Already counted tonight and only its picture is owed: the picture is taken and queued, the visit is not sent again. */
        val pictureOnly: Boolean = false,
        /**
         * The member's own app, last in the round as a reminder to open it: TestTrack only opens it,
         * with no control, no timer, no picture and no visit sent. It counts on the phone only.
         */
        val own: Boolean = false,
    ) {
        /** Whether a round with pictures takes this app's picture: a crew's visit, never a private test's or the member's own app. */
        val pictured: Boolean get() = privateTestId.isBlank() && !own
    }

    /** How one app of the round ended, kept with the round so its last line survives a restart. */
    @Serializable
    data class Ended(
        val label: String,
        /** A [StopEnd] name, kept as text so a round saved by another build still loads. */
        val end: String,
        val reason: String = "",
        val ms: Long = 0L,
        /** Which stop of the round it was; -1 from a build before it was kept. */
        val index: Int = -1,
    ) {
        fun result() = StopResult(label, runCatching { StopEnd.valueOf(end) }.getOrDefault(StopEnd.BROKE), reason, ms)

        companion object {
            fun of(
                result: StopResult,
                index: Int,
            ) = Ended(result.label, result.end.name, result.reason, result.ms, index)
        }
    }

    /** The apps of the round, which one is on screen, and since when. */
    @Serializable
    data class Round(
        val stops: List<Stop>,
        val index: Int,
        val since: Long,
        /** Why each app the server refused was skipped, for the round's last line. */
        val skipped: List<String> = emptyList(),
        /** Whether the round takes pictures, so one found after a restart knows its camera went. */
        val pictures: Boolean = false,
        /** When the round began; 0 from a build before it was kept. */
        val startedAt: Long = 0L,
        /**
         * The index of the app already counted while it is held on screen, so a restart before the
         * move on never records it a second time; -1 when none.
         */
        val recordedIndex: Int = -1,
        /** How many counted apps have no picture, which the round's last line says plainly. */
        val noPicture: Int = 0,
        /** How each app so far ended, in order; empty from a build before it was kept. */
        val ended: List<Ended> = emptyList(),
    ) {
        val current: Stop? get() = stops.getOrNull(index)
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(
        context: Context,
        round: Round?,
    ) = prefs(context).edit {
        if (round == null) remove(ROUND) else putString(ROUND, json.encodeToString(Round.serializer(), round))
    }

    fun load(context: Context): Round? =
        prefs(context).getString(ROUND, null)?.let { runCatching { json.decodeFromString(Round.serializer(), it) }.getOrNull() }

    /** Where the control was left: the right edge, a little below the middle, the first time. */
    fun spot(context: Context): DockSpot {
        val p = prefs(context)
        val edge = runCatching { DockEdge.valueOf(p.getString(EDGE, null) ?: "") }.getOrDefault(DockEdge.RIGHT)
        return DockSpot(edge, p.getFloat(ALONG, 0.6f))
    }

    fun keepSpot(
        context: Context,
        spot: DockSpot,
    ) = prefs(context).edit {
        putString(EDGE, spot.edge.name)
        putFloat(ALONG, spot.along)
    }
}
