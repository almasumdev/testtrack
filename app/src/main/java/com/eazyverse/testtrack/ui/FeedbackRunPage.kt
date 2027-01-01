package com.eazyverse.testtrack.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/*
 * What a feedback run came to, shown after its last app or when it stopped early: how many pictures
 * are in, what is still to do, and the pictures themselves. See docs/design/feedback-run.
 */

/** Where one app of the run stands. */
internal enum class FeedbackStand { SENT, GOING, FAILED, LEFT, NOT_INSTALLED }

internal data class FeedbackResult(
    val stop: FeedbackStop,
    val stand: FeedbackStand,
    /** Its picture on this phone, while there is one. */
    val picture: Uri? = null,
)

/** The page's numbers, from where each app stands. */
internal class FeedbackResults(
    val all: List<FeedbackResult>,
    /** The run stopped before its last app, so what is left is carried on with rather than listed. */
    val cut: Boolean,
) {
    val sent = all.count { it.stand == FeedbackStand.SENT }
    val going = all.count { it.stand == FeedbackStand.GOING }
    val failed = all.filter { it.stand == FeedbackStand.FAILED }
    val left = all.filter { it.stand == FeedbackStand.LEFT }
    val pictures = all.filter { it.stand == FeedbackStand.SENT || it.stand == FeedbackStand.GOING }
    val done get() = sent == all.size
    val carriesOn get() = cut && left.isNotEmpty()
    val todo = failed + (if (carriesOn) emptyList() else left) + all.filter { it.stand == FeedbackStand.NOT_INSTALLED }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedbackRunBody(
    results: FeedbackResults,
    onBack: () -> Unit,
    onCarryOn: (List<FeedbackStop>) -> Unit,
    /** One app on its own: its feedback was not done, or its picture is taken again. */
    onWrite: (FeedbackStop) -> Unit,
    onRetry: (List<FeedbackStop>) -> Unit,
    onInstall: (FeedbackStop) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 4
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PageBar(tr(R.string.cpage_feedback_title), onBack) },
        bottomBar = {
            Box(
                Modifier.fillMaxWidth().snackFloor().padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                val wide = Modifier.widthIn(max = PageMax)
                if (results.carriesOn) {
                    Primary(trn(R.plurals.frun_end_on, results.left.size), wide) { onCarryOn(results.left.map { it.stop }) }
                } else {
                    Primary(tr(R.string.cpage_back_to_crew), wide, onClick = onBack)
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = PageMax).fillMaxSize(),
                contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 8.dp, bottom = 30.dp),
            ) {
                item("hero") { RunHero(results) }
                if (results.todo.isNotEmpty()) {
                    item("todo") {
                        SectionHeading(
                            tr(R.string.frun_end_todo),
                            count = results.todo.size,
                            top = 20.dp,
                            end =
                                if (results.failed.size > 1) {
                                    {
                                        // Centred on the heading's line, and given no height of its own.
                                        val line = with(LocalDensity.current) { TextStyles.HeadingStyle.lineHeight.toDp() }
                                        Box(Modifier.height(line).wrapContentHeight(unbounded = true)) {
                                            InlineAction(tr(R.string.frun_end_retry_all)) { onRetry(results.failed.map { it.stop }) }
                                        }
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                    itemsIndexed(results.todo, key = { _, it -> it.stop.seatId }) { index, it ->
                        Box(Modifier.animateItem().padding(top = if (index > 0) AppRowGap else 0.dp)) {
                            TodoRow(it, onWrite, onRetry, onInstall)
                        }
                    }
                }
                if (results.pictures.isNotEmpty()) {
                    item("pictures") {
                        SectionHeading(
                            tr(if (results.going > 0) R.string.frun_end_pictures else R.string.frun_end_sent),
                            count = results.pictures.size,
                            top = 20.dp,
                        )
                    }
                    items(results.pictures.chunked(columns), key = { "row-${it.first().stop.seatId}" }) { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { PictureCell(it, Modifier.weight(1f)) { open = it.stop.seatId } }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            FootFade(Modifier.align(Alignment.BottomCenter))
        }
    }
    results.pictures.firstOrNull { it.stop.seatId == open && it.picture != null }?.let { shown ->
        PictureViewer(
            PictureSource.OnPhone(shown.picture.toString()),
            title = shown.stop.label,
            action =
                SnackAction(tr(R.string.frun_take_again)) {
                    open = null
                    onWrite(shown.stop)
                },
            onDismiss = { open = null },
        )
    }
}

@Composable
private fun RunHero(results: FeedbackResults) {
    val total = results.all.size
    CrewHero(
        chip = if (results.done) tr(R.string.frun_end_done) else null,
        tone = Tone.OK,
        icon = Lucide.CircleCheck,
        headline = if (results.done) trn(R.plurals.frun_end_all, total) else tr(R.string.frun_end_some, results.sent, total),
        line =
            when {
                results.done -> tr(R.string.frun_end_check)
                results.carriesOn -> tr(R.string.frun_end_cut)
                results.going > 0 -> trn(R.plurals.frun_end_going, results.going)
                else -> null
            },
        meter = {
            val sent = Status.posted
            val going = Tt.colors.accent.copy(alpha = 0.45f)
            val failed = Tt.colors.warn
            val left = Tt.colors.track
            SegmentMeter(total) { i ->
                when {
                    i < results.sent -> sent
                    i < results.sent + results.going -> going
                    i < results.sent + results.going + results.failed.size -> failed
                    else -> left
                }
            }
        },
    )
}

@Composable
private fun TodoRow(
    result: FeedbackResult,
    onWrite: (FeedbackStop) -> Unit,
    onRetry: (List<FeedbackStop>) -> Unit,
    onInstall: (FeedbackStop) -> Unit,
) {
    val stop = result.stop
    val (note, pill) =
        when (result.stand) {
            FeedbackStand.FAILED ->
                R.string.run_tile_picture_not_sent to AppEnd.Pill(tr(R.string.common_retry)) { onRetry(listOf(stop)) }
            FeedbackStand.NOT_INSTALLED ->
                R.string.run_tile_not_installed to AppEnd.Pill(tr(R.string.common_install)) { onInstall(stop) }
            else -> R.string.frun_end_not_done to AppEnd.Pill(tr(R.string.run_action_write)) { onWrite(stop) }
        }
    AppRow(
        stop.label,
        stop.packageName,
        stop.iconUrl.orEmpty(),
        note = AnnotatedString(tr(note)),
        noteTone = if (result.stand == FeedbackStand.FAILED) Tone.WARN else null,
        end = pill,
    )
}

/** One picture from its top, with its app's name under it. Dimmed, with a spinner, while it goes up. */
@Composable
private fun PictureCell(
    result: FeedbackResult,
    modifier: Modifier,
    onOpen: () -> Unit,
) {
    val t = Tt.colors
    val stop = result.stop
    val going = result.stand == FeedbackStand.GOING
    val said = tr(if (going) R.string.frun_end_picture_going else R.string.frun_end_picture_of, stop.label)
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(PICTURE_SHAPE)
                .clip(RoundedCornerShape(8.dp))
                .then(if (result.picture != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
                .semantics { contentDescription = said },
            contentAlignment = Alignment.Center,
        ) {
            FeedbackPicture(result.picture, null, Modifier.fillMaxSize())
            // The picture is off this phone once it is in: its app stands for it.
            if (result.picture == null) AppMark(stop.packageName, stop.label, stop.iconUrl.orEmpty(), size = 36.dp)
            if (going) {
                Box(Modifier.fillMaxSize().background(t.photoScrim), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = t.onPhoto, strokeWidth = 2.5.dp)
                }
            }
        }
        Text(
            stop.label.isolated(),
            Modifier.padding(top = 5.dp),
            style = TextStyles.SmallNote,
            fontWeight = FontWeight.Medium,
            color = t.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Width over height: the top of a phone's screen, where Play shows the feedback. */
private const val PICTURE_SHAPE = 0.65f

// ------------------------------------------------------------------ previews

@Composable
private fun FeedbackRunSample() {
    val stands =
        List(9) { FeedbackStand.SENT } + listOf(FeedbackStand.GOING, FeedbackStand.FAILED, FeedbackStand.FAILED, FeedbackStand.LEFT)
    val all = stands.mapIndexed { i, it -> FeedbackResult(FeedbackStop("$i", "crew", "Pocket Recipes $i", "com.example.a$i", null), it) }
    FeedbackRunBody(FeedbackResults(all, cut = false), {}, {}, {}, {}, {})
}

@Preview(name = "Feedback run done, 360dp", widthDp = 360, heightDp = 800)
@Preview(name = "Feedback run done, font 1.5", widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
private fun FeedbackRunPreview() = TestTrackTheme(darkTheme = false) { FeedbackRunSample() }

@Preview(name = "Feedback run done, dark", widthDp = 360, heightDp = 800)
@Composable
private fun FeedbackRunDarkPreview() = TestTrackTheme(darkTheme = true) { FeedbackRunSample() }
