package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.domain.sameEmail

/**
 * That a change of Google account was on its way, which must outlive the process. Addresses only,
 * never a token.
 */
object AccountChangeStore {
    private const val PREFS = "testtrack.account_change"
    private const val USER = "pending_user"
    private const val FROM = "pending_from"
    private const val TO = "pending_to"

    data class Pending(
        val userId: String,
        val from: String,
        val to: String,
    )

    /** Written before the change is sent, so a process ended meanwhile can find out how it went. */
    fun begin(
        context: Context,
        pending: Pending,
    ) = prefs(context).edit(commit = true) {
        putString(USER, pending.userId)
        putString(FROM, pending.from)
        putString(TO, pending.to)
    }

    fun pending(context: Context): Pending? {
        val prefs = prefs(context)
        return Pending(
            prefs.getString(USER, null) ?: return null,
            prefs.getString(FROM, null) ?: return null,
            prefs.getString(TO, null) ?: return null,
        )
    }

    /**
     * The new address of the pending change when it was made away from [email], whose sign-in was just
     * refused as changed: that is the answer, so nothing is pending after.
     */
    fun answered(
        context: Context,
        email: String?,
    ): String? {
        val pending = pending(context)?.takeIf { sameEmail(it.from, email) } ?: return null
        end(context)
        return pending.to
    }

    /** How the change ended is known. */
    fun end(context: Context) =
        prefs(context).edit {
            remove(USER)
            remove(FROM)
            remove(TO)
        }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
