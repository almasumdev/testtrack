package com.eazyverse.testtrack

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.navigation.NavHostController

/** The tab a tapped notification asks for, each true until the shell has switched to it. */
class TappedNote {
    val crew = mutableStateOf(false)
    val circle = mutableStateOf(false)

    fun read(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_CREW, false) == true) crew.value = true
        if (intent?.getBooleanExtra(EXTRA_OPEN_CIRCLE, false) == true) circle.value = true
    }

    companion object {
        /** A crew notification was tapped: open the Crew tab. */
        const val EXTRA_OPEN_CREW = "openCrew"

        /** A feedback notification was tapped: open the Circle tab. */
        const val EXTRA_OPEN_CIRCLE = "openCircle"
    }
}

/** Circle is a tab of home, so a page open over it closes to show it. */
@Composable
internal fun OpenCircleOnTap(
    nav: NavHostController,
    note: TappedNote,
) = LaunchedEffect(note.circle.value) {
    if (note.circle.value) nav.popBackStack(Routes.HOME, false)
}
