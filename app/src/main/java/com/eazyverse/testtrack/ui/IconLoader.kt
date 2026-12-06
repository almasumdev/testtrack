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
    /** What was found for a key: an icon, or none (the app is not on the phone), as of [at]. */
    private class Slot(
        val icon: InstalledIcon?,
        val at: Long = System.currentTimeMillis(),
    ) {
        /** An icon stays; "none" is only believed for a minute, in case the app arrived without anything noticing. */
        fun fresh() = icon != null || System.currentTimeMillis() - at < MISSING_MS
    }

    private val icons =
        object : LruCache<String, Slot>((Runtime.getRuntime().maxMemory() / CACHE_SHARE).toInt().coerceAtLeast(MIN_CACHE)) {
            override fun sizeOf(
                key: String,
                value: Slot,
            ) = value.icon?.let { it.image.width * it.image.height * 4 } ?: MISSING_COST
        }

    /** Read as a `remember` key: moves when the phone's installed apps change. */
    val revision: Int get() = InstalledIcons.revision

    /** The icon at [px] if it was loaded before, else null. A memory lookup, safe while drawing. */
    fun cachedIcon(
        pkg: String,
        px: Int,
    ): InstalledIcon? = icons.get(key(pkg, px))?.takeIf { it.fresh() }?.icon

    /** Null when the app is not on the phone or its icon cannot be drawn. */
    suspend fun icon(
        context: Context,
        pkg: String,
        px: Int,
    ): InstalledIcon? =
        withContext(Dispatchers.IO) {
            // The key is read before the pixels: an app that changes meanwhile lands under its old stamp and is not found again.
            val key = key(pkg, px)
            icons.get(key)?.takeIf { it.fresh() }?.let { return@withContext it.icon }
            // Not on the phone is kept under the same key, so a row of an absent app does not ask the system on every draw.
            val bitmap = InstalledIcons.bitmap(context, pkg, px) ?: return@withContext null.also { icons.put(key, Slot(null)) }
            val fit = iconFit(bitmap)
            val shown = fit.crop?.let { cropIcon(bitmap, it) } ?: bitmap
            InstalledIcon(shown.asImageBitmap(), fit).also { icons.put(key, Slot(it)) }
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
    private const val MISSING_MS = 60_000L
    private const val MISSING_COST = 64
}
