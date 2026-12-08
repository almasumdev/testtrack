package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerClient.InstallReferrerResponse
import com.android.installreferrer.api.InstallReferrerStateListener
import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.domain.INVITE_PARAM
import com.eazyverse.testtrack.domain.inviteCodeFrom
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The invite code a friend's link left on this phone, read once from Play and sent once at sign-in.
 *
 * Play keeps the referrer of an install for about 90 days, and a guest may sign in much later, so
 * [warm] reads it at launch and keeps it here. [pending] hands it to the sign-in and goes quiet
 * once [markSent] has run. Nothing in here may throw into sign-in or hold it up for more than a few
 * seconds: no code, no Play Store, or a slow Play service all simply mean "no invite" for now, and
 * only a real answer from Play lets the sign-in spend it.
 */
object InstallInvite {
    private const val PREFS = "install_invite"
    private const val READ = "read"
    private const val CODE = "code"
    private const val SENT = "sent"
    private const val WAIT_MS = 3_000L
    private const val ATTEMPTS = 2
    private const val RETRY_MS = 250L

    /** One read at a time: launch and sign-in can both ask. */
    private val reading = Mutex()

    /** What asking Play came to. */
    internal sealed interface Reading {
        /** Play answered; [code] is null for an organic install. */
        data class Done(
            val code: String?,
        ) : Reading

        /** Play could not answer now; ask again on a later launch. */
        data object Retry : Reading
    }

    /**
     * What a sign-in learns about the invite. [known] is false when Play could not answer in time,
     * and then the sign-in must not mark the invite as sent: nobody knows yet whether there was one.
     */
    data class Pending(
        val code: String?,
        val known: Boolean,
    )

    /**
     * The code to send with the next sign-in, or null code when there is none or it was already sent.
     * The whole call, waiting for a read already under way included, is held to [WAIT_MS].
     */
    suspend fun pending(context: Context): Pending =
        try {
            withTimeoutOrNull(WAIT_MS) {
                reading.withLock {
                    val prefs = prefs(context)
                    if (prefs.getBoolean(SENT, false)) return@withLock Pending(null, true)
                    repeat(ATTEMPTS) { attempt ->
                        if (prefs.getBoolean(READ, false)) return@repeat
                        when (val result = query(context)) {
                            is Reading.Done -> prefs.edit { putBoolean(READ, true).putString(CODE, result.code) }
                            Reading.Retry -> if (attempt < ATTEMPTS - 1) delay(RETRY_MS)
                        }
                    }
                    val known = prefs.getBoolean(READ, false)
                    Pending(prefs.getString(CODE, null).takeIf { known }, known)
                }
            } ?: Pending(null, false)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            Pending(null, false)
        }

    /** Read the referrer in the background at launch, so a late sign-in still finds it. */
    fun warm(context: Context) {
        val app = context.applicationContext
        if (prefs(app).getBoolean(READ, false)) return
        AppScope.main.launch { pending(app) }
    }

    /** The code went to the server; it is spent whether or not the server linked it. */
    fun markSent(context: Context) {
        prefs(context).edit { putBoolean(SENT, true) }
    }

    /** Debug builds only: pretend this phone was installed from [code]'s link, for the emulator. */
    fun debugSet(
        context: Context,
        code: String,
    ) {
        if (!BuildConfig.DEBUG) return
        val valid = inviteCodeFrom("$INVITE_PARAM=$code") ?: return
        prefs(context).edit { putBoolean(READ, true).putString(CODE, valid).putBoolean(SENT, false) }
    }

    /** How a Play answer is stored: kept for good, or tried again later. */
    internal fun readingFor(
        responseCode: Int,
        referrer: () -> String?,
    ): Reading =
        when (responseCode) {
            InstallReferrerResponse.OK ->
                try {
                    Reading.Done(inviteCodeFrom(referrer()))
                } catch (_: Exception) {
                    Reading.Retry
                }
            InstallReferrerResponse.FEATURE_NOT_SUPPORTED,
            InstallReferrerResponse.DEVELOPER_ERROR,
            -> Reading.Done(null)
            else -> Reading.Retry
        }

    private suspend fun query(context: Context): Reading =
        suspendCancellableCoroutine { cont ->
            val client =
                try {
                    InstallReferrerClient.newBuilder(context.applicationContext).build()
                } catch (_: Exception) {
                    cont.resume(Reading.Retry)
                    return@suspendCancellableCoroutine
                }

            fun finish(result: Reading) {
                runCatching { client.endConnection() }
                if (cont.isActive) cont.resume(result)
            }
            cont.invokeOnCancellation { runCatching { client.endConnection() } }
            try {
                client.startConnection(
                    object : InstallReferrerStateListener {
                        override fun onInstallReferrerSetupFinished(responseCode: Int) {
                            finish(readingFor(responseCode) { client.installReferrer.installReferrer })
                        }

                        override fun onInstallReferrerServiceDisconnected() = finish(Reading.Retry)
                    },
                )
            } catch (_: Exception) {
                finish(Reading.Retry)
            }
        }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
