package com.eazyverse.testtrack.ui

import androidx.compose.ui.graphics.Color.Companion.Black
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The floating controls' signs, solid and of one weight, on a 24 grid. Black placeholder paint: `Icon` tints them, so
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

    private val CameraPath by lazy {
        PathParser()
            .parsePathString(
                "M9.3 3.4h5.4a2.6 2.6 0 0 1 2.2 1.2l1 1.6h1.7A3.4 3.4 0 0 1 23 9.6v7.6a3.4 3.4 0 0 1-3.4 3.4H4.4" +
                    "A3.4 3.4 0 0 1 1 17.2V9.6a3.4 3.4 0 0 1 3.4-3.4h1.7l1-1.6a2.6 2.6 0 0 1 2.2-1.2Z" +
                    "M12 8.6a4.5 4.5 0 1 0 0 9a4.5 4.5 0 0 0 0-9Z",
            ).toNodes()
    }

    private fun sign(
        name: String,
        draw: ImageVector.Builder.() -> Unit,
    ) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(draw).build()

    private fun ImageVector.Builder.camera() = addPath(CameraPath, pathFillType = PathFillType.EvenOdd, fill = SolidColor(Black))

    private fun ImageVector.Builder.line(
        path: String,
        width: Float,
    ) = addPath(
        PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )

    /** A camera in one shape, its lens cut out. */
    val Camera: ImageVector by lazy { sign("DockCamera") { camera() } }

    /** The camera struck out, with room on both sides of the line: no picture came out. */
    val NoPicture: ImageVector by lazy {
        sign("DockNoPicture") {
            listOf("M5 0H24V19Z", "M0 5V24H19Z").forEach { half ->
                addGroup(clipPathData = PathParser().parsePathString(half).toNodes())
                camera()
                clearGroup()
            }
            line("M3 3l18 18", 2.6f)
        }
    }

    /** An arrow running back round: take the picture again. */
    val Again: ImageVector by lazy {
        sign("DockAgain") {
            line("M12.5 6a7.2 7.2 0 1 1-7.2 7.2", 3f)
            addPath(
                PathParser().parsePathString("M12.6 1.9v8.2L7.6 6z").toNodes(),
                fill = SolidColor(Black),
                stroke = SolidColor(Black),
                strokeLineWidth = 1.4f,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }

    val Check: ImageVector by lazy { sign("DockCheck") { line("M4.8 12.6l4.8 4.8L19.2 7.2", 3.4f) } }
}
