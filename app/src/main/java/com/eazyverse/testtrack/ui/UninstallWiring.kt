package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.eazyverse.testtrack.viewmodel.UninstallPhone
import kotlinx.coroutines.delay

/** The short pause on a ticked-off app before the next confirm opens. */
private const val UNINSTALL_TICK_MS = 400L

/**
 * What Uninstall all does on a page about the crew [id], with its run in [vm]: a tick after an app
 * is gone, then Android's next confirm. The page holds a [CrewLifecycle] for the same crew, which
 * tells the run that a confirm was answered.
 */
@Composable
internal fun rememberUninstallActions(
    vm: CrewViewModel,
    id: String,
): UninstallActions {
    val context = LocalContext.current
    val phone = remember(context) { UninstallPhone.of(context) }
    val run = vm.uninstall.state
    LaunchedEffect(run?.step, run?.removed?.size) {
        if (run?.step == UninstallStep.TICK) {
            delay(UNINSTALL_TICK_MS)
            vm.uninstall.next(phone)
        }
    }
    return remember(vm, phone, id) {
        UninstallActions(
            onAll = { packages -> vm.uninstall.start(phone, id, packages) },
            onOne = { pkg -> phone.ask(pkg) },
            onStop = { vm.uninstall.stop() },
            onNext = { vm.uninstall.next(phone) },
        )
    }
}
