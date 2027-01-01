package com.eazyverse.testtrack.ui

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/*
 * Take a seat, from the crew box and from the Add menu. The box and the menu read one decision. The
 * shell asks, and Crew's Open tab answers, since it has the box's own actions, its steps and the list.
 */

/** What the crew box says under its seats. */
internal sealed interface CrewBoxFace {
    data object InCrew : CrewBoxFace

    /** Your app waits in another crew, named. */
    data class WaitsIn(
        val crew: String,
    ) : CrewBoxFace

    /** An older server's own sentence for why not. */
    data class Waiting(
        val sentence: String,
    ) : CrewBoxFace

    /** What the account still needs first. Never empty. */
    data class Missing(
        val steps: List<JoinStep>,
    ) : CrewBoxFace

    data object Terms : CrewBoxFace
}

/** The first of these that holds, in this order. [moveRow] is the row over the list that asks for the group. */
internal fun crewBoxFace(
    inOpen: Boolean,
    blockedCrew: String?,
    blocked: String?,
    missing: List<JoinStep>,
    moveRow: Boolean,
): CrewBoxFace {
    // The row at the top of the list already asks for the group.
    val steps = missing.filter { it != JoinStep.GROUP || !moveRow }
    return when {
        inOpen -> CrewBoxFace.InCrew
        blockedCrew != null -> CrewBoxFace.WaitsIn(blockedCrew)
        blocked != null -> CrewBoxFace.Waiting(blocked)
        steps.isNotEmpty() -> CrewBoxFace.Missing(steps)
        else -> CrewBoxFace.Terms
    }
}

/** What Take a seat from the Add menu does, once the crews are read. */
internal enum class TakeSeatMove {
    /** To the Lobby, where their crew is. */
    LOBBY,

    /** The box is brought into view: it says why not, or what is missing. */
    SHOW_BOX,

    /** The testers group, as the box's own step asks for it. */
    JOIN_GROUP,

    /** As the box's button: the group, then the sheet of your apps. */
    TAKE_SEAT,
}

internal fun takeSeatMove(face: CrewBoxFace): TakeSeatMove =
    when (face) {
        CrewBoxFace.InCrew -> TakeSeatMove.LOBBY
        is CrewBoxFace.WaitsIn, is CrewBoxFace.Waiting -> TakeSeatMove.SHOW_BOX
        is CrewBoxFace.Missing ->
            when (face.steps) {
                // The sheet of apps has Add new app in it.
                listOf(JoinStep.APP) -> TakeSeatMove.TAKE_SEAT
                listOf(JoinStep.GROUP) -> TakeSeatMove.JOIN_GROUP
                else -> TakeSeatMove.SHOW_BOX
            }
        CrewBoxFace.Terms -> TakeSeatMove.TAKE_SEAT
    }

/** One Take a seat from the Add menu on its way: used once, and dropped when something else is going on. */
@Stable
internal class SeatAsk(
    private val crews: CrewViewModel,
) {
    var waiting by mutableStateOf(false)
        private set

    /** The crews have been read, so the Open tab may act. */
    var read by mutableStateOf(false)
        private set

    /** The crew load it waits for. */
    var load by mutableIntStateOf(0)
        private set

    /**
     * Crews on Open, which also keeps the once-an-open move to Run away. Crews already read are
     * acted on at once, as the box's own button does; only an account not read yet waits for it.
     */
    fun ask(context: Context) {
        crews.showTab(CrewPhase.OPEN)
        val known = crews.known
        if (!known) crews.load(context)
        load = if (known) crews.answeredLoad else crews.loads
        read = known
        waiting = true
    }

    /** That load, or a newer one, is over. A read that failed is left for the tab to say. */
    fun settled() {
        if (crews.answeredLoad >= load) read = true else drop()
    }

    /** True once, for whoever acts on it. */
    fun take(): Boolean {
        val mine = waiting && read
        if (mine) drop()
        return mine
    }

    fun drop() {
        waiting = false
        read = false
    }
}

/** The shell's [SeatAsk]; none on a page that is not under the shell. */
internal val LocalSeatAsk = compositionLocalOf<SeatAsk?> { null }

/** Not saved: a turned phone or a page over the shell drops it. */
@Composable
internal fun rememberSeatAsk(crews: CrewViewModel): SeatAsk {
    val ask = remember(crews) { SeatAsk(crews) }
    val window = LocalWindowInfo.current
    if (!ask.waiting) return ask
    LaunchedEffect(ask, ask.load) {
        snapshotFlow { crews.reloading }.first { !it }
        ask.settled()
    }
    // Another of Crew's four was picked.
    LaunchedEffect(ask) {
        snapshotFlow { crews.tab }.first { it != CrewPhase.OPEN }
        ask.drop()
    }
    // A sheet or a dialog came up over the page. After the sign in sheet, the page gets its focus back first.
    LaunchedEffect(ask) {
        snapshotFlow { window.isWindowFocused }.dropWhile { !it }.first { !it }
        ask.drop()
    }
    return ask
}

/** Answers the Add menu's Take a seat from the Open tab. [box] is where the crew box stands in [list]. */
@Composable
internal fun AnswerSeatAsk(
    vm: CrewViewModel,
    actions: CrewActions,
    guide: CrewGuide,
    list: LazyListState,
    box: Int,
) {
    val ask = LocalSeatAsk.current ?: return
    val scope = rememberCoroutineScope()
    // Never while a sheet or a dialog has the screen.
    val ready = ask.read && LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(ready) {
        if (!ready || !ask.take()) return@LaunchedEffect
        vm.holdTab()
        val face = crewBoxFace(vm.inOpen, vm.blockedCrew, vm.blocked, guide.join.missing, guide.move)
        when (takeSeatMove(face)) {
            TakeSeatMove.LOBBY -> vm.showTab(CrewPhase.LOBBY)
            TakeSeatMove.SHOW_BOX ->
                // On a scope of its own: taking the ask ends this effect.
                scope.launch {
                    withFrameNanos {}
                    if (!list.shows(box)) list.animateScrollToItem(box)
                }
            TakeSeatMove.JOIN_GROUP -> guide.onJoin()
            TakeSeatMove.TAKE_SEAT -> actions.onTakeSeat()
        }
    }
}
