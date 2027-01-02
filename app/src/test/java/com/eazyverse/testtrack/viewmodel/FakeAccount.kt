package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.net.AccountChangeIn
import com.eazyverse.testtrack.net.AccountCheck
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountProofsIn
import com.eazyverse.testtrack.net.AccountTokens
import com.eazyverse.testtrack.net.AccountUndoIn
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiProfile
import java.io.IOException

internal const val OLD = "old@x.com"
internal const val NEW = "new@x.com"

internal fun google(email: String) = GoogleAccount("google-$email", email, "Sam")

internal fun refused(
    status: Int,
    code: String,
    key: String = "",
    details: Map<String, String> = emptyMap(),
) = ApiError(status, code, "said: $code", key = key, details = details)

/** The process ended here. */
internal class Killed : Error()

/**
 * A server, a Google and a phone in one, signed in as [email] with [userId]. Each call takes the next
 * of its scripted answers and does what it says; [log] keeps the order of what touches the sign-in.
 */
internal class FakeAccount(
    override var email: String? = OLD,
    override var userId: String? = "u1",
) : AccountPort {
    val log = mutableListOf<String>()
    override var signedIn = email != null
    override var googleEmail: String? = email
    var online = true
    var held = false

    /** What Google's chooser gives, in turn. */
    val picks = ArrayDeque<GoogleAccount>()
    val changes = ArrayDeque<() -> AccountTokens>()
    val undos = ArrayDeque<() -> AccountTokens>()
    val undoBodies = mutableListOf<AccountUndoIn>()

    /** What /me says: who the session is, or how it fails. */
    var me: () -> WhoAmI = { WhoAmI(userId ?: "u1", email.orEmpty()) }

    /** What the page asks for as it opens. Not reached unless a test says so. */
    var profile: () -> ApiProfile = { lost() }

    /** Which TestTrack account each Google account signs in to, or how it is refused. */
    var signIn: (String?) -> String = { "u1" }
    var alive: Boolean? = true
    var check: () -> AccountCheck = { AccountCheck(testerGroups = listOf(TesterGroups.current)) }
    var silent: () -> String? = { null }
    var ensured: () -> Boolean = { signedIn }

    /** What else happens while Google's sign-in moves. */
    var meanwhile: () -> Unit = {}

    /** The step after which the process ends. */
    var diesAfter: String? = null

    private fun step(name: String) {
        if (diesAfter == name) throw Killed()
    }

    /** The time asking again goes by, moved on by its waits and by [slow] for each call. */
    var now = 0L
    var slow = 0L
    override val patience get() = Patience(clock = { now }, pause = { now += it })

    fun tokens(id: String = "u1") = AccountTokens("access-$id", "refresh")

    fun lost(): Nothing = throw IOException("no answer")

    override fun load(context: Context) = Unit

    override fun online(context: Context) = online

    override fun face(): AccountFace? = email?.let { AccountFace(it, "Sam") }

    override suspend fun me(): WhoAmI = me.invoke().also { log += "me" }

    override suspend fun profile(): ApiProfile = profile.invoke()

    override suspend fun check(body: AccountProofsIn): AccountCheck = check.invoke()

    override suspend fun change(
        body: AccountChangeIn,
        limitMs: Long,
    ): AccountTokens {
        log += "change"
        now += minOf(slow, limitMs)
        return changes.removeFirst()()
    }

    override suspend fun undo(
        body: AccountUndoIn,
        limitMs: Long,
    ): AccountTokens {
        log += "undo"
        undoBodies += body
        now += minOf(slow, limitMs)
        return undos.removeFirst()()
    }

    override suspend fun ensure(context: Context): Boolean = ensured()

    override suspend fun alive(): Boolean? = if (held) null else alive

    override suspend fun authenticate(context: Context) {
        check(!held) { "refresh is still held" }
        log += "authenticate"
        userId = signIn(googleEmail)
        signedIn = true
        step("authenticate")
    }

    override suspend fun <T> changing(block: suspend () -> T): T {
        held = true
        return block()
    }

    override fun release() {
        held = false
        step("release")
    }

    override fun remember(tokens: AccountTokens) {
        userId = tokens.accessToken.removePrefix("access-")
        signedIn = true
        step("remember")
    }

    override suspend fun choose(activity: Activity): GoogleAccount = picks.removeFirst().also { log += "choose" }

    override suspend fun proof(
        context: Context,
        googleIdToken: String,
    ) = "proof-$googleIdToken"

    override suspend fun silent(
        context: Context,
        email: String,
    ): String? {
        log += "silent $email"
        return silent.invoke()
    }

    override suspend fun signInApp(googleIdToken: String) {
        googleEmail = googleIdToken.removePrefix("google-")
        log += "google $googleEmail"
        meanwhile()
        step("signInApp")
    }

    override fun signOutGoogle() {
        googleEmail = null
        log += "google out"
    }

    override fun undoHalfSignIn() {
        if (!signedIn) signOutGoogle()
    }

    override fun sweep(context: Context) = Unit

    override fun phone(context: Context) = "phone"

    override suspend fun pushToken() = "push"

    override fun tellPush(context: Context) = step("tellPush")

    override fun moveTo(
        context: Context,
        email: String,
    ) {
        this.email = email
        step("moveTo")
    }

    override fun signOut() {
        email = null
        userId = null
        signedIn = false
        googleEmail = null
        log += "signed out"
    }
}

/** A sign-in with [email] refused because its account was changed, undoable until [until]. */
internal fun movedNotice(
    email: String,
    until: String? = "2027-01-15T12:00:00Z",
    userId: String? = "u1",
    changedTo: String? = null,
    undone: Boolean = false,
) = AccountMoved.Notice(
    email = email,
    name = "Sam",
    photo = null,
    details =
        buildMap {
            put("email", "ne***@x.com")
            until?.let { put("undo_until", it) }
            if (undone) put("undone", "true")
        },
    proof = "refused-token",
    userId = userId,
    changedTo = changedTo,
)
