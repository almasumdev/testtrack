package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.domain.DayRollover
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One reload at the next local midnight (plus a few seconds), for a screen whose day-based rows
 * change on their own at that moment. Armed again after it fires, until [cancel]. Arming while
 * armed moves nothing, since the target is the same midnight.
 */
class MidnightReload(
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var job: Job? = null

    fun arm(reload: () -> Unit) {
        job?.cancel()
        job =
            scope.launch {
                while (true) {
                    delay(DayRollover.untilReload(now()))
                    reload()
                }
            }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
