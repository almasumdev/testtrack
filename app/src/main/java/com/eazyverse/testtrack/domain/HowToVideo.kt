package com.eazyverse.testtrack.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** One topic's piece of the how-to video, in seconds. */
data class HowToPart(
    val start: Int,
    val length: Int,
) {
    /** How long it runs, as a player shows it: "1:50". */
    val clock: String get() = "${length / 60}:${(length % 60).toString().padStart(2, '0')}"
}

/**
 * The how-to video on YouTube and where each topic of How to use starts in it. Remote Config can name
 * another video or other times under [KEY] without a release ([of]); [DEFAULT_JSON] is what the app
 * was built with, in the same words.
 */
data class HowToVideo(
    val id: String,
    /** By topic id (ui/HowToTopics.kt). A topic that is not here has no video. */
    val parts: Map<String, HowToPart>,
) {
    /** The video opened where [part] starts. */
    fun link(part: HowToPart): String = "https://youtu.be/$id?t=${part.start}"

    companion object {
        /** The Remote Config value's name. */
        const val KEY = "howto_video"

        const val DEFAULT_JSON =
            """{"id":"BSmBx1EicRE","topics":{
            "join_group":{"start":59,"length":29},
            "add_app":{"start":88,"length":88},
            "take_seat":{"start":176,"length":110},
            "nightly":{"start":286,"length":87},
            "crew_ends":{"start":434,"length":36},
            "crew_chat":{"start":373,"length":61},
            "tix":{"start":45,"length":14},
            "review":{"start":521,"length":128},
            "ask":{"start":649,"length":63},
            "not_on_play":{"start":358,"length":16},
            "not_verified":{"start":115,"length":23},
            "not_counted":{"start":307,"length":24},
            "missed":{"start":220,"length":10}}}"""

        val Default: HowToVideo by lazy { requireNotNull(read(DEFAULT_JSON)) }

        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        private const val DAY = 24 * 60 * 60

        /** What [raw] says, or [Default] when any of it cannot be used: half of a slip is never shown. */
        fun of(raw: String): HowToVideo = read(raw) ?: Default

        private fun read(raw: String): HowToVideo? {
            val said = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return null
            val id = (said["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            val topics = said["topics"] as? JsonObject
            if (!VIDEO_ID.matches(id) || topics == null) return null
            return HowToVideo(id, topics.mapValues { (_, topic) -> part(topic) ?: return null })
        }

        private fun part(said: JsonElement): HowToPart? {
            val fields = said as? JsonObject ?: return null
            val start = fields.seconds("start") ?: return null
            val length = fields.seconds("length")?.takeIf { it > 0 } ?: return null
            return HowToPart(start, length)
        }

        /** A whole number of seconds, written as a number, that a video can have. */
        private fun JsonObject.seconds(name: String): Int? =
            (this[name] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it in 0..DAY }
    }
}
