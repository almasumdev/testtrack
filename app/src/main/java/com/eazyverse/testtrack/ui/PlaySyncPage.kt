package com.eazyverse.testtrack.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.LiveSyncPort
import com.eazyverse.testtrack.viewmodel.PlaySyncViewModel
import com.eazyverse.testtrack.viewmodel.SyncOpens

/** The one model of the sync with Play, above every page, so the wait outlives the page it began on. */
@Composable
internal fun rememberPlaySync(): PlaySyncViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(LocalContext.current.findActivity() as ComponentActivity) {
        PlaySyncViewModel(LiveSyncPort(context), createSavedStateHandle())
    }
}

/**
 * Tells [sync] when the page of [appId] is in front with nothing over it: any sheet, dialog or menu
 * is a window of its own, so the page under it is not focused. And opens what a snack led here for,
 * with [onArrived] to make way for it.
 */
@Composable
internal fun PlaySyncPage(
    sync: PlaySyncViewModel,
    appId: String,
    onArrived: (SyncOpens) -> Unit,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    // A page on its way out is no longer resumed, so it neither takes the answer nor the visit.
    val here = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val clear = here && LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(appId, clear) { sync.pageShown(appId, clear) }
    DisposableEffect(appId) { onDispose { sync.pageShown(appId, clear = false) } }
    val arrive by rememberUpdatedState(onArrived)
    val place = sync.goTo?.takeIf { it.appId == appId }
    LaunchedEffect(place, here) {
        if (place == null || !here) return@LaunchedEffect
        arrive(place.opens)
        sync.arrived(place)
    }
}
