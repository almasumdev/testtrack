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
import com.eazyverse.testtrack.domain.noteSlot
import com.eazyverse.testtrack.domain.pushIsForThisAccount
import com.eazyverse.testtrack.net.ApiSession
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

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
 * kind     what it is about, from our server, which decides where a tap goes: see domain/PushRules.kt.
 * ref      the id of the thing. Two notes about one thing that say the same replace each other.
 * uid      the server id of the account it is for. Another account's push is dropped.
 * quiet    "1" at night where the member is: posted without sound or vibration.
 * count    chat only: messages waiting. mention: "1" when one of them names the reader.
 * ```
 */
class PushService : FirebaseMessagingService() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    /**
     * A token can be reissued at any time, unprompted.
     *
     * Queued for our server at once and tried until it hears it, because until it does, this device
     * is unreachable and nothing else in the app has a reason to notice. See [PushTokenWork].
     */
    override fun onNewToken(token: String) = PushTokenWork.enqueue(this)

    // See ReminderWorker.post: the notify at the end is inside runCatching, which lint cannot see
    // through. A tester who declined notifications is a supported state, not an error path.
    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        // Ours in the phone's words where the push says which sentence it is; otherwise the server's English.
        val title = ServerWords.push(data, "title") ?: data["title"] ?: message.notification?.title ?: return
        val body = ServerWords.push(data, "body") ?: data["body"] ?: message.notification?.body.orEmpty()

        // Signed out has no crews to hear about, and one sent for an account this phone has since left is
        // not for it. By our own id: a change of Google account can leave Google's sign-in behind.
        ApiSession.load(this)
        if (!pushIsForThisAccount(data["uid"], ApiSession.userId)) return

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

        val quiet = data["quiet"] == "1"
        // Feedback has its own channel and its own memory of what it has already said.
        if (data["kind"] == "feedback") {
            FeedbackWatch.fromPush(this, title, body, data["event"].orEmpty(), data["ref"].orEmpty(), quiet)
            return
        }

        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(TappedNote.EXTRA_NOTE_KIND, data["kind"])
                putExtra(TappedNote.EXTRA_NOTE_REF, data["ref"])
                putExtra(TappedNote.EXTRA_NOTE_SEAT, data["seat_id"])
                putExtra(TappedNote.EXTRA_NOTE_EVENT, data["event"])
                putExtra(TappedNote.EXTRA_NOTE_SETUP, data["setup_id"])
            }
        val slot = noteSlot(data)
        val pending =
            PendingIntent.getActivity(
                this,
                // Follows the slot, so one note does not overwrite the tap of another still on screen.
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
                .setSilent(quiet)
                .setContentIntent(pending)
                .build()

        // The same slot again replaces the note rather than stacking. See [noteSlot].
        runCatching {
            NotificationManagerCompat
                .from(this)
                .notify(slot.hashCode(), notification)
        }
    }
}
