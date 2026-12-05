package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.ui.CrewApp

/** The round's stop for [this] app, with [notes] as its sign-in. The reader's own app is marked so no visit or picture is made for it. */
internal fun CrewApp.toStop(notes: String) =
    RoundStore.Stop(
        id,
        packageName,
        label,
        notes,
        day = day,
        privateTestId = privateTestId,
        pictureOnly = pictureDue,
        own = own,
    )

/*
 * The member's own app sits last in a round and shows no control, so the control's count and the
 * words about the round are of the crew apps only.
 */

/** How many crew apps the round has, the own app left out. */
internal val RoundStore.Round.crewTotal get() = stops.count { !it.own }

/** The crew app on screen's place among the crew apps, from zero. */
internal val RoundStore.Round.crewIndex get() = stops.take(index).count { !it.own }

/** Crew apps still to run after the current stop. */
internal val RoundStore.Round.crewLeft get() = stops.drop(index + 1).count { !it.own }
