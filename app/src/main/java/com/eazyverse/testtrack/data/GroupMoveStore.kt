package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.domain.MoveMemory
import com.eazyverse.testtrack.domain.MoveMoment
import com.eazyverse.testtrack.domain.MoveStep

/**
 * What the move to the new testers group remembers, per account and target group. Kept apart from
 * [Session], so signing out and back in does not bring a stopped dialog back.
 */
class GroupMoveStore(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences("testtrack.groupmove", Context.MODE_PRIVATE)

    fun read(
        account: String,
        group: String,
    ): MoveMemory {
        val key = "$account|$group|"
        return MoveMemory(
            seen = prefs.getBoolean(key + SEEN, false),
            finishedShown = prefs.getBoolean(key + FINISHED, false),
            stopped =
                prefs
                    .getStringSet(key + STOPPED, null)
                    .orEmpty()
                    .mapNotNull { name -> MoveStep.entries.firstOrNull { it.name == name } }
                    .toSet(),
            stoppedAt = prefs.getString(key + STOPPED_AT, null)?.let { name -> MoveMoment.entries.firstOrNull { it.name == name } },
            apps = prefs.getStringSet(key + APPS, null).orEmpty().toSet(),
        )
    }

    fun write(
        account: String,
        group: String,
        memory: MoveMemory,
    ) {
        val key = "$account|$group|"
        prefs.edit {
            putBoolean(key + SEEN, memory.seen)
            putBoolean(key + FINISHED, memory.finishedShown)
            putStringSet(key + STOPPED, memory.stopped.map { it.name }.toSet())
            putString(key + STOPPED_AT, memory.stoppedAt?.name)
            putStringSet(key + APPS, HashSet(memory.apps))
        }
    }

    /** What was remembered for the address [from] is now remembered for [to]. See [AccountRekey]. */
    fun rekey(
        from: String,
        to: String,
    ) {
        val old = "$from|"
        val kept = prefs.all.filterKeys { it.startsWith(old) }
        prefs.edit {
            kept.forEach { (key, value) ->
                val moved = "$to|" + key.removePrefix(old)
                when (value) {
                    is Boolean -> putBoolean(moved, value)
                    is String -> putString(moved, value)
                    is Set<*> -> putStringSet(moved, value.filterIsInstance<String>().toSet())
                }
                remove(key)
            }
        }
    }

    private companion object {
        const val SEEN = "seen"
        const val FINISHED = "finished_shown"
        const val STOPPED = "stopped"
        const val STOPPED_AT = "stopped_at"
        const val APPS = "apps"
    }
}
