package com.eazyverse.testtrack.ui.theme

import androidx.compose.runtime.Composable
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

/** The few words the kit says itself. */
private val Words =
    KitStrings(
        back = "Back",
        close = "Close",
        star = { if (it == 1) "1 star" else "$it stars" },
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
    KitTheme(
        colors = if (dark) KitDark else KitLight,
        strings = Words,
        fontFamily = Barlow,
        content = content,
    )
}
