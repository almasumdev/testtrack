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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.eazyverse.testtrack.ui.theme.Tt
import androidx.compose.foundation.Image as ComposeImage

// ---- marks -------------------------------------------------------------------------------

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
            textAlign = TextAlign.Center,
        )
    }
}
