package com.eazyverse.testtrack.domain

/*
 * What the app brings by itself when it is opened: a dialog or a card, one an open. A notice from the
 * team is the exception: it comes beside whatever this open has had. Circle's volunteer card is not
 * brought at all: it stands there for as long as a spot is free, and only the community card gives
 * way to it. Plain functions; the view model brings the facts and keeps what this open has had.
 */

/** Everything that may come by itself, the first in line first. */
enum class LaunchItem {
    FORCED_UPDATE,
    RESTART,
    NEW_GROUP,

    /** A notice from the team: the card on Circle, Crew and My apps. */
    NOTICE,

    RATING,

    /** Circle's offer of notifications. */
    OFFER,
    COMMUNITY,

    /** The community once more, as a card on Circle, after its dialog has been put off for good. */
    COMMUNITY_CARD,
    ;

    /** A card in a list. Everything else is a pop-up over the page. */
    val isCard: Boolean get() = this == NOTICE || this == COMMUNITY_CARD
}

/** Whether this open knows yet if the new testers group dialog has something to ask. */
enum class GroupAnswer {
    WAITING,

    /** It could not be read this time. */
    FAILED,
    SETTLED,
}

/** What there is to bring now. */
data class LaunchFacts(
    val forcedUpdate: Boolean = false,
    val restart: Boolean = false,
    /** The new testers group dialog wants to be up. */
    val newGroup: Boolean = false,
    val groupAnswer: GroupAnswer = GroupAnswer.SETTLED,
    /** By what the phone remembers, that dialog may well come once its answer is in. */
    val groupLikely: Boolean = false,
    /** A notice may show now: not closed, and not held back for the next open by a notice closed in this one. */
    val notice: Boolean = false,
    val rating: Boolean = false,
    /** The offer stood back for a card in the open before, so this one is kept for it. */
    val offer: Boolean = false,
    val community: Boolean = false,
    /** The volunteer card is there: the community card stays away, so there are never three. */
    val volunteer: Boolean = false,
    val communityCard: Boolean = false,
) {
    /** The group dialog is up or may still come this open. */
    val groupAhead: Boolean get() = newGroup || (groupAnswer == GroupAnswer.WAITING && groupLikely)
}

/**
 * The card for the top of the list, or null for none. A notice comes first, whatever this open has
 * had: the card stands in the list under any dialog, and takes the place of a community card already
 * up. [taken] is what this open has had already, and [closed] says a card was closed in
 * it: from then on only a notice fills the place, so no other card pops into it before the next open.
 */
fun cardTurn(
    facts: LaunchFacts,
    taken: LaunchItem?,
    closed: Boolean,
): LaunchItem? =
    when {
        facts.notice -> LaunchItem.NOTICE
        closed || facts.volunteer -> null
        // One already up stays, whatever has come since but a notice or a volunteer spot.
        taken == LaunchItem.COMMUNITY_CARD -> taken.takeIf { facts.communityCard }
        taken != null -> null
        facts.forcedUpdate || facts.restart || facts.groupAhead -> null
        facts.rating || facts.offer || facts.community -> null
        facts.communityCard -> LaunchItem.COMMUNITY_CARD
        else -> null
    }

/**
 * Whether the dialog [item] may open now. The restart dialog is not asked about: it follows the
 * person's own download. [popUp] is the pop-up this open has had, which a card since does not undo.
 */
fun dialogTurn(
    item: LaunchItem,
    facts: LaunchFacts,
    taken: LaunchItem?,
    closed: Boolean,
    popUp: LaunchItem? = taken?.takeUnless { it.isCard },
): Boolean {
    if (facts.forcedUpdate || facts.restart) return false
    val first = popUp == null || popUp == item
    val free = first && (taken == null || taken == item)
    return when (item) {
        // Its answer may come after a card is up: a card does not hold it back, another pop-up does.
        LaunchItem.NEW_GROUP -> first
        LaunchItem.RATING -> free && !closed && !facts.groupAhead && !facts.notice
        LaunchItem.OFFER -> free && !closed && !facts.groupAhead && !facts.notice && !facts.rating
        // Never on a guess about the group: without its answer, not in this open.
        LaunchItem.COMMUNITY ->
            free &&
                !closed &&
                facts.community &&
                facts.groupAnswer == GroupAnswer.SETTLED &&
                !facts.newGroup &&
                !facts.notice &&
                !facts.rating &&
                !facts.offer
        else -> false
    }
}
