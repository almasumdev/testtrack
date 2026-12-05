package com.eazyverse.testtrack.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * A crew's chat as the phone last held it, so the screen can open on it at once.
 *
 * Kept as the server's own wire types, with the picture's metadata only (never its bytes). Only
 * the newest [ChatCache.KEEP] messages are kept: older ones are fetched again when scrolled to,
 * and [moreBefore] says so. [v] ties the file to this layout: a snapshot of another version is
 * treated as none.
 */
@Serializable
data class ChatSnapshot(
    val v: Int = ChatCache.VERSION,
    val rev: Long = 0,
    val readRev: Long = 0,
    val state: String = "open",
    val canPost: Boolean = false,
    val whyNot: String = "",
    val muted: Boolean = false,
    val left: ApiChatLeft = ApiChatLeft(),
    val limits: ApiChatLimits = ApiChatLimits(),
    val bot: ApiChatBot = ApiChatBot(),
    val rulesNeeded: Boolean = false,
    val rulesVersion: Int = 0,
    val moreBefore: Boolean = false,
    val people: List<ApiChatPerson> = emptyList(),
    val messages: List<ApiChatMessage> = emptyList(),
    /** The accounts the reader had blocked when this was kept. */
    val blocked: List<String> = emptyList(),
)

/** The kept chats, one per crew, through [ApiCache] so they go with the session on sign-out. */
object ChatCache {
    const val VERSION = 1

    /** The newest this many messages are kept. */
    const val KEEP = 200

    private const val PREFIX = "/chat/"

    private fun path(crewId: String) = "$PREFIX$crewId"

    /** The kept chat of [crewId], or null if none, unreadable or of another version. A disk read. */
    fun read(crewId: String): ChatSnapshot? =
        ApiCache
            .read(path(crewId))
            ?.let { runCatching { Api.json.decodeFromString<ChatSnapshot>(it) }.getOrNull() }
            ?.takeIf { it.v == VERSION }

    /** Keep [snapshot] for [crewId], trimmed to the newest [KEEP]; refused if the session changed since [generation]. */
    fun write(
        crewId: String,
        snapshot: ChatSnapshot,
        generation: Long,
    ) = ApiCache.write(path(crewId), Api.json.encodeToString(trim(snapshot)), generation)

    /** Forget [crewId]'s chat (it is gone, no longer open to the reader, or must be read again). */
    fun drop(
        crewId: String,
        generation: Long,
    ) = ApiCache.drop(path(crewId), generation)

    /** Forget the chats of every crew not in [crewIds]. */
    fun keepOnly(
        crewIds: Set<String>,
        generation: Long,
    ) = ApiCache.keepOnly(PREFIX, crewIds.map(::path).toSet(), generation)

    /** [snapshot] with only the newest [KEEP] messages by seq, and [ChatSnapshot.moreBefore] set if any went. */
    fun trim(snapshot: ChatSnapshot): ChatSnapshot {
        val sorted = snapshot.messages.sortedBy { it.seq }
        if (sorted.size <= KEEP) return snapshot.copy(v = VERSION, messages = sorted)
        return snapshot.copy(v = VERSION, messages = sorted.takeLast(KEEP), moreBefore = true)
    }

    /**
     * [current] with [incoming] merged in by id (the incoming copy wins, so a deleted or held stub
     * replaces the message it was), in seq order. With [reset], [incoming] is the whole chat.
     */
    fun mergeWire(
        current: List<ApiChatMessage>,
        incoming: List<ApiChatMessage>,
        reset: Boolean,
    ): List<ApiChatMessage> {
        val byId = LinkedHashMap<String, ApiChatMessage>()
        if (!reset) current.forEach { byId[it.id] = it }
        incoming.forEach { byId[it.id] = it }
        return byId.values.sortedBy { it.seq }
    }
}
