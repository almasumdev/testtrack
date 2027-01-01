package com.eazyverse.testtrack.net

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Base64

/**
 * The token pair, kept across launches.
 *
 * Plain preferences rather than the encrypted variant. What is stored is a bearer token that
 * expires in fifteen minutes and a refresh token the server can revoke, in a file only this app
 * can read; wrapping that in a keystore-backed cipher buys very little and costs a dependency that
 * has been deprecated once already. What actually protects a session is that it can be revoked,
 * which is why sessions are a table on the server.
 *
 * The preferences handle is held after [load] so that a token refresh, which happens on a
 * background thread in the middle of somebody else's request, does not need a Context passed down
 * to it through every call.
 */
object ApiSession {
    private const val FILE = "testtrack.api"
    private const val ACCESS = "access"
    private const val REFRESH = "refresh"
    private const val EXPIRES_AT = "expires_at"
    private const val HEADER = "header"
    private const val REVOCATIONS = "pending_revocations"
    private const val USER = "user_id"
    private var app: Context? = null
    private var header: HeaderSnapshot? = null

    @Volatile private var prefs: SharedPreferences? = null

    @Volatile private var cachedAccess: String? = null

    @Volatile private var cachedRefresh: String? = null

    private val who = MutableStateFlow<String?>(null)

    /** [userId], for whoever has to know when it becomes another account's. */
    val account = who.asStateFlow()

    /** When the access token lapses, on this phone's clock in epoch milliseconds. Null when not known. */
    @Volatile private var cachedExpiresAt: Long? = null

    private val ready = MutableStateFlow(false)
    val signedInState = ready.asStateFlow()

    @Volatile var generation: Long = 0
        private set

    @Synchronized
    fun load(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        app = context.applicationContext
        ApiCache.load(context)
        cachedAccess = store.getString(ACCESS, null)
        cachedRefresh = store.getString(REFRESH, null)
        // A session kept by an older build has the id only inside its tokens: the access one, lapsed or
        // not, says it, while the server's refresh one is opaque.
        who.value = store.getString(USER, null)
            ?: listOfNotNull(cachedAccess, cachedRefresh)
                .firstNotNullOfOrNull(::tokenSubject)
                ?.also { id -> store.edit { putString(USER, id) } }
        cachedExpiresAt = store.getLong(EXPIRES_AT, 0L).takeIf { it > 0 && cachedAccess != null }
        header = store.getString(HEADER, null)?.let { runCatching { Json.decodeFromString<HeaderSnapshot>(it) }.getOrNull() }
        ready.value = cachedAccess != null
        if (pendingRevocations().isNotEmpty()) SessionLogout.enqueue(context)
    }

    /**
     * Keep a freshly minted pair. Safe to call from anywhere once [load] has run. With [replacing], only
     * while that is still the refresh token here: a pair that came meanwhile is newer than this one.
     *
     * A pair of another account than the last one ends that one's stay as [clear] does: what it asked for
     * and was told is not this one's. It happens without a sign-out where the team gave this Google
     * account to another TestTrack account.
     */
    @Synchronized
    fun remember(
        tokens: Tokens,
        expectedGeneration: Long = generation,
        nowMs: Long = System.currentTimeMillis(),
        replacing: String? = null,
    ): Boolean {
        if (expectedGeneration != generation || (replacing != null && replacing != cachedRefresh)) return false
        val user = tokenSubject(tokens.accessToken)
        if (user != null && who.value.let { it != null && it != user }) {
            // First, so an answer still on its way to the cache is not written after it is emptied.
            generation++
            header = null
            prefs?.edit { remove(HEADER) }
            ApiCache.clear()
        }
        val expiresAt = if (tokens.expiresIn > 0) nowMs + tokens.expiresIn * 1000L else null
        cachedAccess = tokens.accessToken
        cachedRefresh = tokens.refreshToken
        cachedExpiresAt = expiresAt
        who.value = user
        prefs?.edit {
            putString(ACCESS, tokens.accessToken)
            putString(REFRESH, tokens.refreshToken)
            if (expiresAt != null) putLong(EXPIRES_AT, expiresAt) else remove(EXPIRES_AT)
            if (user != null) putString(USER, user) else remove(USER)
        }
        ready.value = true
        return true
    }

    @Synchronized
    fun cachedHeader(account: String?): HeaderSnapshot? = header?.takeIf { signedIn && it.account == account }

    @Synchronized
    fun rememberHeader(
        snapshot: HeaderSnapshot,
        expectedGeneration: Long,
    ): Boolean {
        if (expectedGeneration != generation || !signedIn) return false
        header = snapshot
        prefs?.edit { putString(HEADER, Json.encodeToString(snapshot)) }
        return true
    }

    @Synchronized
    fun clear() {
        generation++
        cachedAccess = null
        cachedRefresh = null
        cachedExpiresAt = null
        who.value = null
        header = null
        prefs?.edit {
            remove(ACCESS)
            remove(REFRESH)
            remove(EXPIRES_AT)
            remove(USER)
            remove(HEADER)
        }
        ApiCache.clear()
        ready.value = false
    }

    /**
     * The server refused the refresh token: the pair is dead, though the account is not. Only the
     * pair goes, so the next [ApiAuth.ensure] trades the Google sign-in for a new one; the
     * account's cache and header stay, being the same person's. [refused] is the refresh token the
     * server refused, where one was sent: a pair that came meanwhile is not dropped with it.
     */
    @Synchronized
    fun dropTokens(
        expectedGeneration: Long,
        refused: String? = null,
    ) {
        if (expectedGeneration != generation || (refused != null && refused != cachedRefresh)) return
        cachedAccess = null
        cachedRefresh = null
        cachedExpiresAt = null
        prefs?.edit {
            remove(ACCESS)
            remove(REFRESH)
            remove(EXPIRES_AT)
        }
        ready.value = false
    }

    val access: String? get() = cachedAccess
    val refresh: String? get() = cachedRefresh

    /**
     * The signed-in account's id on our server, the `id` of `/me`. Outlives a dropped token pair,
     * being the same person's, and goes at sign-out.
     */
    val userId: String? get() = who.value

    /** When [access] lapses, epoch milliseconds on this phone; null when unknown (an older install). */
    val expiresAt: Long? get() = cachedExpiresAt
    val signedIn: Boolean get() = cachedAccess != null

    @Synchronized
    fun queueRevocation() {
        val token = cachedRefresh ?: return
        val pending = pendingRevocations() + token
        prefs?.edit(commit = true) { putStringSet(REVOCATIONS, pending) }
        app?.let(SessionLogout::enqueue)
    }

    @Synchronized
    fun pendingRevocations(): Set<String> = prefs?.getStringSet(REVOCATIONS, emptySet())?.toSet().orEmpty()

    @Synchronized
    fun revoked(token: String) {
        prefs?.edit(commit = true) { putStringSet(REVOCATIONS, pendingRevocations() - token) }
    }
}

/** Who one of our tokens is for, its `sub` claim, or null where it cannot be read. Not verified: that is the server's. */
internal fun tokenSubject(token: String): String? =
    runCatching {
        val claims = String(Base64.getUrlDecoder().decode(token.split('.')[1]), Charsets.UTF_8)
        ((Json.parseToJsonElement(claims) as JsonObject)["sub"] as JsonPrimitive).contentOrNull
    }.getOrNull()

/** Display-only cache. Posting and spending still use server-authoritative balances. */
@Serializable
data class HeaderSnapshot(
    val account: String,
    val level: Int,
    val intoLevel: Int,
    val forNext: Int,
    val tix: Int,
)
