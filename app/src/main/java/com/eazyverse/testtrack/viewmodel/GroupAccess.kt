package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.TesterGroups

/**
 * The testers groups as the screens read them. Everything is read straight from [TesterGroups],
 * whose answers are snapshot state, so a screen redraws when one comes in.
 */
object GroupAddresses {
    /** The group new apps are checked against and new people are asked to join. */
    val current: String get() = TesterGroups.current

    /** A [refresh] is waiting for its answer. */
    val asking: Boolean get() = TesterGroups.asking

    /** The address of [group], or empty while the server has not named it. */
    fun emailOf(group: String): String = TesterGroups.emailOf(group)

    /** The group's page, or empty with no address. */
    fun urlOf(group: String): String = TesterGroups.urlOf(group)

    /** Ask the server for the groups. [force] asks however young the last answer is. */
    suspend fun refresh(force: Boolean = false) = TesterGroups.refresh(force)
}

/** Whether the copy of [packageName] on this phone is from Play. */
fun installedFromPlay(
    context: Context,
    packageName: String,
): Boolean = InstalledApps.info(context, packageName).fromPlay
