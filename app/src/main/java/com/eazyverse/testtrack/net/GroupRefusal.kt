package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.domain.ServerWords
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonObject

/**
 * The server refusing something because the account is not on a testers group. A crew can need a
 * group the phone could not know about beforehand, so the refusal names it and the activity opens
 * the sheet for it. An older server names none, and nothing happens here.
 */
object GroupRefusal {
    data class Refused(
        /** The group's key, and its address or empty. */
        val group: String,
        val address: String,
    )

    private val refusals = MutableSharedFlow<Refused>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Not kept for later: with nobody on screen there is no sheet to open. */
    val heard: SharedFlow<Refused> = refusals.asSharedFlow()

    fun from(body: ApiErrorBody) {
        read(body)?.let(refusals::tryEmit)
    }

    internal fun read(body: ApiErrorBody): Refused? {
        val details = body.plainDetails()
        if (body.code != CODE && details["reason"] != CODE) return null
        val args = body.args as? JsonObject

        fun named(name: String) = details[name] ?: ServerWords.words(args, name)
        val group = named("group_key") ?: return null
        return Refused(group, named("group").orEmpty())
    }

    private const val CODE = "not_in_group"
}
