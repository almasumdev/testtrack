package com.eazyverse.testtrack.domain

/*
 * The one decision about a night's next step: what the main button does, and how loudly the card
 * asks for private feedback. The Run tab asks it over every crew and a crew's page over its own, so
 * the two never disagree. Plain facts in, no phone and no server: see ui/NightStepOf.kt for where
 * they come from, and docs/design/feedback-needed for the picture.
 */

/** What an app owed tonight still waits for. One thing each, the first that has to go. */
enum class NightWait {
    /** Nothing: it opens and counts. */
    READY,

    /** Opened and timed; only its picture is missing. The same round takes it. */
    PICTURE,
    INSTALL,
    UPDATE,

    /** The copy here did not come from Google Play. */
    PLAY_COPY,

    /** Its picture is going up, or it is on the phone and could not go. */
    SENDING,
    NOT_SENT,

    /** Its private feedback is late, so an open of it is refused. */
    FEEDBACK,
    SENDING_FEEDBACK,
}

/** One app of a crew, as far as tonight's card needs to know it. */
data class NightApp(
    val id: String,
    /** Null when tonight owes it nothing: opened, reported, optional or let off. */
    val wait: NightWait? = null,
    /** A feedback run started now would take it. */
    val asks: Boolean = false,
    /** It owes feedback that can only be written once it is installed from Google Play. */
    val asksLater: Boolean = false,
    /** The last night to send its feedback, on the crew's calendar; 0 when none was named. */
    val dueDay: Int = 0,
    /** While it is not installed, nothing in its crew is opened by the main button. */
    val locks: Boolean = false,
)

/** One running crew, on its reader's own calendar. */
data class NightCrew(
    val id: String,
    val day: Int,
    val lastNight: Int,
    val apps: List<NightApp>,
)

/** What the card's main button does. */
enum class NightMain {
    RUN,
    PICTURES,
    INSTALL,
    UPDATE,
    PLAY_COPY,
    SEND_AGAIN,
    FEEDBACK,

    /** Busy: nothing to tap until the pictures are in. */
    SENDING_FEEDBACK,
    SENDING,

    /** Nothing is owed, so there is no button. */
    DONE,
}

/** When an app's feedback has to be in, as its reader counts nights. */
enum class FeedbackTime {
    LATE,
    TONIGHT,
    TOMORROW,
    LATER,

    /** No night of the run is refused for it, so it only has to come before the run ends. */
    RUN_END,
}

/** [dueDay] against tonight, [day]. An app due on [lastNight] or after it never has an open refused. */
fun feedbackTime(
    day: Int,
    dueDay: Int,
    lastNight: Int,
): FeedbackTime =
    when {
        dueDay !in 1..<lastNight -> FeedbackTime.RUN_END
        dueDay < day -> FeedbackTime.LATE
        dueDay == day -> FeedbackTime.TONIGHT
        dueDay == day + 1 -> FeedbackTime.TOMORROW
        else -> FeedbackTime.LATER
    }

/** How loudly the card's foot asks for feedback. */
enum class AskLook {
    /** One row under tonight's tests. */
    QUIET,

    /** Nothing else to do tonight, so it is asked in full. */
    CLEAR,

    /** Due tonight or tomorrow. */
    SOON,
    LATE,
}

/** The ask in the foot of the card. */
data class NightAsk(
    val look: AskLook,
    /** How many apps a run would take now, and how many of them are late. */
    val count: Int,
    val late: Int,
    /** The soonest of them: when, its night, and the crew whose calendar that is. */
    val time: FeedbackTime,
    val night: Int,
    val crewId: String,
    /** Its button is the card's one filled button. */
    val main: Boolean,
)

data class NightStep(
    val main: NightMain,
    /** The apps the main button is about, in the crews' own order. */
    val ids: List<String> = emptyList(),
    /** Once these are installed: how many apps then run, and how many one feedback run then covers. */
    val thenRuns: Int = 0,
    val thenAsks: Int = 0,
    /** Pictures on their way while feedback is the main button, said without a button of their own. */
    val going: NightMain? = null,
    val goingCount: Int = 0,
    val ask: NightAsk? = null,
)

