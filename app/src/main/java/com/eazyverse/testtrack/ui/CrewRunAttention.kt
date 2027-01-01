package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

/** The apps whose copy on this phone is too old to count. */
internal data class CrewRunAttention(
    val apps: List<CrewApp>,
) {
    val title: String get() = trn(R.plurals.run_attention_update, apps.size)
    val explanation: String get() = tr(R.string.run_attention_update_why)
}

/**
 * Apps Run all leaves out because they need an update. Installs and pictures have cards of their own and
 * private feedback its ask ([FeedbackAsk]), so an app that is only late with its feedback is not here.
 */
internal fun crewRunAttention(
    tonight: List<CrewApp>,
    actions: CrewActions,
): CrewRunAttention? =
    tonight
        .filter {
            !it.done &&
                !it.reported &&
                refusedHere(it, actions.copyOf(it.packageName)) &&
                !actions.sideloaded(it.packageName)
        }.distinctBy { it.id }
        .takeIf { it.isNotEmpty() }
        ?.let(::CrewRunAttention)
