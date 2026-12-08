package com.eazyverse.testtrack.net

import android.content.Context
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.InstallInvite
import com.eazyverse.testtrack.data.StarterNotice
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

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
                exchangeOrThrow(context)
                true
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
        val tokens = Api.signIn(idToken, Device.fingerprint(context).orEmpty(), invite.code.orEmpty(), generation)
        // Spent for any account once Play really answered: the server only links a brand-new one, so
        // a second try cannot help. An unanswered read stays open for the next launch.
        if (invite.known) InstallInvite.markSent(context)
        StarterNotice.heard(context, user.uid, tokens.starter)
        StarterNotice.heardInvite(context, user.uid, tokens.invite, tokens.inviteTix)
    }

    fun signOut() = Api.signOut()
}
