package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * The server's sentences in this phone's words.
 *
 * The server sends English as it always has, and beside it, where the sentence is one of its own, a
 * key and the values put into it. The maps (ServerWordsAnswers, ServerWordsPush) say which string
 * each key is. An unknown key, a missing value or a value of the wrong kind gives nothing, and the
 * caller shows the server's English. An older server sends no keys at all.
 */

/** One value a server sentence takes, by the server's name for it. */
internal sealed class ServerArg(
    val name: String,
) {
    /** Shown as it came: a name, an app, words somebody typed. */
    class Words(
        name: String,
    ) : ServerArg(name)

    class Whole(
        name: String,
    ) : ServerArg(name)

    /** An install report code, shown as the app's own label for it. */
    class Problem(
        name: String,
    ) : ServerArg(name)

    /** The reason another member picked, sent in English. */
    class Phrase(
        name: String,
    ) : ServerArg(name)

    /** A count said with its noun, such as "14 days", for a sentence with two of them. */
    class Amount(
        name: String,
        val plural: Int,
    ) : ServerArg(name)
}

/** One server sentence: a string, or with [countedBy] a plural, and its values in position order. */
internal class ServerLine(
    val id: Int,
    val args: List<ServerArg>,
    /** The number that picks the plural form, and then [id] is a plural. */
    val countedBy: String? = null,
)

internal fun line(
    id: Int,
    vararg args: ServerArg,
) = ServerLine(id, args.asList())

internal fun counted(
    id: Int,
    by: String,
    vararg args: ServerArg,
) = ServerLine(id, args.asList(), by)

internal fun txt(name: String) = ServerArg.Words(name)

internal fun num(name: String) = ServerArg.Whole(name)

internal fun problem(name: String) = ServerArg.Problem(name)

internal fun phrase(name: String) = ServerArg.Phrase(name)

internal fun amount(
    name: String,
    plural: Int,
) = ServerArg.Amount(name, plural)

/** The install report codes, in the words the tester picks from. */
private val problems =
    mapOf(
        "not_in_group" to R.string.apps_report_not_in_group,
        "no_install_button" to R.string.apps_report_no_install_button,
        "not_in_country" to R.string.apps_report_not_in_country,
        "not_for_phone" to R.string.apps_report_not_for_phone,
        "not_found" to R.string.apps_report_not_found,
        "device" to R.string.apps_report_old_android,
        "stuck_install" to R.string.apps_report_stuck,
        "crashes" to R.string.apps_report_crashes,
        "sign_in" to R.string.common_reason_sign_in,
        "other" to R.string.common_reason_other,
        "not_available" to R.string.srv_report_not_available,
    )

object ServerWords {
    /** The sentence [key] with [args] put in, or null where this app cannot say it. */
    fun text(
        key: String?,
        args: JsonElement? = null,
    ): String? {
        if (key.isNullOrEmpty()) return null
        val line = serverAnswerLines[key] ?: serverPushLines[key] ?: return null
        // A translation whose places do not match its values must not take the screen down.
        return runCatching { said(line, args as? JsonObject) }.getOrNull()
    }

    /** The "title" or "body" of a push, from its data; the args come as JSON text and may be missing. */
    fun push(
        data: Map<String, String>,
        part: String,
    ): String? = text(data["${part}_key"], pushArgs(data, part))

    fun pushArgs(
        data: Map<String, String>,
        part: String,
    ): JsonObject? = data["${part}_args"]?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

    /** The text value [name] of [args], or null where there is none. */
    fun words(
        args: JsonObject?,
        name: String,
    ): String? = (args?.get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun whole(
        args: JsonObject?,
        name: String,
    ): Int? = (args?.get(name) as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()

    private fun said(
        line: ServerLine,
        given: JsonObject?,
    ): String? {
        val values = line.args.map { value(it, given) ?: return null }.toTypedArray()
        val by = line.countedBy ?: return tr(line.id, *values)
        return trn(line.id, whole(given, by) ?: return null, *values)
    }

    private fun value(
        arg: ServerArg,
        given: JsonObject?,
    ): Any? =
        when (arg) {
            is ServerArg.Words -> words(given, arg.name)
            is ServerArg.Whole -> whole(given, arg.name)
            is ServerArg.Problem -> words(given, arg.name)?.let { problems[it] }?.let { tr(it) }
            is ServerArg.Phrase -> words(given, arg.name)?.let { shownPhrase(it) }
            is ServerArg.Amount -> whole(given, arg.name)?.let { trn(arg.plural, it) }
        }
}

/**
 * The first word of a person's [name]. One the server gave itself (a deleted account, a developer)
 * came with a [key] and is a phrase, so it stays whole.
 */
fun firstWord(
    name: String,
    key: String,
): String = if (key.isBlank()) name.trim().substringBefore(' ') else name

/** [english] in this phone's words where the server sent its [key] and the app knows it. */
fun serverText(
    english: String,
    key: String?,
    args: JsonElement? = null,
): String = ServerWords.text(key, args) ?: english
