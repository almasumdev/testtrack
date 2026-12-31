package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.Session

/** The lists that draw a crew as a strip of app icons. */
enum class StripList { LOBBY, RUN, VOLUNTEER }

/** How many icons each strip held at the last load, so a placeholder has the same slots as what replaces it. */
object CrewStrips {
    /** The strip at [index] of [list], or null where the last load had none there. */
    fun at(
        list: StripList,
        index: Int,
    ): Int? = Session.stripCounts(list.name).getOrNull(index)?.takeIf { it > 0 }

    fun keep(
        list: StripList,
        counts: List<Int>,
    ) = Session.keepStripCounts(list.name, counts)
}
