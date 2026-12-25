package com.eazyverse.testtrack.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.domain.NotifyAsk
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.NotifySwitch

/** What [rememberTurnOnNotifications] hands a page: [tap] for its button, [canAsk] for what to say on it. */
class TurnOnNotifications(
    /** Android is expected to show its own dialog on a tap, not its settings. */
    val canAsk: Boolean,
    val tap: () -> Unit,
)

/**
 * The one way to turn notifications on (or, once on, to reach the phone's settings).
 *
 * Asks with Android's own dialog while there is one to show, and opens settings otherwise. See
 * [NotifyAsk] for which. A grant shows on every page and registers this phone at once, and
 * [NotifySwitch] is read again on every return.
 *
 * What was known when the dialog opened is saved, so an answer given after a rotation still counts.
 */
@Composable
fun rememberTurnOnNotifications(): TurnOnNotifications {
    val context = LocalContext.current
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    var askedAt by rememberSaveable { mutableLongStateOf(0L) }
    // Bumped when Android's answer may have changed, so what the button says is read again.
    var checks by remember { mutableIntStateOf(0) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val answer =
                NotifyAsk.Answer(
                    granted = granted,
                    rationaleBefore = rationaleBefore,
                    rationaleAfter = rationale(context),
                    refusedBefore = NotifySwitch.refusedBefore(context),
                    tookMs = SystemClock.elapsedRealtime() - askedAt,
                )
            askedAt = 0L
            NotifySwitch.keepRefused(context, NotifyAsk.refused(answer))
            NotifySwitch.refresh(context)
            checks++
            if (NotifyAsk.onAnswer(answer) == NotifyAsk.Step.SETTINGS) openNotificationSettings(context)
        }
    WhileShown(
        onShow = {
            NotifySwitch.refresh(context)
            checks++
        },
        onHide = {},
    )
    val canAsk =
        remember(context, checks) {
            NotifyAsk.canAsk(Build.VERSION.SDK_INT, permitted(context), NotifySwitch.refusedBefore(context), rationale(context))
        }
    return TurnOnNotifications(canAsk) {
        when (NotifyAsk.onTap(NotifySwitch.on, Build.VERSION.SDK_INT, permitted(context))) {
            NotifyAsk.Step.ASK -> {
                val now = SystemClock.elapsedRealtime()
                // A second tap before the dialog is up would be refused at once, and read as a final no.
                if (askedAt == 0L || now - askedAt !in 0 until NotifyAsk.NO_DIALOG_MS) {
                    rationaleBefore = rationale(context)
                    askedAt = now
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            NotifyAsk.Step.SETTINGS -> openNotificationSettings(context)
            NotifyAsk.Step.NOTHING -> Unit
        }
    }
}

/** Whether notifications are off for the app, read again on every return. */
@Composable
fun rememberNotificationsOff(): Boolean {
    val context = LocalContext.current
    WhileShown(onShow = { NotifySwitch.refresh(context) }, onHide = {})
    return !NotifySwitch.on
}

private fun permitted(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun rationale(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ActivityCompat.shouldShowRequestPermissionRationale(context.findActivity(), Manifest.permission.POST_NOTIFICATIONS)

/**
 * This app's page in the system's notification settings. Where only the Crews channel is off, that
 * channel's own page, which is where its switch is.
 */
private fun openNotificationSettings(context: Context) {
    val page =
        if (PushRepo.crewsChannelOff(context)) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, PushRepo.CHANNEL_REMINDERS)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
    runCatching {
        context.startActivity(
            page
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
