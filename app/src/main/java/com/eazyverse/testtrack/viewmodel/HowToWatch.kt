package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.Telemetry

/** A how-to video opened, passed on from the screens, which do not reach data themselves. */
object HowToWatch {
    /** [from] is "popup", "spot" or "settings". */
    fun opened(
        video: String,
        bangla: Boolean,
        from: String,
    ) = Telemetry.howToOpened(video, bangla, from)
}
