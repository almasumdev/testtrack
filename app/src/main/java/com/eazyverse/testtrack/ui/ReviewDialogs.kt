package com.eazyverse.testtrack.ui

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.tr
import java.time.Instant

/**
 * Open an app's Play listing.
 *
 * The market scheme first, which lands inside the Play app where the review sheet actually is.
 * The web address is the fallback for a device with no Play, where at least the page loads.
 */
fun openPlay(
    context: Context,
    packageName: String,
) {
    openPlayListingOf(context, packageName)
}

/** Open the app being reviewed, if it is there. */
fun openApp(
    context: Context,
    packageName: String,
) {
    val launch = context.packageManager.getLaunchIntentForPackage(packageName)
    if (launch != null) {
        runCatching { context.startActivity(launch) }
    } else {
        openPlay(context, packageName)
    }
}

/** What giving [job] up does. Before the install nothing has been started, and a slot goes only where one is held. */
internal fun giveUpWords(
    job: ReviewJob,
    now: Instant = Instant.now(),
): String =
    when {
        job.review.state != "claimed" -> tr(R.string.review_giveup_released)
        job.slotHold(now) is SlotHold.Held -> tr(R.string.review_giveup_slot_opens)
        else -> tr(R.string.review_giveup_nothing)
    }

/** Giving a review up for good, said plainly before it happens. */
@Composable
fun GiveUpDialog(
    onGiveUp: () -> Unit,
    onDismiss: () -> Unit,
    /** What it means for this review: [giveUpWords]. */
    body: String,
) {
    Ask(
        title = tr(R.string.review_giveup_title),
        body = body,
        confirm = tr(R.string.review_giveup_confirm),
        destructive = true,
        onConfirm = onGiveUp,
        onDismiss = onDismiss,
    )
}

/**
 * Asking to capture the whole screen, by name: on Android 14 and later the default is "share one
 * app", which adds an app picker to a one-tap screenshot.
 */
fun wholeScreenCapture(context: Context): Intent {
    val projections = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        projections.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
    } else {
        projections.createScreenCaptureIntent()
    }
}
