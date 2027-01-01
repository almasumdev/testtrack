package com.eazyverse.testtrack.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Which of the Crews tab's four tabs shows, and how it got there.
 *
 * The tab is chosen for the reader once an app open: the first visit starts on Open, and once the
 * first answer after it is in, a night with apps owed moves to Run a moment later, the way a tap
 * would. Later visits of the same open keep the tab the person left, and nothing moves. A tab asked
 * for on the way into the first visit uses that choice up. A reload never moves the tab, and a touch
 * on the tab, or leaving it, calls off a move still waiting.
 *
 * The tab, the visit and the open already chosen for are kept in [saved], so a process restore moves
 * nothing. Kept apart from [CrewViewModel], which passes its loads and taps through.
 */
class CrewTabState(
    private val scope: CoroutineScope,
    private val saved: SavedStateHandle = SavedStateHandle(),
) {
    private val kept = CrewPhase.entries.firstOrNull { it.name == saved.get<String>(SAVED_TAB) }
    private var current by mutableStateOf(kept ?: CrewPhase.OPEN)

    /** Which tab is showing. */
    var tab: CrewPhase
        get() = current
        private set(value) {
            current = value
            saved[SAVED_TAB] = value.name
        }

    /** Whether [tab] is worth showing yet: set on arrival. Until then the screen shows one plain placeholder. */
    var known by mutableStateOf(kept != null)
        private set

    /**
     * The last tab change moves like a tap (the page slides across): a tap itself, or the move to Run
     * after arriving. Only a placeholder giving way to a tab cross-fades instead.
     */
    var byHand = false
        private set

    /** Set on arrival: the first answer after it may slide the tab to Run, once. */
    private var slideAsked = false

    /** The slide to Run, waiting its moment. */
    private var slide: Job? = null

    /** The visit last arrived at, so coming back to it from a page on top is not a new one. */
    private var visit: String?
        get() = saved[SAVED_VISIT]
        set(value) {
            saved[SAVED_VISIT] = value
        }

    /** The app open whose one choice of tab has been made, or used up by a tab asked for. */
    private var chosenFor: Int?
        get() = saved[SAVED_CHOSEN_FOR]
        set(value) {
            saved[SAVED_CHOSEN_FOR] = value
        }

    /** The tab is on screen; a tab asked for while it is not is where the next arrival opens. */
    private var showing = false
    private var asked: CrewPhase? = null

    /**
     * A visit to the tab, in the app open numbered [appOpen]. The same [visit] come back to keeps its
     * tab, a tab asked for on the way in ([show]) wins, and [fixed] (the screen gallery's tab put in
     * by hand) is left alone. Only the first visit of an app open starts over on Open.
     */
    fun arrive(
        visit: String,
        appOpen: Int = 0,
        fixed: Boolean = false,
    ) {
        showing = true
        val asked = asked.also { this.asked = null }
        if (visit == this.visit) return
        this.visit = visit
        if (fixed) return
        hold()
        val first = appOpen != chosenFor
        chosenFor = appOpen
        slideAsked = first && asked == null
        byHand = false
        known = true
        tab = asked ?: if (first) CrewPhase.OPEN else tab
    }

    /** The tab is off screen: a slide still waiting does not come. */
    fun leave() {
        showing = false
        hold()
    }

    /** A touch anywhere on the tab, or leaving it: the slide to Run waiting its moment does not come. */
    fun hold() {
        slideAsked = false
        slide?.cancel()
        slide = null
    }

    /** A tab picked by hand, or asked for by another page on the way to this one. */
    fun show(phase: CrewPhase) {
        hold()
        if (!showing) asked = phase
        byHand = true
        known = true
        tab = phase
    }

    /** The screen gallery's tab, put in directly. */
    internal fun preview(phase: CrewPhase) {
        hold()
        known = true
        tab = phase
    }

    /**
     * The newest answer is in. Only the first after arriving, and only from Open, may move the tab:
     * moving it under somebody who has started reading is worse than staying put.
     */
    fun answered(crews: List<Crew>) {
        if (!slideAsked) return
        slideAsked = false
        if (tab != CrewPhase.OPEN || !slidesToRun(crews)) return
        slide?.cancel()
        slide =
            scope.launch {
                delay(SLIDE_TO_RUN_MS)
                byHand = true
                tab = CrewPhase.RUN
            }
    }

    /**
     * The kept crews are on screen ahead of the server. Slides to Run the same way [answered] does
     * when they owe tonight an app, and then counts as the one slide. When they do not, the fresh
     * answer is still asked: a stale "nothing owed" must not stop a slide that is due.
     */
    fun seeded(crews: List<Crew>) {
        if (!slideAsked || tab != CrewPhase.OPEN || !slidesToRun(crews)) return
        answered(crews)
    }

    /** The newest load is over, answered or not: it has had its say on the tab. */
    fun loaded() {
        slideAsked = false
    }

    private companion object {
        const val SAVED_TAB = "crew_tab"
        const val SAVED_VISIT = "crew_tab_visit"
        const val SAVED_CHOSEN_FOR = "crew_tab_chosen_for"

        /** How long Open shows before a night with apps owed slides to Run. */
        const val SLIDE_TO_RUN_MS = 400L
    }
}

/** Whether Crews moves from Open to Run on arrival: an app owed tonight in a running crew, a volunteer's too. */
internal fun slidesToRun(crews: List<Crew>): Boolean = tonightIn(crews).isNotEmpty()
