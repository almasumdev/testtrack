package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import com.eazyverse.testtrack.data.AccountGoogle
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.AuthRepo
import com.eazyverse.testtrack.data.Connectivity
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.sizedGooglePhoto
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.AccountChangeIn
import com.eazyverse.testtrack.net.AccountCheck
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountProofsIn
import com.eazyverse.testtrack.net.AccountTokens
import com.eazyverse.testtrack.net.AccountUndoIn
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Tokens
import com.eazyverse.testtrack.net.accountChange
import com.eazyverse.testtrack.net.accountCheck
import com.eazyverse.testtrack.net.accountUndo
import com.eazyverse.testtrack.net.meSoon
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

/** Whose session this phone holds, as our server says. */
internal class WhoAmI(
    val id: String,
    val email: String,
)

/** What changing a Google account, and changing it back, need from our server, Google and the phone. */
internal interface AccountPort {
    /** The signed-in account's id on our server. Outlives tokens that were refused. */
    val userId: String?

    /** Our own session is here. */
    val signedIn: Boolean

    /** The address the app shows as signed in. */
    val email: String?

    /** The address Google's sign-in in the app is on. */
    val googleEmail: String?

    val patience: Patience get() = Patience()

    fun load(context: Context)

    fun online(context: Context): Boolean

    /** The signed-in account as a row shows it. */
    fun face(): AccountFace?

    // ---- our server
    suspend fun me(): WhoAmI

    suspend fun profile(): ApiProfile

    suspend fun check(body: AccountProofsIn): AccountCheck

    suspend fun change(
        body: AccountChangeIn,
        limitMs: Long,
    ): AccountTokens

    suspend fun undo(
        body: AccountUndoIn,
        limitMs: Long,
    ): AccountTokens

    // ---- our session: see [ApiAuth]
    suspend fun ensure(context: Context): Boolean

    suspend fun alive(): Boolean?

    suspend fun authenticate(context: Context)

    suspend fun <T> changing(block: suspend () -> T): T

    fun release()

    fun remember(tokens: AccountTokens)

    // ---- Google
    suspend fun choose(activity: Activity): GoogleAccount

    suspend fun proof(
        context: Context,
        googleIdToken: String,
    ): String

    suspend fun silent(
        context: Context,
        email: String,
    ): String?

    /** Moves the app's own sign-in; signed out of Google where that fails. */
    suspend fun signInApp(googleIdToken: String)

    fun signOutGoogle()

    /** Google's sign-in goes again where our own session never followed. */
    fun undoHalfSignIn()

    fun sweep(context: Context)

    // ---- the phone
    fun phone(context: Context): String

    suspend fun pushToken(): String

    fun tellPush(context: Context)

    /** The address changed: what the app shows and what is kept here follow. */
    fun moveTo(
        context: Context,
        email: String,
    )

    fun signOut()
}

/** The real thing. */
internal object LiveAccount : AccountPort {
    private const val ME_LIMIT = 10_000L

    override val userId: String? get() = ApiSession.userId
    override val signedIn: Boolean get() = ApiSession.signedIn
    override val email: String? get() = Session.email
    override val googleEmail: String? get() = FirebaseAuth.getInstance().currentUser?.email

    override fun load(context: Context) = ApiSession.load(context)

    override fun online(context: Context): Boolean = Connectivity.isOnline(context)

    override fun face(): AccountFace? {
        val email = Session.email ?: return null
        val user = FirebaseAuth.getInstance().currentUser?.takeIf { sameEmail(it.email, email) }
        return AccountFace(email, user?.displayName.orEmpty(), sizedGooglePhoto(user?.photoUrl?.toString()))
    }

    override suspend fun me(): WhoAmI = Api.meSoon(ME_LIMIT).let { WhoAmI(it.id, it.email) }

    override suspend fun profile(): ApiProfile = Api.profile()

    override suspend fun check(body: AccountProofsIn): AccountCheck = Api.accountCheck(body)

    override suspend fun change(
        body: AccountChangeIn,
        limitMs: Long,
    ): AccountTokens = Api.accountChange(body, limitMs)

    override suspend fun undo(
        body: AccountUndoIn,
        limitMs: Long,
    ): AccountTokens = Api.accountUndo(body, limitMs)

    override suspend fun ensure(context: Context): Boolean = ApiAuth.ensure(context)

    override suspend fun alive(): Boolean? = ApiAuth.alive()

    override suspend fun authenticate(context: Context) = ApiAuth.authenticate(context)

    override suspend fun <T> changing(block: suspend () -> T): T = ApiAuth.changing(block)

    override fun release() = ApiAuth.release()

    override fun remember(tokens: AccountTokens) {
        ApiSession.remember(Tokens(tokens.accessToken, tokens.refreshToken, tokens.expiresIn))
    }

    override suspend fun choose(activity: Activity): GoogleAccount = AccountGoogle.choose(activity)

    override suspend fun proof(
        context: Context,
        googleIdToken: String,
    ): String = AccountGoogle.proof(context, googleIdToken)

    override suspend fun silent(
        context: Context,
        email: String,
    ): String? = AccountGoogle.silent(context, email)

    override suspend fun signInApp(googleIdToken: String) = AccountGoogle.signInApp(googleIdToken)

    override fun signOutGoogle() = FirebaseAuth.getInstance().signOut()

    override fun undoHalfSignIn() = AuthRepo.undoHalfSignIn()

    override fun sweep(context: Context) = AccountGoogle.sweep(context)

    override fun phone(context: Context): String = Device.fingerprint(context).orEmpty()

    override suspend fun pushToken(): String = PushRepo.token()

    override fun tellPush(context: Context) {
        AppScope.main.launch { PushRepo.toServer(context) }
    }

    override fun moveTo(
        context: Context,
        email: String,
    ) {
        // The old address's yes says nothing about the new one; it is asked again quietly.
        Session.forgetMembership()
        Session.updateEmail(email)
        AccountSwitch.seen(context)
    }

    override fun signOut() = AccountMoved.signOut()
}
