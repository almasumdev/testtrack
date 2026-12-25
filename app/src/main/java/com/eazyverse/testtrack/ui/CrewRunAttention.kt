package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

internal enum class CrewRunAttentionKind { FEEDBACK, UPDATE, MIXED }

internal data class CrewRunAttention(
    val apps: List<CrewApp>,
    val kind: CrewRunAttentionKind,
) {
    val title: String
        get() =
            trn(
                when (kind) {
                    CrewRunAttentionKind.FEEDBACK -> R.plurals.run_attention_feedback
                    CrewRunAttentionKind.UPDATE -> R.plurals.run_attention_update
                    CrewRunAttentionKind.MIXED -> R.plurals.run_attention_mixed
                },
                apps.size,
            )
    val explanation: String
        get() =
            tr(
                when (kind) {
                    CrewRunAttentionKind.FEEDBACK -> R.string.run_attention_feedback_why
                    CrewRunAttentionKind.UPDATE -> R.string.run_attention_update_why
                    CrewRunAttentionKind.MIXED -> R.string.run_attention_mixed_why
                },
            )
}

/** Apps omitted by Run all, after installs and pending pictures have been explained separately. */
internal fun crewRunAttention(
    tonight: List<CrewApp>,
    actions: CrewActions,
): CrewRunAttention? {
    val ready = openAllOf(tonight, { actions.copyOf(it) }, actions.sendingPicture).map { it.id }.toSet()
    val blocked = tonight.filter { !it.done && !it.reported && it.id !in ready }.distinctBy { it.id }
    if (blocked.isEmpty()) return null
    val kind =
        when {
            blocked.all { it.feedbackLate } -> CrewRunAttentionKind.FEEDBACK
            blocked.all {
                refusedHere(
                    it,
                    actions.copyOf(it.packageName),
                ) &&
                    !actions.sideloaded(it.packageName)
            } -> CrewRunAttentionKind.UPDATE
            else -> CrewRunAttentionKind.MIXED
        }
    return CrewRunAttention(blocked, kind)
}
