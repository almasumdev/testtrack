package com.eazyverse.testtrack.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * A message written here that the server may not have yet, kept on the phone so it goes when the
 * connection is back, even after the app was closed. Its [id] and words never change: sending
 * again is the same message to the server. A [failed] one was refused for good and waits for the
 * person to try again or remove it.
 */
@Serializable
data class QueuedChat(
    val id: String,
    val text: String,
    @SerialName("reply_to") val replyTo: String? = null,
    /** The preview of the message answered, as it was when this was written. */
    val quote: ApiChatReply? = null,
    val mentions: List<ApiChatMention> = emptyList(),
    @SerialName("picture_id") val pictureId: String? = null,
    /** Where the picture waits on the phone until the server has it. */
    @SerialName("picture_uri") val pictureUri: String? = null,
    @SerialName("picture_sent") val pictureSent: Boolean = false,
    /** When it was written, in epoch milliseconds. */
    val at: Long = 0,
    val failed: Boolean = false,
    val error: String = "",
)

@Serializable
data class ChatOutboxFile(
    val v: Int = ChatOutbox.VERSION,
    val items: List<QueuedChat> = emptyList(),
)

/**
 * The unsent messages of each crew, one file per crew, through [ApiCache] so they go with the
 * session on sign-out: one account's words never go out under another.
 */
object ChatOutbox {
    const val VERSION = 1

    /** A message older than this is dropped unread: its picture file is cleared by then too. */
    const val KEEP_MS = 2 * 24 * 60 * 60 * 1000L

    // Not under "/chat/": the kept chats' pruning matches that prefix.
    private fun path(crewId: String) = "/outbox/chat/$crewId"

    /** What waits for [crewId], oldest first; none when unreadable or of another version. A disk read. */
    fun read(
        crewId: String,
        now: Long = System.currentTimeMillis(),
    ): List<QueuedChat> =
        ApiCache
            .read(path(crewId))
            ?.let { runCatching { Api.json.decodeFromString<ChatOutboxFile>(it) }.getOrNull() }
            ?.takeIf { it.v == VERSION }
            ?.items
            ?.filter { it.id.isNotBlank() && now - it.at < KEEP_MS }
            ?.sortedBy { it.at }
            .orEmpty()

    /** Keep [items] for [crewId] (none removes the file); refused if the session changed since [generation]. */
    fun write(
        crewId: String,
        items: List<QueuedChat>,
        generation: Long,
    ) {
        if (items.isEmpty()) {
            ApiCache.drop(path(crewId), generation)
        } else {
            ApiCache.write(path(crewId), Api.json.encodeToString(ChatOutboxFile(items = items)), generation)
        }
    }
}
