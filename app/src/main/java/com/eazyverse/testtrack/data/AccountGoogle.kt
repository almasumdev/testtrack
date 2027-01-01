package com.eazyverse.testtrack.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.eazyverse.testtrack.Config
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.domain.tr
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Google side of changing the Google account: the chooser, and a fresh sign-in that proves the
 * chosen account is the person's own.
 *
 * The proof is made on a second Firebase app, so a change stopped half way never leaves the phone
 * signed in to the wrong account. That app is signed out as soon as the token is read.
 */
object AccountGoogle {
    private const val APP = "account_change"
    private const val PREFS = "testtrack.account_google"
    private const val SIGNED_IN = "signed_in"

    private const val GOOGLE_LIMIT = 120_000L
    private const val FIREBASE_LIMIT = 20_000L

    /** Google's chooser, always shown in full. */
    suspend fun choose(activity: Activity): GoogleAccount =
        withTimeoutOrNull(GOOGLE_LIMIT) { GroupGate.signIn(activity) }
            ?: throw StalledException(tr(R.string.sys_signin_google_silent))

    /**
     * A sign-in token for [email] with nothing shown, or null where Google will not give one without
     * asking. Credential Manager cannot be told which account is meant, and shows its sheet on a phone
     * with several, so this is the older call that can.
     */
    @Suppress("DEPRECATION")
    suspend fun silent(
        context: Context,
        email: String,
    ): String? {
        val options =
            GoogleSignInOptions
                .Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(Config.WEB_CLIENT_ID)
                .requestEmail()
                .setAccountName(email)
                .build()
        val account = withTimeout(FIREBASE_LIMIT) { GoogleSignIn.getClient(context.applicationContext, options).silentSignIn().await() }
        return account.idToken?.takeIf { sameEmail(account.email, email) }
    }

    /** A Firebase ID token made just now for [googleIdToken]'s account. Held by the caller in memory only. */
    suspend fun proof(
        context: Context,
        googleIdToken: String,
    ): String {
        val auth = second(context)
        // Firebase keeps a signed-in user on disk, so a process ended here is swept at the next start.
        prefs(context).edit(commit = true) { putBoolean(SIGNED_IN, true) }
        val task = auth.signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null))
        try {
            return withTimeout(FIREBASE_LIMIT) {
                val user = checkNotNull(task.await().user)
                checkNotNull(user.getIdToken(false).await().token)
            }
        } finally {
            auth.signOut()
            if (task.isComplete) {
                prefs(context).edit { remove(SIGNED_IN) }
            } else {
                // Given up on: undone as well if it still lands.
                task.addOnCompleteListener { auth.signOut() }
            }
        }
    }

    /** Signs the second app out, if a process ended while it was signed in. */
    fun sweep(context: Context) {
        if (!prefs(context).getBoolean(SIGNED_IN, false)) return
        runCatching { second(context).signOut() }.onSuccess { prefs(context).edit { remove(SIGNED_IN) } }
    }

    /**
     * Moves the app's own Firebase sign-in to the account the change ended on. If that fails it is
     * signed out instead: left on the other account, the next silent sign-in would be refused.
     */
    suspend fun signInApp(googleIdToken: String) {
        try {
            AuthRepo.firebaseSession(googleIdToken)
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            Log.w("AccountGoogle", "The app sign-in did not move", e)
            FirebaseAuth.getInstance().signOut()
        }
    }

    private fun second(context: Context): FirebaseAuth {
        val app =
            FirebaseApp.getApps(context).firstOrNull { it.name == APP }
                ?: FirebaseApp.initializeApp(context.applicationContext, FirebaseApp.getInstance().options, APP)
        return FirebaseAuth.getInstance(app)
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
