package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.Photo
import com.eazyverse.testtrack.ui.IconFit
import com.eazyverse.testtrack.ui.cropIcon
import com.eazyverse.testtrack.ui.installedIconFit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An installed app's icon cut to its artwork, with what the row needs to draw its edge. */
internal class InstalledIcon(
    val image: ImageBitmap,
    val fit: IconFit,
)

/**
 * Icons and faces decoded off the main thread.
 *
 * Turning an adaptive icon into pixels, scanning them for the artwork's edge and decoding a
 * base64 face are all too heavy to run while a list is being drawn. The screen shows its lettered
 * square until the answer is ready, and a finished one is kept in memory, so a row scrolled back
 * into view draws it at once.
 */
internal object IconLoader {
    private val icons =
        object : LruCache<String, InstalledIcon>(4 * 1024 * 1024) {
            override fun sizeOf(
                key: String,
                value: InstalledIcon,
            ) = value.image.width * value.image.height * 4
        }

    /** Read as a `remember` key: moves when the phone's installed apps change. */
    val revision: Int get() = InstalledApps.revision

    /** The icon if it was loaded before, else null. A memory lookup, safe while drawing. */
    fun cachedIcon(
        pkg: String,
        revision: Int,
    ): InstalledIcon? = icons.get(key(pkg, revision))

    /** Null when the app is not on the phone or its icon cannot be drawn. */
    suspend fun icon(
        context: Context,
        pkg: String,
        revision: Int,
    ): InstalledIcon? =
        withContext(Dispatchers.IO) {
            cachedIcon(pkg, revision)?.let { return@withContext it }
            val bitmap = InstalledApps.iconBitmap(context, pkg) ?: return@withContext null
            val fit = installedIconFit(bitmap.asAndroidBitmap())
            val shown = fit.crop?.let { cropIcon(bitmap.asAndroidBitmap(), it).asImageBitmap() } ?: bitmap
            InstalledIcon(shown, fit).also { icons.put(key(pkg, revision), it) }
        }

    /** The face if it was decoded before, else null. */
    fun cachedFace(encoded: String): ImageBitmap? = Photo.cached(encoded)?.asImageBitmap()

    /** Null for anything that is not a picture. [Photo] keeps the decoded ones. */
    suspend fun face(encoded: String): ImageBitmap? = withContext(Dispatchers.Default) { Photo.decode(encoded)?.asImageBitmap() }

    private fun key(
        pkg: String,
        revision: Int,
    ) = "$pkg#$revision"
}
