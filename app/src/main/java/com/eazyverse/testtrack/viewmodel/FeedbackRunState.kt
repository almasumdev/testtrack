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
)

/** OPENING: Play is on its way. READY: the camera works. TAKING: the picture is being taken. AWAY: Play is not in front. */
enum class FeedbackDockPhase { OPENING, READY, TAKING, AWAY }

/** The picture just saved, for the strip that offers to take it again. */
data class FeedbackSaved(
    val label: String,
    val picture: android.net.Uri?,
)

data class FeedbackDockState(
    val stop: FeedbackStop,
    val number: Int,
    val total: Int,
    val phase: FeedbackDockPhase,
    /** Strip with Take again, about 5 s. */
    val saved: FeedbackSaved? = null,
    /** Strip: no picture came out. */
    val noPicture: Boolean = false,
    /** Retaking an earlier app. */
    val again: Boolean = false,
) {
    val single get() = total == 1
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
