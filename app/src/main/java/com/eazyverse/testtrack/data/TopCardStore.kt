package com.eazyverse.testtrack.data

import android.content.Context
import androidx.core.content.edit
import com.eazyverse.testtrack.domain.TopCardMemory
import com.eazyverse.testtrack.net.KeptCards
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The cards at the top of the lists, per account: what our server last had, so a card is there with
 * the first frame, and what the account has closed or been asked. It moves with the account
 * ([AccountRekey]). Signing out takes only the cards ([signedOut]): what was closed or answered
 * holds when the account signs in again. A deleted account leaves nothing ([forget]).
 */
class TopCardStore(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences("testtrack.topcard", Context.MODE_PRIVATE)

    fun kept(account: String): KeptCards = read(account, KEPT) ?: KeptCards()

    fun keep(
        account: String,
        cards: KeptCards,
    ) = prefs.edit { putString("$account|$KEPT", json.encodeToString(cards)) }

    fun memory(account: String): TopCardMemory = read(account, MEMORY) ?: TopCardMemory()

    fun remember(
        account: String,
        memory: TopCardMemory,
    ) = prefs.edit { putString("$account|$MEMORY", json.encodeToString(memory)) }

    /** What was kept for the address [from] is now kept for [to]. See [AccountRekey]. */
    fun rekey(
        from: String,
        to: String,
    ) {
        prefs.edit {
            for (name in listOf(KEPT, MEMORY)) {
                val value = prefs.getString("$from|$name", null) ?: continue
                putString("$to|$name", value)
                remove("$from|$name")
            }
        }
        tell()
    }

    /** [account] signed out here: its cards go, its answers stay. */
    fun signedOut(account: String) {
        prefs.edit { remove("$account|$KEPT") }
        tell()
    }

    /** [account] was deleted. */
    fun forget(account: String) {
        prefs.edit {
            remove("$account|$KEPT")
            remove("$account|$MEMORY")
        }
        tell()
    }

    private inline fun <reified T> read(
        account: String,
        name: String,
    ): T? = prefs.getString("$account|$name", null)?.let { text -> runCatching { json.decodeFromString<T>(text) }.getOrNull() }

    companion object {
        private const val KEPT = "cards"
        private const val MEMORY = "memory"
        private val json =
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
            }

        private val moves = MutableStateFlow(0)

        /** Counts the changes made from outside the view model, which then reads again. */
        val changes = moves.asStateFlow()

        /** The memory was changed by a page of its own. */
        fun tell() {
            moves.value++
        }
    }
}
