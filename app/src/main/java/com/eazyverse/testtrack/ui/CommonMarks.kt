package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.ui.theme.Tt
import androidx.compose.foundation.Image as ComposeImage

// ---- marks -------------------------------------------------------------------------------

/**
 * A launcher icon, or a lettered tile when the app is not installed.
 *
 * This is the single biggest thing separating a list of apps from a list of strings, and it costs
 * nothing: the launcher `<queries>` filter is already declared for the install streak, and an app
 * with a launcher icon to draw is by definition one that filter can see.
 */
@Composable
fun AppIcon(
    pkg: String,
    label: String,
    size: Dp = 44.dp,
    /**
     * Overrides the square. A row that sets its own height wants the icon to match whatever the
     * text beside it came out at, and [size] is then only the corner radius it is rounded by.
     */
    modifier: Modifier = Modifier.size(size),
    outline: Color = Color.Unspecified,
    /** Drawn when the app is not on the phone; the grey lettered square when not given. */
    fallback: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    // The revision is a key here too. An app that was absent has no icon, and without this the row
    // stays a grey placeholder for the rest of the session after it is installed.
    val revision = IconLoader.revision
    // Drawn at the size it is shown, so a list of rows holds small pictures rather than the
    // launcher's full-size ones.
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    // Decoded and measured off the main thread: the lettered square stands in until it is ready,
    // and one seen before comes straight from memory. What is showing stays until the new answer
    // is in, so a redraw of the list never flashes every icon back to its letter.
    var icon by remember(pkg) { mutableStateOf(IconLoader.cachedIcon(pkg, px)) }
    LaunchedEffect(pkg, revision, px) {
        icon = IconLoader.cachedIcon(pkg, px) ?: IconLoader.icon(context, pkg, px)
    }
    val shape = RoundedCornerShape(size * 0.3f)

    val loaded = icon
    if (loaded != null) {
        // A launcher icon that is already round or shaped keeps its own edge; a full square gets ours.
        // One with a wide transparent border was cut down to its artwork so it fills the slot.
        val fit = loaded.fit
        ComposeImage(
            bitmap = loaded.image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.appIconOutline(outline, fit.contour).then(if (fit.fullSquare) Modifier.clip(shape) else Modifier),
        )
    } else if (fallback != null) {
        fallback()
    } else {
        Box(
            modifier.appIconOutline(outline).clip(shape).background(Status.neutralSoft),
            contentAlignment = Alignment.Center,
        ) {
            AppInitial(label, size, Tt.colors.text2)
        }
    }
}

/**
 * The first letter of a name, capitalised, for a face or a tile with no picture: [fallback] when
 * the name is blank, so a disc is never empty.
 */
internal fun initialOf(
    name: String,
    fallback: String = "?",
): String {
    val letter = name.trim().take(1).uppercase()
    return letter.ifEmpty { fallback }
}

/** A tester's initial in a tinted disc: the only stand-in for an avatar we have. */
@Composable
fun Initial(
    letter: String,
    size: Dp = 34.dp,
    /** Larger faces need a larger letter; a row-sized one in an 84dp circle reads as a dot. */
    letterStyle: TextStyle? = null,
) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Tt.colors.tile),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letter,
            style = letterStyle ?: MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Tt.colors.tileInk,
        )
    }
}

/**
 * Somebody's face, or their letter where there is no face.
 *
 * The fallback is not an error state and is not drawn like one. Most accounts will never set a
 * picture, so [Initial] is the ordinary case and this is the exception that improves on it.
 *
 * Decoding is remembered against the encoded string rather than done on every recomposition,
 * because this is drawn in list rows and the string is the only thing that can change it.
 */
@Composable
fun Avatar(
    photo: String,
    letter: String,
    size: Dp = 34.dp,
    loading: Boolean = false,
    letterStyle: TextStyle? = null,
) {
    // Nothing has been fetched yet, so there is no letter to show either: the name it would come
    // from is on the same document as the picture. A shimmer says "coming", where a letter would
    // say "this is who they are" and then change its mind.
    if (loading) {
        Skeleton(width = size, height = size, corner = size / 2)
        return
    }

    // A face kept by address: ours or Google's. Only the old inline base64 faces
    // were drawn here once, so every address-kept face showed as its letter, including one just
    // saved. It shimmers while it loads, and the letter stands in if it cannot be fetched.
    if (photo.startsWith("https://") || photo.startsWith("http://")) {
        SubcomposeAsyncImage(
            model = photo,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
            loading = { Skeleton(size, size, size / 2) },
            error = { Initial(letter, size, letterStyle) },
        )
        return
    }
    // A base64 face is decoded off the main thread: the letter stands in until it is ready.
    var bitmap by remember(photo) { mutableStateOf(IconLoader.cachedFace(photo)) }
    LaunchedEffect(photo) {
        if (bitmap == null) bitmap = IconLoader.face(photo)
    }
    val face = bitmap
    if (face == null) {
        Initial(letter, size, letterStyle)
    } else {
        ComposeImage(
            bitmap = face,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    }
}

/**
 * A [TextButton] enforces Material's ~40dp minimum touch height no matter what contentPadding
 * says, which is too tall for a row meant to hold five or six of these side by side. Built on a
 * plain clickable [Box] instead, the same shape the [reportDetails]-reading "Reported" chip
 * already used, so the padding below is the size it is drawn at. The touch area around it is
 * still 48, as every target's is.
 */
@Composable
fun ActionChip(
    text: String,
    tone: Color,
    background: Color,
    /** Sizes the chip as drawn, such as a shared height for chips side by side. */
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .then(modifier)
            .clip(RoundedCornerShape(9.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 14.sp),
            fontWeight = FontWeight.SemiBold,
            color = tone,
            maxLines = labelLines(1),
        )
    }
}
