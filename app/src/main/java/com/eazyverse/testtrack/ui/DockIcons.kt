package com.eazyverse.testtrack.ui

import androidx.compose.ui.graphics.Color.Companion.Black
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The dock's Play and Pause glyphs, on a 24 grid. Black placeholder paint: `Icon` tints them, so
 * they take the button's ink colour like every other dock glyph.
 */
object DockIcons {
    /** A solid triangle whose corners the round stroke softens. */
    val Play: ImageVector by lazy {
        ImageVector
            .Builder("DockPlay", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString("M7 4.5v15l12.5-7.5z").toNodes(),
                fill = SolidColor(Black),
                stroke = SolidColor(Black),
                strokeLineWidth = 2.5f,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
    }

    /** Two filled bars with rounded corners. */
    val Pause: ImageVector by lazy {
        ImageVector
            .Builder("DockPause", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser()
                    .parsePathString(
                        "M7.5 5h1A1.5 1.5 0 0 1 10 6.5v11A1.5 1.5 0 0 1 8.5 19h-1A1.5 1.5 0 0 1 6 17.5v-11A1.5 1.5 0 0 1 7.5 5z" +
                            "M15.5 5h1A1.5 1.5 0 0 1 18 6.5v11A1.5 1.5 0 0 1 16.5 19h-1A1.5 1.5 0 0 1 14 17.5v-11A1.5 1.5 0 0 1 15.5 5z",
                    ).toNodes(),
                fill = SolidColor(Black),
            ).build()
    }
}
