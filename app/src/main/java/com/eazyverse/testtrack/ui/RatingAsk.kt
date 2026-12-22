package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import mkit.ui.RatingStars

/**
 * Where a rating goes, from every row of stars: only the fifth opens the Play listing, the rest ask what
 * could be better first ([FeedbackAsk]). With no mail app on the phone they have nowhere to go but Play.
 */
internal fun ratingOpensPlay(
    stars: Int,
    canMail: Boolean,
): Boolean = stars == 5 || !canMail

/**
 * The ask after a value moment, when Play's own card could not be shown: the About page's rating
 * in a dialog, the same stars, with the two ways out an unbidden ask owes somebody.
 *
 * A low star swaps this same dialog's contents for the feedback ask. One dialog on screen, never a
 * stack to dismiss. "Don't ask again" is only on the first: a low star already answered.
 */
@Composable
fun RatingAsk(onClose: () -> Unit) {
    val context = LocalContext.current
    var low by remember { mutableIntStateOf(0) }

    fun never() {
        ReviewMoment.optOut(context)
        onClose()
    }

    fun later() {
        ReviewMoment.markAsked(context)
        onClose()
    }

    if (low == 0) {
        Ask(
            title = "Enjoying TestTrack?",
            body = "Rate it on Google Play.",
            dismiss = "Not now",
            onDismiss = ::later,
            alt = "Don't ask again",
            onAlt = ::never,
            altQuiet = true,
        ) {
            RatingStars(
                onRated = { stars ->
                    if (ratingOpensPlay(stars, canMail(context))) {
                        ReviewMoment.markRated(context)
                        openPlayListing(context)
                        onClose()
                    } else {
                        low = stars
                    }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    } else {
        FeedbackAsk(
            onSend = {
                ReviewMoment.markAsked(context)
                sendFeedback(context, stars = low)
                onClose()
            },
            onLater = ::later,
        )
    }
}

/**
 * The ask after a low star, from the About page and from [RatingAsk]: two answers, and only
 * `Send feedback` opens anything. No `Never` here: it only ever follows a star the person pressed
 * themselves, so there is nothing to opt out of.
 */
@Composable
internal fun FeedbackAsk(
    onSend: () -> Unit,
    onLater: () -> Unit,
) = Ask(
    title = "Tell us what could be better",
    body = "We read every message.",
    confirm = "Send feedback",
    onConfirm = onSend,
    dismiss = "Not now",
    onDismiss = onLater,
)
