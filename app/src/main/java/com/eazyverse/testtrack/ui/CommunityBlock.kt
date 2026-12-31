package com.eazyverse.testtrack.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.Kit
import mkit.ui.TapRipple
import mkit.ui.kitText
import mkit.ui.tapArea
import mkit.ui.widestWord

/**
 * The About page's own block, where to talk to people and see the code. It stands under the rating and
 * is set as that is: a centred heading in the same style, one line, and the links centred under it.
 */
@Composable
internal fun ColumnScope.CommunityBlock(
    links: List<CommunityLink>,
    /** One of the links was opened. */
    onOpen: (CommunityLink) -> Unit = {},
) {
    val type = Kit.type
    val title = remember(type) { type.cardTitle.copy(lineHeight = 22.sp).kitText() }
    val line = remember(type) { type.dialogBody.copy(lineHeight = 20.sp).kitText() }
    Text(
        tr(R.string.you_community_title),
        Modifier.semantics { heading() },
        style = title,
        color = Kit.colors.ink,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Text(communityLine(links), style = line, color = Kit.colors.sub, textAlign = TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    CommunityGrid(links, onOpen)
}

/**
 * The links, four across or all of fewer, a short last row centred. Large text takes fewer across, so the longest word
 * of a name still fits its cell whole, and never a number that leaves one link alone on the last row
 * (four links go two and two). A wide window keeps the cells [WidestCell], together in the middle.
 */
@Composable
internal fun CommunityGrid(
    links: List<CommunityLink>,
    onOpen: (CommunityLink) -> Unit = {},
) {
    val type = Kit.type
    val style = remember(type) { type.subtitle.copy(fontWeight = FontWeight.SemiBold, lineHeight = 16.sp).kitText() }
    val measurer = rememberTextMeasurer()
    val word = with(LocalDensity.current) { measurer.widestWord(links.map { it.label }, style).toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        fun cell(across: Int): Dp = (maxWidth - CellGap * (across - 1)) / across
        val across = (minOf(ACROSS, links.size) downTo 2).firstOrNull { cell(it) >= word && links.size % it != 1 } ?: 1
        val width = cell(across).coerceAtMost(max(WidestCell, word))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            links.chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(CellGap, Alignment.CenterHorizontally)) {
                    row.forEach { link ->
                        CommunityCell(link, Modifier.width(width), onOpen = { onOpen(link) }) { name ->
                            Text(name, style = style, color = Tt.colors.text2, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One link: a tile of the neutral surface with the brand's mark on it, and its [name] under it. The
 * whole cell takes the tap and the tile shows the press. A mark keeps its own colours, so it is drawn
 * with an [Image]; only the one-colour [CommunityLink.tintWithInk] mark takes the page's text ink.
 */
@Composable
private fun CommunityCell(
    link: CommunityLink,
    modifier: Modifier,
    onOpen: () -> Unit,
    name: @Composable (String) -> Unit,
) {
    val context = LocalContext.current
    val t = Tt.colors
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.tapArea(source) {
            openUrl(context, link.url)
            onOpen()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).background(t.sheet, TileShape).border(1.dp, t.cardLine, TileShape),
            contentAlignment = Alignment.Center,
        ) {
            val mark = Modifier.size(28.dp)
            if (link.logo != null) {
                Image(painterResource(link.logo), null, mark, colorFilter = if (link.tintWithInk) ColorFilter.tint(t.text) else null)
            } else if (link.vector != null) {
                Icon(link.vector, null, mark, tint = t.accentInk)
            }
            TapRipple(source, TileShape)
        }
        Spacer(Modifier.height(8.dp))
        name(link.label)
    }
}

private const val ACROSS = 4
private val CellGap = 8.dp
private val WidestCell = 96.dp
private val TileShape = RoundedCornerShape(16.dp)
