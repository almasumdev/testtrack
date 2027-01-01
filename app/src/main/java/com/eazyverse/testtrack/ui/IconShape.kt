package com.eazyverse.testtrack.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import coil.size.Size
import coil.transform.Transformation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Every app icon is drawn in one outline ([AppIconShape]), as Google Play draws them, so the picture
 * inside it has to fill a square. Play's own already does. One that comes round, rounded or as loose
 * artwork has clear corners, and is made square here first:
 *
 *  - a plate of one colour (a disc, a rounded square) is cut to its edge and its colour is run out
 *    to the corners, which is how the same icon looks on Play;
 *  - anything else is set, a little smaller, on the quiet plate the icon is drawn over.
 */

/** How far in from each edge the corner pixels are read, as a share of the width. */
private const val CORNER_INSET = 0.03f

/** A pixel this opaque or more counts as filled. */
private const val FILLED_ALPHA = 200

/** A pixel more opaque than this is part of the artwork; fainter ones are shadow or fringe. */
private const val VISIBLE_ALPHA = 24

/** A plate's edge: past its shadow, so the shadow is cut away and never ends up inside the square. */
private const val PLATE_ALPHA = 128

/** Loose artwork with no more margin than this share of the size is drawn as it is. */
private const val MARGIN_LIMIT = 0.04f

/** The least of its own box a plate fills: a disc fills 0.79 of it, a rounded square more. */
private const val PLATE_SHARE = 0.7f

/** From here on only the corners are missing, so whatever colours the edge has can run out to them. */
private const val NEARLY_SQUARE = 0.9f

/** How alike the edge has to be, per channel, and how much of it, to be one colour. */
private const val SAME_COLOR = 28
private const val SAME_SHARE = 0.85f

/** How many places round the edge are read, and how far inside it, past its soft rim. */
private const val EDGE_POINTS = 32
private const val EDGE_STEP = 0.03f

/** Loose artwork keeps this share of the square, clear of the rounded corners. */
private const val LOOSE_SHARE = 0.8f

/** The same in a circle, whose corners are further in. */
private const val LOOSE_SHARE_ROUND = 0.7f

/** Network icons are decoded this big, so a cropped one still has pixels once scaled up. */
internal const val DECODE_SIZE = 320

/**
 * True when all four corners are filled, so the icon is a full square already. The pixels are read
 * through [alphaAt] (x, y) so this stays testable without a Bitmap.
 */
internal fun isFullSquare(
    width: Int,
    height: Int,
    alphaAt: (Int, Int) -> Int,
): Boolean {
    if (width <= 0 || height <= 0) return true
    val dx = (width * CORNER_INSET).toInt().coerceAtLeast(1).coerceAtMost(width - 1)
    val dy = (height * CORNER_INSET).toInt().coerceAtLeast(1).coerceAtMost(height - 1)
    val xs = intArrayOf(dx, width - 1 - dx)
    val ys = intArrayOf(dy, height - 1 - dy)
    return xs.all { x -> ys.all { y -> alphaAt(x, y) > FILLED_ALPHA } }
}

/** The part of an icon worth drawing, as fractions (0 to 1) of its width and height. */
internal data class CropBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * The square around the pixels of an icon over [threshold], or null when it needs no crop: nothing
 * there, or no side has more than [leave] of margin. The box takes the larger side of the
 * content, is centred on it and is kept inside the image. The pixels are read through [alphaAt] (x, y).
 */
