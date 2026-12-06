package com.eazyverse.testtrack.ui

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.eazyverse.testtrack.viewmodel.InstalledIcons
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
 *
 * Icons are drawn at the size they are shown, kept once (the cut copy only), and the cache is a
 * share of the app's memory rather than a few icons' worth, so a long list does not thrash it.
 */
internal object IconLoader {
    private val icons =
        object : LruCache<String, InstalledIcon>((Runtime.getRuntime().maxMemory() / CACHE_SHARE).toInt().coerceAtLeast(MIN_CACHE)) {
            override fun sizeOf(
                key: String,
                value: InstalledIcon,
            ) = value.image.width * value.image.height * 4
        }

    /** Read as a `remember` key: moves when the phone's installed apps change. */
    val revision: Int get() = InstalledIcons.revision

    /** The icon at [px] if it was loaded before, else null. A memory lookup, safe while drawing. */
    fun cachedIcon(
        pkg: String,
        px: Int,
    ): InstalledIcon? = icons.get(key(pkg, px))

    /** Null when the app is not on the phone or its icon cannot be drawn. */
    suspend fun icon(
        context: Context,
        pkg: String,
        px: Int,
    ): InstalledIcon? =
        withContext(Dispatchers.IO) {
            // The key is read before the pixels: an app that changes meanwhile lands under its old stamp and is not found again.
            val key = key(pkg, px)
            icons.get(key)?.let { return@withContext it }
            val bitmap = InstalledIcons.bitmap(context, pkg, px) ?: return@withContext null
            val fit = iconFit(bitmap)
            val shown = fit.crop?.let { cropIcon(bitmap, it) } ?: bitmap
            InstalledIcon(shown.asImageBitmap(), fit).also { icons.put(key, it) }
        }

    /** The face if it was decoded before, else null. */
    fun cachedFace(encoded: String): ImageBitmap? = InstalledIcons.cachedFace(encoded)?.asImageBitmap()

    /** Null for anything that is not a picture. */
    suspend fun face(encoded: String): ImageBitmap? = InstalledIcons.face(encoded)?.asImageBitmap()

    private fun key(
        pkg: String,
        px: Int,
    ) = "$pkg#${InstalledIcons.stamp(pkg)}@$px"

    /** The cache takes this fraction of the app's memory limit, never less than [MIN_CACHE] bytes. */
    private const val CACHE_SHARE = 16
    private const val MIN_CACHE = 4 * 1024 * 1024
}
