package com.eazyverse.testtrack.viewmodel

/*
 * What the feedback run shows: one app after another on Google Play, a camera over each. The run
 * itself is [FeedbackRun]; the control over Play and the closing page draw these.
 */

/** One app of a feedback run. */
data class FeedbackStop(
    val seatId: String,
    val crewId: String,
    val label: String,
    val packageName: String,
    val iconUrl: String?,
    /** Play shows no feedback box for it: the picture is of the app's whole page, for the team to check. */
    val noBox: Boolean = false,
)

/** OPENING: Play is on its way. READY: the camera works. TAKING: the picture is being taken. AWAY: Play is not in front. */
enum class FeedbackDockPhase { OPENING, READY, TAKING, AWAY }

/** The last picture saved, and the app it is of. */
data class FeedbackSaved(
    val label: String,
    val picture: android.net.Uri?,
)

data class FeedbackDockState(
    val stop: FeedbackStop,
    val number: Int,
    val total: Int,
    val phase: FeedbackDockPhase,
    /**
     * The last picture taken, until the next one is: it can be taken again all that time. While it is
     * being taken again ([again]) it is the first picture, which can still be kept.
     */
    val saved: FeedbackSaved? = null,
    /** The last try gave no picture. Until the next one. */
    val noPicture: Boolean = false,
    /** Retaking an earlier app. */
    val again: Boolean = false,
) {
    val single get() = total == 1

    /** [stop]'s page is being opened, the run's [number]th. */
    fun opening(
        stop: FeedbackStop,
        number: Int,
        again: Boolean,
    ) = copy(stop = stop, number = number, phase = FeedbackDockPhase.OPENING, noPicture = false, again = again)

    /** The camera was tapped. What is shown stays as it is until the control is out of sight. */
    fun taking() = copy(phase = FeedbackDockPhase.TAKING)

    /** Out of sight for the picture: the last try is forgotten. */
    fun outOfSight() = copy(noPicture = false)

    /** No picture came out: the run stays on this app. */
    fun missed() = copy(phase = FeedbackDockPhase.READY, noPicture = true)

    /** Tapped with another page in front. */
    fun away() = copy(phase = FeedbackDockPhase.AWAY, noPicture = false)

    /** [picture] is this app's. */
    fun took(picture: android.net.Uri?) = copy(saved = FeedbackSaved(stop.label, picture), noPicture = false)
}

/**
 * How the run ended. [taken] holds seat ids; [cut] is a run that stopped before its last app;
 * [failed] is one that never started.
 */
data class FeedbackEnd(
    val crewId: String,
    val stops: List<FeedbackStop>,
    val taken: Set<String>,
    val cut: Boolean,
    val failed: Boolean = false,
)
