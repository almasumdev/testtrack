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
    private const val TOLD = "pending_told"
    private const val ARRIVING = "arriving"

    data class Pending(
        val userId: String,
        val from: String,
        val to: String,
        /** The member was told that it was not changed. Kept once more, for one that is made after all. */
        val told: Boolean = false,
    )

    /** Written before the change is sent, so a process ended meanwhile can find out how it went. */
    fun begin(
        context: Context,
        pending: Pending,
    ) = prefs(context).edit(commit = true) {
        putString(USER, pending.userId)
        putString(FROM, pending.from)
        putString(TO, pending.to)
        putBoolean(TOLD, pending.told)
        remove(ARRIVING)
    }

    /** See [Pending.told]. */
    fun told(context: Context) = prefs(context).edit { putBoolean(TOLD, true) }

    /**
     * This phone is being put on [to], which the server already did: written first, so a process ended
     * between the new session and the new address does not keep the old address for good.
     */
    fun arriving(
        context: Context,
        to: String,
    ) = prefs(context).edit(commit = true) { putString(ARRIVING, to) }

    /** The address a process that ended was being put on. */
    fun arriving(context: Context): String? = prefs(context).getString(ARRIVING, null)

    fun arrived(context: Context) = prefs(context).edit { remove(ARRIVING) }

    fun pending(context: Context): Pending? {
        val prefs = prefs(context)
        return Pending(
            prefs.getString(USER, null) ?: return null,
            prefs.getString(FROM, null) ?: return null,
            prefs.getString(TO, null) ?: return null,
            prefs.getBoolean(TOLD, false),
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
            remove(TOLD)
        }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
