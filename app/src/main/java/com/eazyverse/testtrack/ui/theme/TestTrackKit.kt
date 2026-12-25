package com.eazyverse.testtrack.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import mkit.ui.KitColors
import mkit.ui.KitStrings
import mkit.ui.KitTheme

/*
 * TestTrack's bridge to the shared UI kit (mkit.ui, synced into app/src/main/java/mkit/ui by
 * `mkit ui sync`; never edit that folder here). The kit reads these colours, words and Barlow
 * through Kit.colors, Kit.strings and Kit.type. No colour is decided here: each is a role from
 * [TtTokens].
 */

/**
 * The tokens as the kit names them. A card has the page's own colour and a hairline, as every tile in
 * this app does, so the page, the cards and the bar are one ground.
 */
internal fun TtTokens.kitColors(): KitColors =
    KitColors(
        page = bg,
        card = bg,
        edge = cardLine,
        ink = text,
        // The quiet ink of each theme that still reads at 12.5sp on the page (4.5:1 or more).
        sub = if (isDark) text3 else text4,
        primary = accent,
        onPrimary = onAccent,
        primaryInk = leafAccent,
        wash = tile,
        tileGlyph = tileInk,
        outline = glassBorderStrong,
        surfaceVariant = glass2,
        ok = ok,
        okWash = okBg,
        warn = warn,
        warnWash = warnBg,
        error = bad,
        onError = onBad,
        barLifted = bg,
        scrim = scrim,
        dark = isDark,
    )

/** Both sets, for the theme card, which draws a small picture of each. */
internal val KitLight = OceanLight.kitColors()
internal val KitDark = OceanDark.kitColors()

/** The few words the kit says itself, made when asked for so they are the current language's. */
private val kitWords: KitStrings
    get() =
        KitStrings(
            back = tr(R.string.common_back),
            close = tr(R.string.common_close),
            star = { trn(R.plurals.you_kit_stars, it) },
        )

/**
 * Gives every screen Kit.colors, Kit.type and Kit.strings. It sits outside the app's own MaterialTheme,
 * so every other screen keeps the app's scheme and type while kit parts read the kit's.
 */
@Composable
internal fun TestTrackKitTheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    // Kept while the language stands: a new set each time would redraw everything under the kit.
    val words = remember(Words.locale) { kitWords }
    KitTheme(
        colors = if (dark) KitDark else KitLight,
        strings = words,
        fontFamily = Barlow,
        content = content,
    )
}
