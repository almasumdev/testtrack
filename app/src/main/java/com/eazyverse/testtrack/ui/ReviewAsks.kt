package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import com.eazyverse.testtrack.viewmodel.WaitingToInstall
import com.eazyverse.testtrack.viewmodel.abandon
import com.eazyverse.testtrack.viewmodel.dismissHoldCap
import com.eazyverse.testtrack.viewmodel.report

/** What the review page is asking before it does it. */
internal enum class ReviewAsk { GIVE_UP, REPORT, DROP }

/**
 * The dialogs over the review page: the one [asking] for an answer, and the apps to install first
 * when too many wait. [onAnswered] closes the first; [onClose] leaves the page, the review let go.
 */
@Composable
internal fun ReviewAsks(
    vm: ReviewViewModel,
    asking: ReviewAsk?,
    onAnswered: () -> Unit,
    onClose: () -> Unit,
    onOpenReview: (WaitingToInstall) -> Unit,
) {
    val job = vm.job
    vm.holdCap?.let { cap ->
        HoldCapDialog(
            cap,
            onOpen = {
                vm.dismissHoldCap()
                onOpenReview(it)
            },
            onClose = vm::dismissHoldCap,
        )
    }
    if (job == null) return
    when (asking) {
        ReviewAsk.REPORT ->
            if (job.canReportInstall) {
                InstallReportDialog(
                    appName = job.post.appName,
                    onSend = { reason, note ->
                        onAnswered()
                        vm.report(reason, note, onClose)
                    },
                    onDismiss = onAnswered,
                    slotHeld = job.slotHeld,
                )
            }
        ReviewAsk.DROP ->
            if (job.canDrop) {
                DropDialog(
                    onDrop = {
                        onAnswered()
                        vm.abandon(onClose)
                    },
                    onDismiss = onAnswered,
                )
            }
        ReviewAsk.GIVE_UP ->
            if (job.canGiveUp) {
                GiveUpDialog(
                    claimed = job.review.state == "claimed",
                    onGiveUp = {
                        onAnswered()
                        vm.abandon(onClose)
                    },
                    onDismiss = onAnswered,
                )
            }
        null -> Unit
    }
}
