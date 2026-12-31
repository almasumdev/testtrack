package com.eazyverse.testtrack.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.roundToInt

/**
 * A launcher icon as the full square Google Play has of it.
 *
 * Every phone cuts an adaptive icon to a mask of its own, a circle on most, so drawn as it is an
 * app on this phone came out round beside one from Play that is square. Its two layers are drawn
 * here without the mask, showing just the part a launcher does. Any other icon is drawn as it is.
 */
internal fun Drawable.toSquareBitmap(px: Int): Bitmap {
    if (this !is AdaptiveIconDrawable) return toBitmap(px, px, Bitmap.Config.ARGB_8888)
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    // The layers reach a quarter past the visible square on every side.
    val past = (px * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
    listOfNotNull(background, foreground).forEach { layer ->
        layer.setBounds(-past, -past, px + past, px + past)
        layer.draw(canvas)
    }
    return bitmap
}
