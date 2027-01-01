package com.eazyverse.testtrack.ui

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CirclePlay
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.HowToPart
import com.eazyverse.testtrack.domain.HowToVideo
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.HowToWatch
import mkit.ui.InlineIconText
import mkit.ui.Kit
import mkit.ui.SectionHeading

private val RowShape = RoundedCornerShape(16.dp)
private val PictureShape = RoundedCornerShape(10.dp)
private val StepSize = 24.dp
private const val GROW_CAP = 1.3f
private const val OFF = 0.45f

/** How to use, from the You page: every topic (HowToTopics.kt) under its heading. */
@Composable
fun HowToScreen(
    onBack: () -> Unit,
    onTopic: (String) -> Unit,
) {
    val video = remember { HowToWatch.video() }
    HowToBody(video, onTopic = { onTopic(it.id) }, onBack = onBack)
}

/** One topic by its [HowToTopic.id]. One that is no longer here goes straight back. */
@Composable
fun HowToTopicScreen(
    topic: String,
    onBack: () -> Unit,
) {
    val shown = HowToTopic.of(topic)
    if (shown == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val video = remember { HowToWatch.video() }
    val changes = remember { HowToWatch.onlineChanges(context) }
    val online by changes.collectAsState(remember { HowToWatch.online(context) })
    HowToTopicBody(shown, video.parts[shown.id], online, onWatch = { watch(context, video.link(it)) }, onBack = onBack)
}

/** The list drawn from plain values. */
@Composable
internal fun HowToBody(
    video: HowToVideo,
    onTopic: (HowToTopic) -> Unit,
    onBack: () -> Unit,
) {
    HowToPage(tr(R.string.howto_title), onBack) { page ->
        BoxWithConstraints(page) {
            val side = max(Gutter, (maxWidth - PageMax) / 2 + Gutter)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = Gutter + dockRoom()),
            ) {
                HowToGroup.entries.forEachIndexed { i, group ->
                    item(key = group.name, contentType = "heading") { SectionHeading(tr(group.title), first = i == 0) }
                    val topics = HowToTopic.entries.filter { it.group == group }
                    topics.forEach { topic ->
                        item(key = topic.id, contentType = "topic") {
                            Box(Modifier.padding(bottom = if (topic == topics.last()) 0.dp else 8.dp)) {
                                TopicRow(topic, video.parts[topic.id]) { onTopic(topic) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One topic's page drawn from plain values: the video, where [part] gives it one, the steps, then what to know. */
@Composable
internal fun HowToTopicBody(
    topic: HowToTopic,
    part: HowToPart?,
    online: Boolean,
    onWatch: (HowToPart) -> Unit,
    onBack: () -> Unit,
) {
    HowToPage(tr(topic.title), onBack) { page ->
        Column(
            page
                .verticalScroll(rememberScrollState())
                .setupWidth()
                .padding(start = Gutter, end = Gutter, top = 8.dp, bottom = Gutter + dockRoom()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (part != null) WatchCard(topic, part, online) { onWatch(part) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                topic.steps.forEachIndexed { i, step -> StepLine(i + 1, step.words(strongInk())) }
            }
            if (topic.notes.isNotEmpty()) Notes(topic.notes)
        }
    }
}

@Composable
private fun HowToPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PageBar(title, onBack) },
    ) { padding -> content(Modifier.fillMaxSize().padding(padding)) }
}

@Composable
private fun TopicRow(
    topic: HowToTopic,
    part: HowToPart?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .tileFrame(RowShape, onClick = onClick, role = Role.Button)
            .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Lead(
            picture = topic.picture.takeIf { topic.glyph == null },
            glyph = topic.glyph,
            length = part?.clock,
            width = 80.dp,
            height = 48.dp,
            scale = EndHalf,
            at = EndHalfAt,
        )
        Text(tr(topic.title), Modifier.weight(1f), style = TextStyles.SettingTitle, color = Tt.colors.text)
        Icon(Lucide.ChevronRight.mirrored(), null, Modifier.size(20.dp), tint = Kit.colors.sub)
    }
}

/**
 * The whole card opens the video, and is the one thing a screen reader finds on it. With no connection
 * it says so and cannot be tapped. Where the words do not fit beside the picture they go under it.
 */
@Composable
private fun WatchCard(
    topic: HowToTopic,
    part: HowToPart,
    online: Boolean,
    onWatch: () -> Unit,
) {
    val t = Tt.colors
    val watch = tr(R.string.howto_watch)
    val faded = if (online) Modifier else Modifier.alpha(OFF)
    FlowRow(
        Modifier
            .fillMaxWidth()
            .tileFrame(RowShape, onClick = onWatch.takeIf { online }, role = Role.Button)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Lead(
            picture = topic.picture,
            glyph = topic.glyph ?: Lucide.CirclePlay,
            length = part.clock,
            width = 135.dp,
            height = 76.dp,
            modifier = faded,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (online) {
                InlineIconText(tr(R.string.howto_voices), Lucide.Languages, TextStyles.SettingLine, t.text3, iconTint = t.text3)
            } else {
                val line = TextStyles.SettingLine.copy(fontWeight = FontWeight.SemiBold)
                InlineIconText(tr(R.string.howto_offline), Lucide.WifiOff, line, t.warn, iconTint = t.warn)
            }
            Box(faded.clearAndSetSemantics { text = AnnotatedString(watch) }) {
                RowPill(
                    watch,
                    PillKind.SOLID,
                    leading = Lucide.Play,
                    leadingSize = 14.dp * grow(),
                    touchTarget = false,
                    enabled = false,
                    onClick = {},
                )
            }
        }
    }
}

/**
 * A topic's picture, or [glyph] on the tile's colour where it has none, with how long its video runs
 * in the corner when it has one. It grows a little with the font, so the length stays small on it.
 */
@Composable
private fun Lead(
    @DrawableRes picture: Int?,
    glyph: ImageVector?,
    length: String?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    at: Alignment = Alignment.Center,
) {
    val t = Tt.colors
    val grow = grow()
    Box(
        modifier.size(width * grow, height * grow).clip(PictureShape).background(t.tile),
        contentAlignment = Alignment.Center,
    ) {
        if (picture != null) {
            Image(painterResource(picture), null, Modifier.matchParentSize(), alignment = at, contentScale = scale)
        } else if (glyph != null) {
            // Clear of the length, which has the corner.
            val clear = if (length == null) Modifier else Modifier.absoluteOffset(x = -5.dp * grow, y = -6.dp * grow)
            Icon(glyph, null, clear.size(22.dp * grow), tint = t.tileInk)
        }
        if (length != null) LengthChip(length, Modifier.align(AbsoluteAlignment.BottomRight).absolutePadding(right = 4.dp, bottom = 4.dp))
    }
}

/** How long a video runs, over its picture's corner as a player shows it. */
@Composable
private fun LengthChip(
    length: String,
    modifier: Modifier,
) {
    val t = Tt.colors
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, grow())) {
        Text(
            length,
            modifier.background(t.photoScrim, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            style = TextStyles.VideoLength,
            color = t.onPhoto,
        )
    }
}

/** A step: its number in a round on the first line, the words beside it. */
@Composable
private fun StepLine(
    number: Int,
    words: AnnotatedString,
) {
    val style = TextStyles.BodyLine
    val line = with(LocalDensity.current) { style.lineOf(words).toDp() }
    val round = StepSize * grow()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(round, max(round, line)), contentAlignment = Alignment.Center) { StepCircle(number, StepSize) }
        // A round taller than the line has the line brought down to its middle.
        Text(words, Modifier.weight(1f).padding(top = max(0.dp, (round - line) / 2)), style = style, color = Tt.colors.text)
    }
}

@Composable
private fun Notes(notes: List<HowToNote>) {
    val t = Tt.colors
    Column(
        Modifier
            .fillMaxWidth()
            .tileFrame(fill = t.glass)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        notes.forEach { note ->
            val style = if (note.warn) TextStyles.DialogBody.copy(fontWeight = FontWeight.SemiBold) else TextStyles.DialogBody
            InlineIconText(
                note.line.words(strongInk()),
                note.icon,
                style,
                if (note.warn) t.warn else t.text2,
                iconTint = if (note.warn) t.warn else t.tileInk,
            )
        }
    }
}

/** How much a picture or an icon grows with the font. */
@Composable
private fun grow(): Float = LocalDensity.current.fontScale.coerceIn(1f, GROW_CAP)

/** The picture's end half, where it shows the screen; its start half is a title too small to read in a row. */
private object EndHalf : ContentScale {
    override fun computeScaleFactor(
        srcSize: Size,
        dstSize: Size,
    ): ScaleFactor = (dstSize.width * 2 / srcSize.width).let { ScaleFactor(it, it) }
}

/** The video's pictures read left to right in every language, so their end is always the right. */
private val EndHalfAt = BiasAbsoluteAlignment(1f, -0.8f)

/** Opens [link] in YouTube or a browser. A Bangla reader is told where that voice is, as YouTube starts in English. */
private fun watch(
    context: Context,
    link: String,
) {
    val locales = context.resources.configuration.locales
    val bangla = (0 until locales.size()).any { locales[it].language == "bn" }
    if (openUrl(context, link) && bangla) Toast.makeText(context, tr(R.string.howto_bangla_hint), Toast.LENGTH_LONG).show()
}

@Preview(widthDp = 360, heightDp = 800)
@Preview(widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
private fun HowToPreview() {
    TestTrackTheme { HowToBody(HowToVideo.Default, onTopic = {}, onBack = {}) }
}

@Preview(widthDp = 360, heightDp = 800)
@Preview(widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
private fun HowToTopicPreview() {
    val topic = HowToTopic.JOIN_GROUP
    TestTrackTheme {
        HowToTopicBody(topic, HowToVideo.Default.parts[topic.id], online = true, onWatch = {}, onBack = {})
    }
}
