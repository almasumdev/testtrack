package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.Connectivity
import com.eazyverse.testtrack.data.RemoteValues
import com.eazyverse.testtrack.domain.HowToVideo
import kotlinx.coroutines.flow.Flow

/** What How to use (ui/HowToPage.kt) asks of the phone and of Remote Config. */
object HowToWatch {
    /** The video as last fetched, read as a page opens: nothing waits for it and nothing changes under the reader. */
    fun video(): HowToVideo = HowToVideo.of(RemoteValues.text(HowToVideo.KEY))

    /** Whether there is a network to watch it over: now, and each time it changes. */
    fun online(context: Context): Boolean = Connectivity.hasNetwork(context)

    fun onlineChanges(context: Context): Flow<Boolean> = Connectivity.network(context)
}
