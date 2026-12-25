package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R

/**
 * Why a message or a person is reported. The codes are what the server is sent: fixed, and never
 * translated. The words are this phone's. [OTHER] needs a note.
 */
enum class ChatReportReason(
    val code: String,
    private val shown: Int,
) {
    SPAM("spam", R.string.chat_report_reason_spam),
    ABUSE("abuse", R.string.chat_report_reason_abuse),
    SEXUAL("sexual", R.string.chat_report_reason_sexual),
    PRIVATE("private", R.string.chat_report_reason_private),
    SCAM("scam", R.string.chat_report_reason_scam),
    OTHER("other", R.string.common_reason_other),
    ;

    val label: String get() = tr(shown)
}

/** The rules for the note that goes with a report. */
object ChatReport {
    const val NOTE_MIN = 10
    const val NOTE_MAX = 280

    /** The note as it goes: trimmed. */
    fun note(raw: String): String = raw.trim()

    /** Whether [reason] with [note] can be sent: "Something else" needs 10 to 280 characters, the rest only a note no longer than 280. */
    fun ready(
        reason: ChatReportReason?,
        note: String,
    ): Boolean {
        if (reason == null) return false
        val length = note(note).length
        return length <= NOTE_MAX && (reason != ChatReportReason.OTHER || length >= NOTE_MIN)
    }
}
