package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import java.util.Locale

/*
 * A crew with only a number is named "Crew 07" by the server. That exact shape is said in this
 * language's words; any other name is shown as it is. The name as sent is what is kept, compared
 * and sent back, so call [crewShown] only where a name is put on the screen.
 */

private val NUMBERED = Regex("Crew ([0-9]{2,})")

/** The server's own name for a crew, for data that came with only its [number]. */
fun serverCrewName(number: Int): String = "Crew %02d".format(Locale.ROOT, number)

/** [name] as a screen says it. */
fun crewShown(name: String): String = NUMBERED.matchEntire(name)?.let { tr(R.string.crew_number, it.groupValues[1]) } ?: name
