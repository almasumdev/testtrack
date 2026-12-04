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