internal fun cropBox(
    width: Int,
    height: Int,
    threshold: Int = VISIBLE_ALPHA,
    /** Margins up to this share of the size are left alone. */
    leave: Float = MARGIN_LIMIT,
    alphaAt: (Int, Int) -> Int,
): CropBox? {
    if (width <= 0 || height <= 0) return null
    var minX = width
    var maxX = -1
    var minY = height
    var maxY = -1
    for (y in 0 until height) {
        for (x in 0 until width) {
            if (alphaAt(x, y) > threshold) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    if (maxX < 0) return null
    val margin =
        maxOf(
            minX.toFloat() / width,
            (width - 1 - maxX).toFloat() / width,
            minY.toFloat() / height,
            (height - 1 - maxY).toFloat() / height,
        )
    if (margin <= leave) return null
    val limit = minOf(width, height)
    val side = minOf(maxOf(maxX - minX + 1, maxY - minY + 1), limit).toFloat()
    if (side >= limit * (1f - leave)) return null
    val left = ((minX + maxX + 1) / 2f - side / 2f).coerceIn(0f, width - side)
    val top = ((minY + maxY + 1) / 2f - side / 2f).coerceIn(0f, height - side)
    return CropBox(left / width, top / height, (left + side) / width, (top + side) / height)
}

/**
 * How one icon becomes a square: the part of it to draw ([crop], null for all of it), the share of
 * the square it fills ([share]), and the colour run out behind it ([fill], null to leave it clear).
 */
internal data class ArtFit(
    val crop: CropBox? = null,
    val share: Float = 1f,
    val fill: Int? = null,
)

private val Whole = CropBox(0f, 0f, 1f, 1f)

/** Works out the [ArtFit] of an icon whose colours are read through [colorAt] (x, y), as ARGB. */
internal fun artFit(
    width: Int,
    height: Int,
    colorAt: (Int, Int) -> Int,
): ArtFit {
    val alphaAt = { x: Int, y: Int -> colorAt(x, y) ushr 24 }
    if (isFullSquare(width, height, alphaAt)) return ArtFit()
    val plate = cropBox(width, height, PLATE_ALPHA, leave = 0f, alphaAt)
    val covered = covered(width, height, plate ?: Whole, alphaAt)
    if (covered >= PLATE_SHARE) {
        val (color, alike) = edgeColor(width, height, plate ?: Whole, colorAt)
        if (color != null && (alike || covered >= NEARLY_SQUARE)) return ArtFit(plate, fill = color)
    }
    return ArtFit(cropBox(width, height, alphaAt = alphaAt), LOOSE_SHARE)
}

/** The share of [box] that is filled. */
private fun covered(
    width: Int,
    height: Int,
    box: CropBox,
    alphaAt: (Int, Int) -> Int,
): Float {
    val xs = (box.left * width).toInt() until (box.right * width).roundToInt().coerceAtMost(width)
    val ys = (box.top * height).toInt() until (box.bottom * height).roundToInt().coerceAtMost(height)
    var filled = 0
    for (y in ys) for (x in xs) if (alphaAt(x, y) > PLATE_ALPHA) filled++
    return filled.toFloat() / (xs.count() * ys.count()).coerceAtLeast(1)
}

/**
 * The colour just inside the edge of what [box] holds, read inwards from [EDGE_POINTS] places round
 * it, and whether nearly all of them agree on it. Null when there is no edge to read.
 */
private fun edgeColor(
    width: Int,
    height: Int,
    box: CropBox,
    colorAt: (Int, Int) -> Int,
): Pair<Int?, Boolean> {
    val cx = (box.left + box.right) / 2f * width
    val cy = (box.top + box.bottom) / 2f * height
    val reach = maxOf(box.right - box.left, box.bottom - box.top) * maxOf(width, height)
    val found = ArrayList<Int>(EDGE_POINTS)
    repeat(EDGE_POINTS) { i ->
        val angle = 2.0 * Math.PI * i / EDGE_POINTS
        var r = reach * 0.71f

        fun at(r: Float): Int? {
            val x = (cx + cos(angle) * r).toInt()
            val y = (cy + sin(angle) * r).toInt()
            return if (x in 0 until width && y in 0 until height) colorAt(x, y) else null
        }
        while (r > 0f && (at(r)?.ushr(24) ?: 0) <= FILLED_ALPHA) r -= 1f
        at(r - reach * EDGE_STEP)?.takeIf { it ushr 24 > FILLED_ALPHA }?.let { found += it }
    }
    if (found.isEmpty()) return null to false

    fun middle(shift: Int) = found.map { (it ushr shift) and 0xFF }.sorted()[found.size / 2]
    val color = (0xFF shl 24) or (middle(16) shl 16) or (middle(8) shl 8) or middle(0)
    val alike =
        found.count { seen ->
            intArrayOf(16, 8, 0).all { abs(((seen ushr it) and 0xFF) - ((color ushr it) and 0xFF)) <= SAME_COLOR }
        }
    return color to (alike >= found.size * SAME_SHARE)
}

/** A copy of [bitmap] that pixels can be read from; null when a hardware bitmap cannot be copied. */
private fun readableCopy(bitmap: Bitmap): Bitmap? =
    if (bitmap.config == Bitmap.Config.HARDWARE) {
        runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    } else {
        bitmap
    }

/**
 * [bitmap] as a square ready for [AppIconShape], or for a circle when [round], see the note at the top of this file. The same
 * bitmap when it is one already, or when its pixels cannot be read. Slow: call it off the main thread.
 */
internal fun squareArt(
    bitmap: Bitmap,
    round: Boolean = false,
): Bitmap {
    val source = readableCopy(bitmap) ?: return bitmap
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    val fit =
        artFit(w, h) { x, y -> pixels[y * w + x] }
            .let { if (round && it.share == LOOSE_SHARE) it.copy(share = LOOSE_SHARE_ROUND) else it }
    if (fit == ArtFit()) return bitmap
    val side = minOf(w, h)
    val box = fit.crop ?: Whole
    val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    fit.fill?.let(canvas::drawColor)
    val edge = side * (1f - fit.share) / 2f
    val from =
        android.graphics.Rect(
            (box.left * w).roundToInt(),
            (box.top * h).roundToInt(),
            (box.right * w).roundToInt(),
            (box.bottom * h).roundToInt(),
        )
    canvas.drawBitmap(source, from, RectF(edge, edge, side - edge, side - edge), Paint(Paint.FILTER_BITMAP_FLAG))
    if (source !== bitmap) source.recycle()
    return out
}

/** Makes an icon square as Coil decodes it. The key is constant: the request's own carries the address. */
internal object SquareArt : Transformation {
    override val cacheKey: String = "icon-square-1"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap = squareArt(input)
}

/** [SquareArt] for an icon drawn in a circle: loose artwork is set smaller, so its corners are not cut. */
internal object RoundArt : Transformation {
    override val cacheKey: String = "icon-round-1"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap = squareArt(input, round = true)
}
