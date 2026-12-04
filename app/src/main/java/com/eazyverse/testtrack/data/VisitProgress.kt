package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * How far each app got tonight, kept on the phone.
 *
 * A round that is stopped, or an app that is opened again, used to start its clock from zero.
 * Here the first open of the night, the time already on the clock and whether the visit was
 * already recorded are kept per app, so a second go carries on instead of starting over. Entries
 * belong to one local date and are dropped once it changes.
 */
object VisitProgress {
    private const val PREFS = "testtrack.visit_progress"
    private const val ENTRIES = "entries"

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Entry.serializer())

    @Serializable
    data class Entry(
        /** From [keyOf]: one app's visit for one night. */
        val key: String,
        /** The local date it belongs to, as `yyyy-MM-dd`. */
        val date: String,
        /** When the app was first opened tonight, so usage is measured over every attempt. */
        val firstSince: Long,
        /** How long the app has been on the clock tonight. */
        val ranMs: Long = 0L,
        /** Whether the visit already went to the server, so a redo only queues its picture. */
        val recorded: Boolean = false,
    )

    /** A private test's open is kept on its ask, a crew's on the seat and the member's night. */
    fun keyOf(
        seatId: String,
        day: Int,
        privateTestId: String,
    ): String = if (privateTestId.isNotEmpty()) "p:$privateTestId" else "c:$seatId:$day"

    /** Tonight's entry for [key], or null when there is none or it is from another date. */
    fun get(
        context: Context,
        key: String,
        today: LocalDate = LocalDate.now(),
    ): Entry? = synchronized(this) { pruned(read(context), today).firstOrNull { it.key == key } }

    fun put(
        context: Context,
        entry: Entry,
    ) = synchronized(this) {
        val today = LocalDate.now()
        write(context, pruned(read(context), today).filter { it.key != entry.key } + entry)
    }

    fun clear(
        context: Context,
        key: String,
    ) = synchronized(this) {
        write(context, pruned(read(context), LocalDate.now()).filter { it.key != key })
    }

    /** What is left of [all] on [today]: only entries of that date. */
    internal fun pruned(
        all: List<Entry>,
        today: LocalDate,
    ): List<Entry> {
        val date = today.toString()
        return all.filter { it.date == date }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context): List<Entry> =
        prefs(context).getString(ENTRIES, null)?.let {
            runCatching { json.decodeFromString(serializer, it) }.getOrNull()
        } ?: emptyList()

    private fun write(
        context: Context,
        entries: List<Entry>,
    ) = prefs(context).edit {
        if (entries.isEmpty()) remove(ENTRIES) else putString(ENTRIES, json.encodeToString(serializer, entries))
    }
}
