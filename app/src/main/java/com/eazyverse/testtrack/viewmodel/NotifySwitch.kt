package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.Session

/** Notifications on or off, for every page that shows it. See [Session.notificationsGranted]. */
object NotifySwitch {
    private const val PREFS = "testing_notifications"
    private const val REFUSED = "refused"

    val on: Boolean get() = Session.notificationsGranted

    /** Reads the phone again. Newly on, this phone is registered for push at once. */
    fun refresh(context: Context) {
        Session.refreshNotifications(context)
        // Turned on since: Android starts counting refusals again, and so do we.
        if (on && refusedBefore(context)) keepRefused(context, false)
    }

    /** The Crews channel's id where only that channel is off. Null where the app's own page is the one to open. */
    fun offChannel(context: Context): String? = PushRepo.CHANNEL_REMINDERS.takeIf { PushRepo.crewsChannelOff(context) }

    /** Whether Android's dialog was refused before. See [com.eazyverse.testtrack.domain.NotifyAsk]. */
    fun refusedBefore(context: Context): Boolean = prefs(context).getBoolean(REFUSED, false)

    fun keepRefused(
        context: Context,
        refused: Boolean,
    ) = prefs(context).edit { putBoolean(REFUSED, refused) }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
