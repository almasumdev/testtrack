package com.eazyverse.testtrack.ui

/**
 * The reader has been in a crew's chat: its tile shows nothing unread at once, ahead of the reload
 * that confirms it. A load already on its way was asked before and may still say unread, so it no
 * longer counts.
 */
fun CrewViewModel.chatSeen(crewId: String) {
    loads++
    reloading = false
    showCrews(served.map { if (it.id == crewId) it.copy(chatUnread = 0) else it })
}

/**
 * The events that change the reader's crews: a seat, a visit, a volunteer spot, one being set up, a private run, a chat
 * read, a chat that must be read again, and a counted visit on a crew.
 */
internal val CREW_LIVE_TYPES =
    setOf(
        "seat.mine",
        "visit.recorded",
        "volunteer.changed",
        "volunteer.setup",
        "private.changed",
        "chat.read",
        "chat.refresh",
        "crew.visit",
    )
