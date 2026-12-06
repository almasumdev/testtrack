package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.graphics.Bitmap
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Installed apps' icons and decoded faces as plain bitmaps, for the screen layer to wrap.
 *
 * The screen cannot reach the device, so this is the one door to it: nothing here holds Compose
 * types, and what comes back is pixels the screen cuts and draws.
 */
internal object InstalledIcons {
    /** Read in a composable to be redrawn when the phone's installed apps change. */
    val revision: Int get() = InstalledApps.revision

    /** Moves for [pkg] alone when that app really changed: a cache key part, never a recompose trigger. */
    fun stamp(pkg: String): Int = InstalledApps.iconStamp(pkg)

    /** [pkg]'s icon drawn into a [px] square off the main thread; null when it is not on the phone or cannot be drawn. */
    suspend fun bitmap(
        context: Context,
        pkg: String,
        px: Int,
    ): Bitmap? = withContext(Dispatchers.IO) { InstalledApps.iconBitmap(context.applicationContext, pkg, px) }

    /** A base64 face decoded before, else null. */
    fun cachedFace(encoded: String): Bitmap? = Photo.cached(encoded)

    /** Null for anything that is not a picture. [Photo] keeps the decoded ones. */
    suspend fun face(encoded: String): Bitmap? = withContext(Dispatchers.Default) { Photo.decode(encoded) }
}
