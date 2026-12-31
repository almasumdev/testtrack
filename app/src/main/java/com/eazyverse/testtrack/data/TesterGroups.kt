package com.eazyverse.testtrack.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiTesterGroups
import com.eazyverse.testtrack.net.groupCheck
import com.eazyverse.testtrack.net.testerGroups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.net.URI

/**
 * The testers groups and their addresses. None is compiled in: the server names them, so moving to
 * another group needs no app update.
 *
 * The last good answer of `GET /tester-groups` is kept on the phone, apart from [Session], since an
 * address is not about whoever is signed in. A server without that list has only [FIRST_GROUP], and
 * only its group check names the address, so that is kept too.
 */
object TesterGroups {
    private const val FILE = "testtrack.groups"
    private const val LIST = "list"
    private const val HEARD = "email_"

    /** An answer this young is not asked for again. */
    private const val FRESH_MS = 60_000L

    @Volatile private var prefs: SharedPreferences? = null

    private val lock = Mutex()
    private var listed by mutableStateOf<ApiTesterGroups?>(null)

    /** Addresses a group check or a refusal named, by key. */
    private var heard by mutableStateOf(emptyMap<String, String>())

    private var askedAt: Long? = null

    /** A [refresh] is waiting for its answer. */
    var asking by mutableStateOf(false)
        private set

    fun init(context: Context) {
        val store = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = store
        listed =
            store
                .getString(LIST, null)
                ?.let { runCatching { Json.decodeFromString<ApiTesterGroups>(it) }.getOrNull() }
                ?.let(::trustedGroups)
        heard =
            store.all.entries
                .mapNotNull { (key, value) ->
                    if (key.startsWith(HEARD) && value is String) key.removePrefix(HEARD) to value else null
                }.toMap()
    }

    /** The group new apps are checked against and new people are asked to join. */
    val current: String get() = listed?.current ?: FIRST_GROUP

    /** The server listed its groups and [group], a closed app's, is not the current one. */
    fun isBehind(group: String): Boolean = listed?.let { group != it.current } == true

    /** Every group that is not retired. */
    val inUse: List<String> get() = listed?.groups?.map { it.key } ?: listOf(FIRST_GROUP)

    /** The address of [group], or empty while the server has not named it. */
    fun emailOf(group: String): String = listed?.groups?.firstOrNull { it.key == group }?.email ?: heard[group].orEmpty()

    /** The group's page, or empty with no address. */
    fun urlOf(group: String): String = groupPage(emailOf(group))

    /** The address a check or a refusal gave for [group]. Anything but a Google Group's is dropped. */
    fun learn(
        group: String,
        address: String,
    ) {
        if (groupName(address) == null) return
        heard = heard + (group to address)
        prefs?.edit()?.putString(HEARD + group, address)?.apply()
    }

    /**
     * Ask the server for the groups: at launch and before an address is shown. No answer, or one
     * that does not hold up, leaves the last good one. [force] asks however young that one is.
     * Does nothing before [init].
     */
    suspend fun refresh(force: Boolean = false) {
        if (prefs == null) return
        lock.withLock {
            val at = askedAt
            if (!force && at != null && SystemClock.elapsedRealtime() - at < FRESH_MS) return
            asking = true
            try {
                val answered =
                    try {
                        trustedGroups(Api.testerGroups())?.also(::keep) != null
                    } catch (e: ApiError) {
                        if (e.status != 404) throw e
                        // Only a 404 in our own error shape takes the stored list away. Any other (a
                        // proxy, a route that is not there) leaves the last good answer, and with none
                        // the group check still names the address.
                        if (e.code != "unknown") keep(null)
                        listed == null && askByCheck()
                    }
                if (answered) askedAt = SystemClock.elapsedRealtime()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Could not ask: the last good answer stands.
            } finally {
                asking = false
            }
        }
    }

    private fun keep(answer: ApiTesterGroups?) {
        listed = answer
        prefs
            ?.edit()
            ?.apply { if (answer == null) remove(LIST) else putString(LIST, Json.encodeToString(answer)) }
            ?.apply()
    }

    /** The one address of a server without the list, from its group check, once. True when it is known. */
    private suspend fun askByCheck(): Boolean {
        if (heard[FIRST_GROUP] != null) return true
        if (!Session.signedIn) return false
        learn(FIRST_GROUP, Api.groupCheck(Api.me().email).group)
        return heard[FIRST_GROUP] != null
    }
}

private const val GROUP_DOMAIN = "@googlegroups.com"
private val GROUP_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")

/** The name in `<name>@googlegroups.com`, or null when [email] is anything else. */
internal fun groupName(email: String): String? =
    email
        .takeIf { it.endsWith(GROUP_DOMAIN, ignoreCase = true) }
        ?.dropLast(GROUP_DOMAIN.length)
        ?.takeIf { GROUP_NAME.matches(it) }

/** The page of the group at [email], or empty when that is not a Google Group's address. */
internal fun groupPage(email: String): String = groupName(email)?.let { "https://groups.google.com/g/$it" }.orEmpty()

/** Whether [url] is https, on groups.google.com, at /g/<name>, for the group [email] names. */
internal fun isGroupPage(
    url: String,
    email: String,
): Boolean {
    val name = groupName(email) ?: return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    // The authority, not the host: a user name or a port in front of the path is refused too.
    return uri.scheme == "https" &&
        uri.rawAuthority.equals("groups.google.com", ignoreCase = true) &&
        uri.rawPath.equals("/g/$name", ignoreCase = true) &&
        uri.rawQuery == null &&
        uri.rawFragment == null
}

/**
 * [answer] without its retired groups, or null when any of it cannot be trusted: a key twice or
 * blank, an address or page that is not a Google Group's, or no current group among them.
 */
internal fun trustedGroups(answer: ApiTesterGroups): ApiTesterGroups? {
    val live = answer.groups.filter { it.state != "retired" }
    val sound =
        live.all { it.key.isNotBlank() && isGroupPage(it.url, it.email) } &&
            live.map { it.key }.distinct().size == live.size &&
            live.any { it.key == answer.current }
    return if (sound) answer.copy(groups = live) else null
}
