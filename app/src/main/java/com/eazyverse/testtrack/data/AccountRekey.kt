package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.domain.renamedAccounts
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.ProfileCache

/**
 * What the phone keeps under an email address, moved along when the address of an account changes.
 *
 * Each account's last address is kept by its server id, apart from [Session], so it outlives a
 * sign-out. The same id with another address is the same member after a change of Google account,
 * whether it was made here, on another phone, undone or done by the team.
 */
object AccountRekey {
    private const val PREFS = "testtrack.accounts"
    private const val EMAIL = "email:"
    private const val WAS = "was:"

    /**
     * The account [userId] is [email] now. Moves everything kept under its earlier address and
     * returns that address, or null when nothing changed.
     */
    fun seen(
        context: Context,
        userId: String,
        email: String,
    ): String? {
        val prefs = prefs(context)
        val before = prefs.getString(EMAIL + userId, null)
        if (before == email) return null
        prefs.edit { putString(EMAIL + userId, email) }
        if (before == null || sameEmail(before, email)) return null
        val former = renamedAccounts(former(context), before, email)
        prefs.edit {
            prefs.all.keys
                .filter { it.startsWith(WAS) }
                .forEach(::remove)
            former.forEach { (old, now) -> putString(WAS + old, now) }
        }
        VisitPictures.rekey(context, before, email)
        GroupMoveStore(context).rekey(before, email)
        TopCardStore(context).rekey(before, email)
        FeedbackWatch.rekey(context, before, email)
        ProfileCache.rekey(before, email)
        return before
    }

    /** What the account that was [email] is called now: for work queued under an old address. */
    fun nowCalled(
        context: Context,
        email: String,
    ): String = prefs(context).getString(WAS + email, null) ?: email

    private fun former(context: Context): Map<String, String> =
        prefs(context)
            .all
            .mapNotNull { (key, value) -> if (key.startsWith(WAS) && value is String) key.removePrefix(WAS) to value else null }
            .toMap()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
