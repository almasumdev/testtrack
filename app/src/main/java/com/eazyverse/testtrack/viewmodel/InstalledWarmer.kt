package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.InstalledApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Reads the installed state of a list's apps off the main thread, so its rows draw from the
 * cache instead of asking PackageManager while the list is being laid out.
 */
class InstalledWarmer(
    private val scope: CoroutineScope,
) {
    /** The application context, kept from the first load; until then there is nothing to warm. */
    var context: Context? = null

    fun warm(packages: Set<String>) {
        val app = context ?: return
        if (packages.isEmpty()) return
        scope.launch { InstalledApps.warm(app, packages) }
    }
}
