package com.eazyverse.testtrack.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.eazyverse.testtrack.MainActivity
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.ServerWords
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import kotlinx.serialization.json.JsonObject

/**
 * Crew chat on the notification shade: one notification per crew, replaced as messages come, so a
 * busy evening is "5 new in Crew 81" rather than five. A mention has its own, louder channel, so it
 * can be heard while ordinary messages are quiet. Tapping opens that crew's chat.
 *
 * No Reply or Mark-read actions yet: a reply from the shade needs the composer's rules (links,
 * the day's allowance) somewhere other than the chat, and that is a later piece.
 */
object ChatNotifications {
    const val CHANNEL = "crew_chat"
    const val CHANNEL_MENTIONS = "crew_chat_mentions"

    /** Both channels, made with the others so they are in system settings before the first message. */
    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // Made again on a phone that has them, this only renames them in the app's language.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, tr(R.string.sys_chat_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = tr(R.string.sys_chat_channel_about)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MENTIONS, tr(R.string.sys_chat_mentions_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr(R.string.sys_chat_mentions_channel_about)
            },
        )
    }

    /**
     * A chat push, drawn. The server's data: `ref` the crew, `count` the messages waiting,
     * `mention` "1" when one of them names you, and `title` and `body` in its own words.
     *
     * The caller has checked the permission; the notify is in runCatching for a switch flipped since.
     */
    @SuppressLint("MissingPermission")
    fun show(
        context: Context,
        data: Map<String, String>,
    ) {
        val crewId = data["ref"].orEmpty()
        if (crewId.isBlank()) return
        val title = ServerWords.push(data, "title") ?: data["title"].orEmpty()
        if (title.isBlank()) return
        val count = data["count"]?.toIntOrNull() ?: 1
        val mention = data["mention"] == "1"
        // "Crew 81" and "5 new messages. Sofia: ..." from the server read as one line here.
        val heading = if (count > 1 && !mention) trn(R.plurals.sys_chat_new_in, count, count, title) else title
        val body = chatBody(data, count)
        ensureChannels(context)
        val intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_CHAT, crewId)
            }
        val pending =
            PendingIntent.getActivity(
                context,
                tag(crewId).hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            NotificationCompat
                .Builder(context, if (mention) CHANNEL_MENTIONS else CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(heading)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setNumber(count)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setOnlyAlertOnce(!mention)
                .setPriority(if (mention) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pending)
                .build()
        runCatching { NotificationManagerCompat.from(context).notify(tag(crewId), ID, notification) }
    }

    /**
     * The push's words under a heading that already counts the messages. A server that sends the
     * sentence's key and args says which part is the newest message; from an older one, or a push
     * too big to carry them, the count in front of the body is cut off.
     */
    internal fun chatBody(
        data: Map<String, String>,
        count: Int,
    ): String {
        val key = data["body_key"].orEmpty()
        val args = ServerWords.pushArgs(data, "body")
        val newest =
            when {
                key.startsWith(MANY_TYPED) -> typedLine(key.removePrefix(MANY_TYPED), args)
                key.startsWith(MANY_PICTURE) -> pictureLine(key.removePrefix(MANY_PICTURE), args)
                else -> ServerWords.text(key, args)
            }
        return newest ?: data["body"].orEmpty().removePrefix("$count new messages.").removePrefix(" ")
    }

    /** "Sofia: see you tonight". [writer] is the key's end for a writer with no name of their own. */
    private fun typedLine(
        writer: String,
        args: JsonObject?,
    ): String? {
        val name =
            when (writer) {
                "" -> ServerWords.words(args, "name")
                "_developer" -> ServerWords.text("name.developer")
                "_deleted" -> ServerWords.text("name.deleted_account")
                else -> null
            } ?: return null
        val line = ServerWords.words(args, "line") ?: return null
        return tr(R.string.srv_push_chat_named_line, name, line)
    }

    private fun pictureLine(
        writer: String,
        args: JsonObject?,
    ): String? =
        if (writer.isEmpty()) {
            ServerWords.words(args, "name")?.let { tr(R.string.sys_chat_sent_picture, it) }
        } else {
            ServerWords.text("push.chat_picture_body$writer")
        }

    /** Gone from the shade: the chat it was about is open. */
    fun cancel(
        context: Context,
        crewId: String,
    ) {
        runCatching { NotificationManagerCompat.from(context).cancel(tag(crewId), ID) }
    }

    private fun tag(crewId: String) = "chat:$crewId"

    private const val MANY_TYPED = "push.chat_many_body"
    private const val MANY_PICTURE = "push.chat_many_picture_body"

    /** One id for all of them; the tag tells crews apart. */
    private const val ID = 7_301
}