/**
 * The next step over [crews], the first that applies: run what is ready, take what only misses its
 * picture, install, update, get the Google Play copy, send again, write feedback, wait for what is
 * being sent. Installing comes before feedback because an app that is not installed is usually late
 * too: one feedback run then covers them all. While anything is owed it is never [NightMain.DONE].
 */
fun nightStep(crews: List<NightCrew>): NightStep {
    val apps = crews.flatMap { it.apps }.distinctBy { it.id }

    fun of(vararg waits: NightWait) = apps.filter { it.wait in waits }

    val open = setOf(NightWait.READY, NightWait.PICTURE)
    // A crew with an app to install opens nothing; the other crews still run.
    val ready =
        crews
            .filter { crew -> crew.apps.none { it.locks } }
            .flatMap { it.apps }
            .filter { it.wait in open }
            .distinctBy { it.id }
    val asks = apps.any { it.asks }
    val going =
        listOf(NightWait.SENDING_FEEDBACK to NightMain.SENDING_FEEDBACK, NightWait.SENDING to NightMain.SENDING)
            .map { (wait, main) -> main to of(wait) }
            .firstOrNull { it.second.isNotEmpty() }
    val fixes =
        listOf(
            NightMain.INSTALL to NightWait.INSTALL,
            NightMain.UPDATE to NightWait.UPDATE,
            NightMain.PLAY_COPY to NightWait.PLAY_COPY,
            NightMain.SEND_AGAIN to NightWait.NOT_SENT,
        ).map { (main, wait) -> main to of(wait) }
    val (main, about) =
        when {
            ready.isNotEmpty() -> (if (ready.all { it.wait == NightWait.PICTURE }) NightMain.PICTURES else NightMain.RUN) to ready
            else ->
                fixes.firstOrNull { it.second.isNotEmpty() }
                    ?: (NightMain.FEEDBACK to apps.filter { it.asks }).takeIf { asks }
                    ?: going
                    ?: (NightMain.DONE to emptyList())
        }
    val step = NightStep(main, about.map { it.id }, ask = nightAsk(crews, main))
    return when (main) {
        NightMain.INSTALL -> {
            val late = crews.flatMap { crew -> crew.apps.filter { it.late(crew) }.map { it.id } }.toSet()
            val written = about.filter { it.asksLater && it.id in late }
            step.copy(
                thenRuns = of(NightWait.READY, NightWait.PICTURE).size + about.count { it.id !in late },
                thenAsks = if (written.isEmpty()) 0 else apps.count { it.asks } + about.count { it.asksLater },
            )
        }
        NightMain.FEEDBACK -> step.copy(going = going?.first, goingCount = going?.second?.size ?: 0)
        else -> step
    }
}

private fun NightApp.late(crew: NightCrew) = feedbackTime(crew.day, dueDay, crew.lastNight) == FeedbackTime.LATE

/** The ask over every crew, or null when no app can be written for now. Two crews may be on different nights. */
private fun nightAsk(
    crews: List<NightCrew>,
    main: NightMain,
): NightAsk? {
    val due =
        crews
            .flatMap { crew -> crew.apps.filter { it.asks }.map { Triple(crew, it, feedbackTime(crew.day, it.dueDay, crew.lastNight)) } }
            .distinctBy { it.second.id }
    // Nights from each crew's own tonight, so crews on different nights compare. What only the run's end limits comes last.
    val soonest =
        due.minWithOrNull(
            compareBy<Triple<NightCrew, NightApp, FeedbackTime>> { it.third == FeedbackTime.RUN_END }
                .thenBy { (crew, app, time) -> (if (time == FeedbackTime.RUN_END) crew.lastNight else app.dueDay) - crew.day },
        ) ?: return null
    val (crew, app, time) = soonest
    val first = main == NightMain.FEEDBACK
    return NightAsk(
        look =
            when (time) {
                FeedbackTime.LATE -> AskLook.LATE
                FeedbackTime.TONIGHT, FeedbackTime.TOMORROW -> AskLook.SOON
                else -> if (first) AskLook.CLEAR else AskLook.QUIET
            },
        count = due.size,
        late = due.count { it.third == FeedbackTime.LATE },
        time = time,
        night = app.dueDay,
        crewId = crew.id,
        main = first,
    )
}
