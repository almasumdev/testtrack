package com.eazyverse.testtrack.net

import android.content.Context
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.InstallInvite
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.StarterNotice
import com.eazyverse.testtrack.domain.sameEmail
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * The bridge between the sign-in the app already has and a session of our own.
 *
 * Google stays because the testers-group check needs it. What changes is that the
 * API trusts its own token afterwards, so no ordinary request depends on Firebase being reachable
 * and leaving Firebase later is this one file.
 */
object ApiAuth {
    private val exchange = Mutex()

    /**
     * Make sure there is a usable session, exchanging a Firebase token for one if not.
     *
     * Called wherever the app is about to talk to the API and might not have a session yet:
     * launch, and after a sign-in. Cheap when there already is one, which is nearly always.
     *
     * False is no longer a reason not to make the call. The crew list, the feed and the board
     * answer without a token, and a stranger reading them is the whole point rather than a
     * failure: the one question somebody arriving has is whether real people are in here, and
     * the answer used to sit behind the screen asking them to sign in.
     *
     * So the answer is only worth checking on the screens that show one person's own things,
     * and there it means "sign in", never "you are offline". [Api] sends no Authorization header
     * when there is no token, which is exactly what the server reads as a stranger.
     */
    suspend fun ensure(context: Context): Boolean =
        exchange.withLock {
            ApiSession.load(context)
            if (ApiSession.signedIn) {
                true
            } else if (FirebaseAuth.getInstance().currentUser == null) {
                false
            } else {
                try {
                    exchangeOrThrow(context)
                    true
                } catch (e: ApiError) {
                    // Changed to another Google account: signed out, not a failure. See [AccountMoved].
                    if (e.code != AccountMoved.CODE) throw e
                    false
                }
            }
        }

    /**
     * [ensure] for a screen that reads something public first: a session that could not be made
     * (no connection, a refused exchange) is just "no session" here, so the public read still goes
     * and only the personal parts fail. A cancelled caller stays cancelled.
     */
    suspend fun ensureIfPossible(context: Context): Boolean =
        try {
            ensure(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    /** Interactive login must finish this exchange before announcing success. */
    suspend fun authenticate(context: Context) =
        exchange.withLock {
            ApiSession.load(context)
            exchangeOrThrow(context)
        }

    /**
     * Runs a change of Google account: no sign-in is exchanged while [block] does, and no refresh is
     * tried from here until [release], which the caller does once it knows how the change ended.
     */
    suspend fun <T> changing(block: suspend () -> T): T =
        exchange.withLock {
            withContext(Dispatchers.IO) {
                // A token with its whole life ahead, so /me can still be asked while refresh is held.
                ApiRefresh.ensureFresh(System.currentTimeMillis() + FRESH_FOR_MS)
                ApiRefresh.hold()
            }
            block()
        }

    fun release() = ApiRefresh.release()

    /**
     * Whether the server still takes this session's pair, by swapping it now: false when it was
     * ended there, null when the server could not be asked.
     */
    suspend fun alive(): Boolean? =
        withContext(Dispatchers.IO) {
            when (ApiRefresh.quietly(ApiSession.access)) {
                ApiRefresh.Swap.Ok -> true
                ApiRefresh.Swap.Dead -> false
                ApiRefresh.Swap.Transient -> null
            }
        }

    private const val FRESH_FOR_MS = 10 * 60 * 1000L

    private suspend fun exchangeOrThrow(context: Context) {
        val generation = ApiSession.generation
        val user =
            FirebaseAuth.getInstance().currentUser
                ?: error("Sign-in could not be completed. Please try again.")
        val idToken =
            user.getIdToken(false).await().token
                ?: error("Sign-in could not be completed. Please try again.")
        if (generation != ApiSession.generation || FirebaseAuth.getInstance().currentUser?.uid != user.uid) {
            throw CancellationException("Account changed during sign-in")
        }
        // Never waits long and never throws: no code simply means no invite.
        val invite = InstallInvite.pending(context)
        val tokens =
            try {
                Api.signIn(idToken, Device.fingerprint(context).orEmpty(), invite.code.orEmpty(), generation)
            } catch (e: ApiError) {
                // Not when another account signed in meanwhile: this phone is not on the refused one any more.
                if (e.code == AccountMoved.CODE && FirebaseAuth.getInstance().currentUser?.uid == user.uid) {
                    AccountMoved.heard(
                        AccountMoved.Notice(
                            email = user.email.orEmpty(),
                            name = user.displayName.orEmpty(),
                            photo = user.photoUrl?.toString(),
                            details = e.details,
                            proof = idToken,
                            // Before it is cleared, and only when it is this account's: another may have just been picked.
                            userId = ApiSession.userId?.takeIf { sameEmail(Session.emailOn(context), user.email) },
                            changedTo = AccountChangeStore.answered(context, user.email),
                        ),
                    )
                }
                throw e
            }
        // Spent for any account once Play really answered: the server only links a brand-new one, so
        // a second try cannot help. An unanswered read stays open for the next launch.
        if (invite.known) InstallInvite.markSent(context)
        StarterNotice.heard(context, user.uid, tokens.starter)
        StarterNotice.heardInvite(context, user.uid, tokens.invite, tokens.inviteTix)
    }

    fun signOut() = Api.signOut()
}
