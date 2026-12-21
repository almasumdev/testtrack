package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.domain.InviteStatus
import com.eazyverse.testtrack.domain.InvitedPerson
import java.time.Instant

/**
 * Debug-only switches for looking at states that are normally gone too fast to see.
 *
 * A release build ignores every one of them, whatever they are set to here.
 */
object DebugLooks {
    /**
     * Hold every tab on its loading state, as if the answer never came, so the shimmer (and the
     * robot on Profile) can be looked at for as long as needed.
     */
    private const val HOLD_LOADING = false

    val holdLoading: Boolean get() = BuildConfig.DEBUG && HOLD_LOADING

    /**
     * Open the after-a-value-moment rating ask ([RatingAsk]) as soon as the app starts, so it can be
     * looked at without waiting for the moment that really triggers it.
     */
    private const val SHOW_RATING_ASK = false

    val showRatingAsk: Boolean get() = BuildConfig.DEBUG && SHOW_RATING_ASK

    /**
     * Show the how-to welcome popup on every start, skipping the new-user, snooze and never checks,
     * so it can be looked at with any account. Set back to false when done.
     */
    private const val SHOW_HOWTO_WELCOME = false

    val showHowToWelcome: Boolean get() = BuildConfig.DEBUG && SHOW_HOWTO_WELCOME

    /**
     * Show the invite row, the Invite a developer page with a sample list (one person per status)
     * and share text with sample numbers, and the "You were invited" card on the sign-in sheet,
     * without a Google sign-in. Set back to false when done.
     */
    private const val SHOW_INVITE_PREVIEW = false

    val showInvitePreview: Boolean get() = BuildConfig.DEBUG && SHOW_INVITE_PREVIEW

    /** Temporary Crew UI preview: only seeded member apps, only a debug build on dev. */
    private const val CREW_DEMO_INSTALLED = true

    internal fun crewDemoCopy(pkg: String): HereCopy? =
        demoCrewCopy(pkg, CREW_DEMO_INSTALLED && BuildConfig.DEBUG && BuildConfig.VERSION_NAME.endsWith("-dev"))

    internal fun crewDemoRoundMessage(apps: List<CrewApp>): String? =
        if (apps.any { crewDemoCopy(it.packageName) != null }) {
            "Demo preview: these apps are shown as installed. A real installed app is needed to start a testing round."
        } else {
            null
        }
}

/** Sample people for the debug-only invite preview, one per status, newest first. */
internal fun invitePreviewPeople(now: Instant): List<InvitedPerson> {
    val day = 86_400L

    fun person(
        name: String,
        status: InviteStatus,
        joinedDaysAgo: Long,
        deadlineInDays: Long = 30,
        crewDay: Int? = null,
        youGot: Int = 0,
    ) = InvitedPerson(
        id = name,
        name = name,
        photo = "",
        joinedAt = now.minusSeconds(joinedDaysAgo * day),
        deadline = now.plusSeconds(deadlineInDays * day),
        status = status,
        youGot = youGot,
        theyGot = if (status == InviteStatus.PAID || status == InviteStatus.THEM_ONLY) 100 else 0,
        crewDay = crewDay,
    )
    return listOf(
        person("Rafi Ahmed", InviteStatus.WAITING, 3, deadlineInDays = 57),
        person("Nadia Karim", InviteStatus.IN_CREW, 9, crewDay = 4),
        person("Maya Lin", InviteStatus.PAID, 18, youGot = 100),
        person("Jon Berg", InviteStatus.THEM_ONLY, 25),
        person("Sam Ortiz", InviteStatus.NOT_FINISHED, 31),
        person("Lee Chan", InviteStatus.EXPIRED, 70),
        person("Ana Silva", InviteStatus.NOT_COUNTED, 90),
        person("Deleted account", InviteStatus.GONE, 50),
    )
}
