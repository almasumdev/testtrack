package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Smartphone
import com.eazyverse.testtrack.ui.theme.Tt
import kotlin.math.PI
import kotlin.math.roundToInt
import androidx.compose.foundation.Image as ComposeImage

/*
 * An app's icon, drawn one way everywhere: one outline, one tile for an app with no picture, one
 * empty place, and a few sizes. The row an app stands in is AppRow.
 */

/** How round every app icon is, as a share of its side: Google Play's own corner. */
private const val CORNER = 0.3f

/** The one outline of every app icon, at every size. */
internal val AppIconShape = RoundedCornerShape((CORNER * 100).toInt())

/** The corner a loading block takes where an icon [size] wide is about to be. */
internal fun appIconCorner(size: Dp): Dp = size * CORNER

/** How big an app's icon is, by where it stands. A strip's icons are measured, up to [Strip]. */
internal object AppIconSize {
    /** Beside one line of words: the foot of a crew's card, a step in a dialog. */
    val Line = 28.dp

    /** One of a crew's apps on its card, at most; on most phones a line of them fills the card first. See [CrewAppIconStrip]. */
    val Strip = 44.dp

    /** Beside the title of a sheet or a dialog. */
    val Head = 44.dp

    /** In a row or at the head of a card or page. See [rowIconSize]. */
    val Row = 52.dp

    /** At the top of an app's own page. */
    val Hero = 88.dp
}

/** The most a row's icon grows with the text, so the words beside it keep their room. */
private const val ICON_GROWTH = 1.3f

/** [size], a row's app icon unless given, grown with the text beside it up to 1.3 times, so the words stay no taller than it. */
@Composable
internal fun rowIconSize(size: Dp = AppIconSize.Row): Dp = size * LocalDensity.current.fontScale.coerceIn(1f, ICON_GROWTH)

/**
 * The app's icon: the one on this phone, else Play's, else its lettered tile. The phone's comes
 * first because it is the picture every other screen draws for this app, wherever its owner is.
 */
@Composable
internal fun AppMark(
    pkg: String,
    name: String,
    icon: String,
    size: Dp = AppIconSize.Head,
    /**
     * The owner's own screens: the icon chosen for the app wins over the copy on this phone, or an
     * owner who sets a picture keeps seeing the old icon and thinks it did not take. The installed
     * one still shows while the chosen one loads, and stands in if it cannot.
     */
    ownIcon: Boolean = false,
    /** [CircleShape] in the controls that float over other apps, where every part is a circle. */
    outline: Shape = AppIconShape,
) {
    val tile = @Composable { AppTile(name, size, outline) }
    val fetched =
        @Composable { otherwise: @Composable () -> Unit ->
            val corner = if (outline == CircleShape) size / 2 else appIconCorner(size)
            FetchedIcon(icon, size, outline, loading = { Skeleton(size, size, corner) }, error = otherwise)
        }
    when {
        icon.isBlank() -> PhoneIcon(pkg, size, outline, tile)
        ownIcon -> fetched { PhoneIcon(pkg, size, outline, tile) }
        else -> PhoneIcon(pkg, size, outline) { fetched(tile) }
    }
}

/**
 * The icon of an app on this phone, or [otherwise] when it is not here.
 *
 * Decoded and squared off the main thread: [otherwise] stands in until it is ready, and one seen
 * before comes straight from memory. What is showing stays until the new answer is in, so a redraw
 * of the list never flashes every icon back to its letter.
 */
@Composable
private fun PhoneIcon(
    pkg: String,
    size: Dp,
    outline: Shape,
    otherwise: @Composable () -> Unit,
) {
    if (pkg.isBlank()) {
        otherwise()
        return
    }
    val context = LocalContext.current
    // The revision is a key here too. An app that was absent has no icon, and without this the row
    // stays a placeholder for the rest of the session after it is installed.
    val revision = IconLoader.revision
    // Drawn at the size it is shown, so a list of rows holds small pictures rather than the
    // launcher's full-size ones.
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    val round = outline == CircleShape
    var image by remember(pkg) { mutableStateOf(IconLoader.cachedIcon(pkg, px, round)) }
    LaunchedEffect(pkg, revision, px, round) {
        image = IconLoader.cachedIcon(pkg, px, round) ?: IconLoader.icon(context, pkg, px, round)
    }
    val loaded = image
    if (loaded == null) {
        otherwise()
    } else {
        ComposeImage(loaded, null, Modifier.appIcon(size, outline), contentScale = ContentScale.Crop)
    }
}

