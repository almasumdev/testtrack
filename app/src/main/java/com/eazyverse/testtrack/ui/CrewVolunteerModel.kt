package com.eazyverse.testtrack.ui

/*
 * The reader as a volunteer of a crew: their own spot, and a first night that is theirs to skip.
 */

/** How the reader is in a crew: with an app of their own, or as a volunteer with none. */
enum class CrewRole { MEMBER, VOLUNTEER }

/**
 * The reader's own volunteer spot in a crew. [state] is the server's: active, left, out (one
 * missed night), released (an app came back and took the spot), removed (by the team) or done.
 */
data class CrewVolunteer(
    val id: String,
    val state: String = "active",
    /** Whole nights paid so far, and the tix they came to. */
    val nightsPaid: Int = 0,
    val tixEarned: Int = 0,
    /** Why the spot ended, in the server's words; blank while active. */
    val endReason: String = "",
    /** The last whole night that counted for them; null while active. */
    val lastNight: Int? = null,
    /** The server lets this spot report apps and take a report back. */
    val canReport: Boolean = false,
    /** Tonight is their first night and not owed: opening the apps pays, and missing it is no miss. */
    val optionalNight: Boolean = false,
) {
    /** The spot is over before the run: left, out, released or removed. Not a run that finished. */
    val ended: Boolean get() = state in ENDED

    private companion object {
        val ENDED = setOf("left", "out", "released", "removed")
    }
}

/**
 * The crew as tonight's work reads it. A volunteer who joined with little of the day left owes
 * nothing on that first night, so the server sends every app as optional; the night is still theirs
 * to do and pays, so the page that offers it takes them as tonight's apps. Everything that counts
 * what is owed (badges, reminders, the night in one line) keeps the crew as it came.
 */
internal val Crew.tonight: Crew
    get() = if (volunteer?.optionalNight == true && apps.isEmpty()) copy(apps = optional, optional = emptyList()) else this

/** Their optional first night has apps left to open. */
internal val Crew.optionalLeft: Boolean
    get() = volunteer?.optionalNight == true && tonight.owed > 0
