package com.eazyverse.testtrack.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import java.util.IdentityHashMap

/** Each icon's turning twin, made once. By instance: comparing two drawings means walking both. */
private val twins = IdentityHashMap<ImageVector, ImageVector>()

/**
 * This icon turned round where the page runs right to left, for one that points along the reading
 * direction: a chevron, an arrow to the next step, reply, send, sign in and out, lines of text.
 * Lucide's icons never turn by themselves (none of them sets autoMirror). Left to right it is
 * drawn as it always was. Not for clocks, checks, play and pause, or a brand's mark.
 */
internal fun ImageVector.mirrored(): ImageVector =
    if (autoMirror) this else synchronized(twins) { twins.getOrPut(this) { turning() } }

private fun ImageVector.turning(): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = defaultWidth,
            defaultHeight = defaultHeight,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            tintColor = tintColor,
            tintBlendMode = tintBlendMode,
            autoMirror = true,
        ).apply { copyOf(root) }
        .build()

/** The paths and groups inside [group], as they are. */
private fun ImageVector.Builder.copyOf(group: VectorGroup) {
    group.forEach { node ->
        when (node) {
            is VectorPath ->
                addPath(
                    pathData = node.pathData,
                    pathFillType = node.pathFillType,
                    name = node.name,
                    fill = node.fill,
                    fillAlpha = node.fillAlpha,
                    stroke = node.stroke,
                    strokeAlpha = node.strokeAlpha,
                    strokeLineWidth = node.strokeLineWidth,
                    strokeLineCap = node.strokeLineCap,
                    strokeLineJoin = node.strokeLineJoin,
                    strokeLineMiter = node.strokeLineMiter,
                    trimPathStart = node.trimPathStart,
                    trimPathEnd = node.trimPathEnd,
                    trimPathOffset = node.trimPathOffset,
                )
            is VectorGroup -> {
                addGroup(
                    name = node.name,
                    rotate = node.rotation,
                    pivotX = node.pivotX,
                    pivotY = node.pivotY,
                    scaleX = node.scaleX,
                    scaleY = node.scaleY,
                    translationX = node.translationX,
                    translationY = node.translationY,
                    clipPathData = node.clipPathData,
                )
                copyOf(node)
                clearGroup()
            }
        }
    }
}