/** An icon fetched by address, with the caller's own [loading] and [error] in its place. */
@Composable
private fun FetchedIcon(
    model: String,
    size: Dp,
    outline: Shape,
    loading: @Composable () -> Unit,
    error: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var phase by remember(model) { mutableIntStateOf(LOADING) }
    // Hardware bitmaps cannot be read, so this request opts out of them.
    val request =
        remember(model, outline) {
            ImageRequest
                .Builder(context)
                .data(model)
                .allowHardware(false)
                .size(DECODE_SIZE)
                .transformations(if (outline == CircleShape) RoundArt else SquareArt)
                .build()
        }
    Box(Modifier.size(size)) {
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier =
                Modifier
                    .size(size)
                    .clip(outline)
                    .then(if (phase == LOADED) Modifier.background(Tt.colors.tile).iconEdge(outline) else Modifier),
            onLoading = { phase = LOADING },
            onError = { phase = FAILED },
            onSuccess = { phase = LOADED },
        )
        when (phase) {
            LOADING -> loading()
            FAILED -> error()
        }
    }
}

private const val LOADING = 0
private const val LOADED = 1
private const val FAILED = 2

/** The one outline, with the quiet plate that shows behind artwork which does not fill its square. */
@Composable
private fun Modifier.appIcon(
    size: Dp,
    outline: Shape = AppIconShape,
): Modifier = size(size).clip(outline).background(Tt.colors.tile).iconEdge(outline)

/**
 * The hairline inside every app icon's outline, over the artwork, so a white icon on a pale card still
 * has its shape. Twice as wide on a circle, which stands on the glass of a floating control.
 */
@Composable
internal fun Modifier.iconEdge(outline: Shape = AppIconShape): Modifier =
    border(if (outline == CircleShape) 1.dp else 0.5.dp, Tt.colors.ring, outline)

/**
 * An app with no icon to show: its letter on a colour of its own. One whose name is not known
 * either, such as an app in a crew seen from outside, has a phone on the quiet plate instead.
 */
@Composable
fun AppTile(
    name: String,
    size: Dp = AppIconSize.Head,
    outline: Shape = AppIconShape,
) {
    if (name.isBlank()) {
        Box(Modifier.appIcon(size, outline), contentAlignment = Alignment.Center) {
            Icon(Lucide.Smartphone, null, Modifier.fillMaxSize(0.56f), tint = Tt.colors.tileInk)
        }
        return
    }
    val (fill, ink) = Tt.colors.nameTile((name.hashCode().rem(360) + 360).rem(360).toFloat())
    Box(
        Modifier
            .size(size)
            .clip(outline)
            .background(fill)
            .iconEdge(outline),
        contentAlignment = Alignment.Center,
    ) {
        AppInitial(name, size, ink)
    }
}

/** A [mark] on the quiet plate, in an app icon's shape and [size]: a row among apps that is not one. */
@Composable
internal fun RowMarkTile(
    mark: ImageVector,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.appIcon(size), contentAlignment = Alignment.Center) {
        Icon(mark, null, Modifier.fillMaxSize(0.46f), tint = Tt.colors.tileInk)
    }
}

/** A dash with the gap after it, in dashes. */
private const val DASH_AND_GAP = 1.75f

/**
 * A place no app has taken: the icon's outline in dashes, like a space marked out on the floor. A
 * faint filled square is what a loading block looks like, so a crew with free places read as one
 * still loading. [next] is the one the next app would take, with a plus so it reads as an
 * invitation rather than a gap.
 *
 * The line and the dashes follow [size] as the corner does, so a place looks the same beside an icon
 * of any size. The line is whole pixels, and the dashes come out even all the way round.
 */
@Composable
internal fun FreeAppPlace(
    size: Dp,
    next: Boolean = false,
) {
    val tone = Tt.colors.accentInk
    Box(
        Modifier.size(size).drawBehind {
            val stroke = (size * 0.055f).coerceIn(1.dp, 1.5.dp).roundToPx().toFloat()
            val side = this.size.width - stroke
            val corner = this.size.width * CORNER - stroke / 2f
            val round = 4f * side - (8f - 2f * PI.toFloat()) * corner
            // A multiple of four, so every side and every corner gets the same dashes.
            val dashes = (round / ((size * 0.14f).coerceIn(2.5.dp, 4.dp).toPx() * DASH_AND_GAP) / 4f).roundToInt().coerceAtLeast(1) * 4
            val dash = round / dashes / DASH_AND_GAP
            drawRoundRect(
                color = tone.copy(alpha = if (next) 0.55f else 0.28f),
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(corner),
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * (DASH_AND_GAP - 1f)))),
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        if (next) Icon(Lucide.Plus, null, Modifier.fillMaxSize(0.42f), tint = tone.copy(alpha = 0.7f))
    }
}
