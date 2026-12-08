package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/**
 * What the shell and Circle tell the how-to popup, and whether it is up.
 *
 * Circle reports when its list has answered and whether this account has something of its own in it;
 * the popup waits for the first and is retired by the second. [showing] is read by the shell, which
 * holds the rating ask back while the popup is open.
 */
internal class HowToWelcomeState {
    var showing by mutableStateOf(false)
    var feedAnswered by mutableStateOf(false)
    var feedInvolved by mutableStateOf(false)
    var feedNotifyOffer by mutableStateOf(false)
}

/**
 * The how-to popup's trigger and guards (HowToWelcome.kt is the popup itself).
 *
 * [seated] is a crew seat on the account: the header's open crew, or any crew this account has a seat
 * in. [somethingElseUp] says whether any other thing the shell can put up is up (rating ask, sign-in
 * sheet, update dialog, pickers), which the popup never opens over. Circle's notification offer is
 * counted from [state].
 */
@Composable
internal fun HowToWelcomeHost(
    state: HowToWelcomeState,
    seated: Boolean,
    somethingElseUp: () -> Boolean,
) {
    val context = LocalContext.current
    val elseUp by rememberUpdatedState(somethingElseUp)
    LaunchedEffect(state.feedAnswered, state.feedInvolved, seated) {
        if (state.feedAnswered && !DebugLooks.showHowToWelcome) {
            HowToCards.retirePopup(context, System.currentTimeMillis(), state.feedInvolved, seated)
        }
    }
    LaunchedEffect(state.feedAnswered) {
        if (!state.feedAnswered || HowToCards.handledThisStart) return@LaunchedEffect
        delay(600)
        // Everything read again after the pause, because the screen has had time to put something up.
        if (!state.feedAnswered || HowToCards.handledThisStart) return@LaunchedEffect
        // Decided for this start from here, shown or not: it is never tried again until the next one.
        HowToCards.handledThisStart = true
        // Debug preview: skips the new-user retire checks (involved, seated, 21 days) so any account
        // sees it, but still honours the viewer's own choices: "Don't show again" and the 3-day snooze.
        val preview = DebugLooks.showHowToWelcome
        val now = System.currentTimeMillis()
        val somethingUp = elseUp() || state.feedNotifyOffer
        if (!preview && HowToCards.retirePopup(context, now, state.feedInvolved, seated)) return@LaunchedEffect
        if (somethingUp || !HowToCards.popupDue(context, now)) return@LaunchedEffect
        if (!preview) HowToCards.markFirstSeen(context, now)
        state.showing = true
    }
    if (state.showing) HowToWelcome(onClose = { state.showing = false })
}
