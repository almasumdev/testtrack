package com.eazyverse.testtrack.ui

/** Your crews out of an answer, without any volunteer spot the reader left. */
internal fun crewsOf(answer: com.eazyverse.testtrack.net.CrewList): List<Crew> =
    answer.mine.map { it.toCrew() } +
        answer.volunteering.map { it.toVolunteerCrew() }.filter { it.volunteer?.state != "left" }
