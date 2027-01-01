package com.eazyverse.testtrack.domain

/*
 * The rules for a push that need no phone: which notification it takes, who it is for, and where
 * a tap on it leads.
 */

private const val APPS_LEFT = "push.apps_left_title"

/** Tonight's reminder where every app left needs its feedback first. It takes the place of [APPS_LEFT]. */
private const val FEEDBACK_FIRST = "push.feedback_first_title"

/** The next one of these takes the last one's place whatever its words: a later day, or a newer count. */
private val BY_KEY = setOf("push.missed_day_title", "push.bare_day_title", "push.feedback_due_title")

/**
 * The notification slot a push takes. A note replaces only one of the same [data] kind and ref that
 * says the same thing, so a warning is not lost under later news about the same crew. The words are
 * the server's key and raw English title, the same in every language of the phone. Tonight's count of
 * apps left replaces yesterday's, as does the ask for feedback that stands in for it; a server that
 * sends no keys says the count in a title ending "left today".
 */
internal fun noteSlot(data: Map<String, String>): String {
    val kind = data["kind"].orEmpty()
    val key = data["title_key"].orEmpty()
    val title = data["title"].orEmpty()
    if (key == APPS_LEFT || key == FEEDBACK_FIRST || (key.isEmpty() && title.endsWith(" left today"))) return "$kind:$APPS_LEFT"
    val words = if (key in BY_KEY) key else "$key:$title"
    return "$kind:${data["ref"].orEmpty()}:$words"
}

/**
 * Whether a push naming [uid] is for the account signed in here, whose id on our server is [mine].
 * [mine] is null while signed out, when none is. A server that names nobody lets it through.
 */
internal fun pushIsForThisAccount(
    uid: String?,
    mine: String?,
): Boolean = mine != null && (uid.isNullOrEmpty() || uid == mine)

/** Where a tap on a note from our server leads, from home. */
sealed interface TapTarget {
    /**
     * The Crew tab, and over it the page of [crewId] where one is named and the reader is still in
     * it, with the sheet of the app in [seatId] open where the note is about that one app.
     */
    data class CrewTab(
        val crewId: String? = null,
        val seatId: String? = null,
    ) : TapTarget

    /**
     * The page of the reader's volunteer setup in [crewId], over the Open tab. An older push does not
     * name the setup itself, so [setupId] may be null; one that can't be found leaves the Open tab.
     */
    data class Setup(
        val crewId: String,
        val setupId: String? = null,
    ) : TapTarget

    /** The Crew tab on Run, where the Play feedback a crew is owed is asked for. */
    data object CrewRun : TapTarget

    data object Invites : TapTarget

    /** Circle, with the team's notice at the top of its list. */
    data object Notice : TapTarget

    /** The page of one of the reader's reviews, over Circle. */
    data class Review(
        val reviewId: String,
    ) : TapTarget
}

/** What a crew note says about a setup that is still a setup, or ended as one. Confirmed, it is a crew like any other. */
private val SETUP_EVENTS =
    setOf("volunteer_setup_app_added", "volunteer_setup_hour_left", "volunteer_setup_expired", "volunteer_setup_released")

/** The evening's notes about Play feedback. They count over every crew, so they name none. */
private val FEEDBACK_EVENTS = setOf("feedback_due", "feedback_first")

/** Null for a note that only opens the app. Chat notes have their own way. */
internal fun tapTarget(
    kind: String?,
    ref: String?,
    seatId: String? = null,
    event: String? = null,
    setupId: String? = null,
): TapTarget? =
    when (kind) {
        "crew" if event in SETUP_EVENTS && !ref.isNullOrEmpty() -> TapTarget.Setup(ref, setupId?.takeIf { it.isNotEmpty() })
        "crew" if event in FEEDBACK_EVENTS && ref.isNullOrEmpty() -> TapTarget.CrewRun
        "crew" -> TapTarget.CrewTab(ref?.takeIf { it.isNotEmpty() }, seatId?.takeIf { it.isNotEmpty() })
        // A private test lives on the Crew tab too: an invite, an answer, or testing that stopped.
        "private" -> TapTarget.CrewTab()
        "invite" -> TapTarget.Invites
        "notice" -> TapTarget.Notice
        // Only the feedback notes that ask for a page carry this; the rest open Circle (FeedbackWatch).
        "feedback" -> ref?.takeIf { it.isNotEmpty() }?.let { TapTarget.Review(it) }
        else -> null
    }
