package com.eazyverse.testtrack.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/*
 * An owner's answer to a review, put into the copies kept on the phone, so a restart or a lost
 * connection never shows as waiting what the server has already accepted an answer for. And an
 * app's new icon and name after a sync with Play, into the same copies.
 */

/** What an owner's answer makes of a review: the server's [state] for it, and the states it can be given in. */
enum class Answer(
    val state: String,
    val from: Set<String>,
) {
    ACCEPTED("approved", setOf("submitted", "disputed")),
    REFUSED("disputed", setOf("submitted")),

    /** A new screenshot asked for: off the To check list until it comes in. */
    ASKED_AGAIN("checking", setOf("submitted")),
}

/** One answer the server has accepted. */
data class Decided(
    val reviewId: String,
    val answer: Answer,
    /** The app's package, when the review was one waiting to be checked; blank otherwise. */
    val waitingPackage: String = "",
)

object KeptDecisions {
    /** The lists an answer changes. */
    private val changed = listOf(Api.WAITING, Api.MY_POSTS, Api.APPS)

    @Volatile private var made = 0L

    /** Read before asking for a list, and handed back to [write] with its answer. */
    fun mark(): Long = made

    /**
     * Keeps [text] for [path], unless it is a list an answer changes and one was accepted since it
     * was asked for: it may still hold the old row, and the copy already kept does not.
     */
    @Synchronized
    fun write(
        path: String,
        text: String,
        asked: Long,
        generation: Long,
    ) {
        if (path in changed && asked != made) return
        ApiCache.write(path, text, generation)
    }

    /** The server changed [app]: every kept list that shows it says so too. Writes to disk, so call it off the main thread. */
    @Synchronized
    fun rename(
        app: ApiApp,
        generation: Long,
    ) {
        made++
        listOf(Api.APPS, Api.MY_POSTS, Api.CREWS).forEach { path ->
            val kept = ApiCache.read(path) ?: return@forEach
            runCatching { keptWith(kept, app) }.getOrNull()?.let { ApiCache.write(path, it, generation) }
        }
    }

    /** The server accepted [decided]: the kept copies say so too. Writes to disk, so call it off the main thread. */
    @Synchronized
    fun record(
        decided: Decided,
        generation: Long,
    ) {
        made++
        changed.forEach { path ->
            val kept = ApiCache.read(path) ?: return@forEach
            runCatching { keptAfter(path, kept, decided) }.getOrNull()?.let { ApiCache.write(path, it, generation) }
        }
    }
}

/** The kept answer [text] for [path] with [app]'s icon and name in it, wherever it is listed; null when nothing changes. */
internal fun keptWith(
    text: String,
    app: ApiApp,
): String? {
    val before = Json.parseToJsonElement(text)
    val after = before.with(app)
    return if (after == before) null else after.toString()
}

/** My apps' own row has the words too; a seat and a request name the app `app_name`. */
private fun JsonElement.with(app: ApiApp): JsonElement =
    when (this) {
        is JsonArray -> JsonArray(map { it.with(app) })
        is JsonObject -> {
            val inside = JsonObject(mapValues { (_, value) -> value.with(app) })
            val own = text("id") == app.id
            if (text("package_name") != app.packageName) {
                inside
            } else {
                val said =
                    mapOf(
                        "icon" to app.icon,
                        "app_name" to app.name,
                        "name" to app.name.takeIf { own },
                        "developer" to app.developer.takeIf { own },
                        "short_description" to app.shortDescription.takeIf { own },
                        "full_description" to app.fullDescription.takeIf { own },
                    )
                JsonObject(inside + said.filter { (key, value) -> value != null && key in inside }.mapValues { JsonPrimitive(it.value) })
            }
        }
        else -> this
    }

/** The kept answer [text] for [path] with [decided] in it, in the server's own shape; null when nothing changes. */
internal fun keptAfter(
    path: String,
    text: String,
    decided: Decided,
): String? {
    val before = Json.parseToJsonElement(text)
    val after =
        when (path) {
            Api.WAITING -> JsonArray((before as JsonArray).filterNot { it.text("id") == decided.reviewId })
            Api.MY_POSTS -> JsonArray((before as JsonArray).map { postAfter(it as JsonObject, decided) })
            Api.APPS -> appsAfter(before as JsonObject, decided)
            else -> before
        }
    return if (after == before) null else after.toString()
}

private fun postAfter(
    post: JsonObject,
    decided: Decided,
): JsonObject {
    val reviews = post["reviews"] as? JsonArray ?: return post
    val hit = reviews.firstOrNull { it.text("id") == decided.reviewId && it.text("state") in decided.answer.from } as? JsonObject
    if (hit == null) return post
    val answered = JsonObject(hit + ("state" to JsonPrimitive(decided.answer.state)))
    val changed = post + ("reviews" to JsonArray(reviews.map { if (it === hit) answered else it }))
    return if (decided.answer == Answer.ACCEPTED) {
        JsonObject(changed + ("reviews_done" to JsonPrimitive(post.number("reviews_done") + 1)))
    } else {
        JsonObject(changed)
    }
}

private fun appsAfter(
    out: JsonObject,
    decided: Decided,
): JsonObject {
    val apps = out["apps"] as? JsonArray
    if (apps == null || decided.waitingPackage.isBlank()) return out
    val patched =
        apps.map { app ->
            val feedback = (app as JsonObject)["feedback"] as? JsonObject
            if (feedback == null || app.text("package_name") != decided.waitingPackage || feedback.number("to_check") <= 0) {
                app
            } else {
                val less = JsonObject(feedback + ("to_check" to JsonPrimitive(feedback.number("to_check") - 1)))
                JsonObject(app + ("feedback" to less))
            }
        }
    return JsonObject(out + ("apps" to JsonArray(patched)))
}

private fun JsonElement.text(key: String): String? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull

private fun JsonObject.number(key: String): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: 0
