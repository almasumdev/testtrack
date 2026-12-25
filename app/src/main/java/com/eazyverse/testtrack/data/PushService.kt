package com.eazyverse.testtrack.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.eazyverse.testtrack.MainActivity
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.TappedNote
import com.eazyverse.testtrack.domain.ChatSignals
import com.eazyverse.testtrack.domain.ServerWords
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Incoming push.
 *
 * Messages are sent **data-only**, on purpose. A message carrying a `notification` block is posted
 * by the system when the app is in the background, and this class never runs, which means no
 * channel of ours, no icon of ours, and no way to open the group it is about. Data-only messages
 * always arrive here, so every notification looks the same whichever state the app is in.
 *
 * Recognised keys:
 *
 * ```
 * title    headline. Required; a message without one is dropped rather than posted blank.
 * body     supporting line.
 * title_key, title_args, body_key, body_args  which sentence each is, where the server wrote it
 *          (domain/ServerWords.kt).
 * kind     what it is about, from our server: "crew" and "private" open the Crew tab, "chat" that crew's chat.
 * ref      the id of the thing, so two notes about one crew replace each other.
 * count    chat only: messages waiting. mention: "1" when one of them names the reader.
 * ```
 */
class PushService : FirebaseMessagingService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    /**
     * A token can be reissued at any time, unprompted.
     *
     * Sent straight to our server, because until it is, this device is unreachable and nothing
     * else in the app has a reason to notice.
     */
    override fun onNewToken(token: String) {
        AuthRepo.uid ?: return
        scope.launch { PushRepo.toServer(token) }
    }

    // See ReminderWorker.post: the notify at the end is inside runCatching, which lint cannot see
    // through. A tester who declined notifications is a supported state, not an error path.
    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        // Ours in the phone's words where the push says which sentence it is; otherwise the server's English.
        val title = ServerWords.push(data, "title") ?: data["title"] ?: message.notification?.title ?: return
        val body = ServerWords.push(data, "body") ?: data["body"] ?: message.notification?.body.orEmpty()

        // Nothing to show and nowhere to send them: a tester who has signed out has no crews.
        if (AuthRepo.uid == null) return

        // Ours carry a kind. Anything without one is the old Firestore-era version's sender, which
        // may still be running for people who have not updated, about groups that no longer exist.
        if (data["kind"].isNullOrEmpty()) return

        // Before the permission check: the tiles and the tab move even when nothing can be drawn.
        val chat = data["kind"] == "chat"
        if (chat) ChatSignals.tick(data["ref"].orEmpty())

        PushRepo.ensureChannel(this)
        if (!PushRepo.granted(this)) return

        // The chat it is about is on screen and shows it within seconds.
        if (chat) {
            if (ChatSignals.openCrew != data["ref"]) ChatNotifications.show(this, data)
            return
        }

        // Feedback has its own channel and its own memory of what it has already said.
        if (data["kind"] == "feedback") {
            FeedbackWatch.fromPush(this, title, body, data["event"].orEmpty(), data["ref"].orEmpty())
            return
        }

        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                // A private test lives on the Crew tab too: an invite, an answer, or testing that stopped.
                if (data["kind"] == "crew" || data["kind"] == "private") putExtra(TappedNote.EXTRA_OPEN_CREW, true)
            }
        // One slot per thing it is about, so a note about one crew replaces the last one about
        // it rather than stacking, and does not overwrite one about another.
        val slot = listOfNotNull(data["kind"], data["ref"]).joinToString(":")
        val pending =
            PendingIntent.getActivity(
                this,
                // One slot per group, so a nudge about Group A does not overwrite the intent of a
                // nudge about Group C that is still on screen.
                slot.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat
                .Builder(this, PushRepo.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pending)
                .build()

        // Same id per group, so a second reminder about the same cohort replaces the first rather
        // than stacking up over a day of them.
        runCatching {
            NotificationManagerCompat
                .from(this)
                .notify(slot.ifEmpty { "general" }.hashCode(), notification)
        }
    }
}
