package com.eazyverse.testtrack.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.dateFormat
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AppNights
import com.eazyverse.testtrack.viewmodel.CrewPicturesViewModel
import java.time.Instant
import java.time.ZoneId

/**
 * A crew's testers, from the button in its bar: everybody testing the reader's app, on a running
 * crew and a finished one alike. A line on how tonight (or the run) went, then the grid of every
 * tester's nights, then a tile for each tester with their last three pictures, those out of the
 * run last. A face anywhere opens who it is. What the squares mean is behind the grid's (i).
 *
 * Two answers make it: the crew, for who each member is, and the crew's pictures, for each night.
 * A finished crew's details are cleared a few days after it ends, and the page then says so.
 */
@Composable
fun CrewMembersPage(
    vm: CrewViewModel,
    id: String,
    onBack: () -> Unit,
    pictures: CrewPicturesViewModel = viewModel(),
) {
    val crew = vm.crews.firstOrNull { it.id == id }
    val pruned = crew?.pruned == true
    LaunchedEffect(id, pruned) { if (!pruned) pictures.load(id) }
    CrewMembersBody(
        crew = crew,
        nights = pictures.pictures,
        failed = pictures.failed,
        refused = pictures.refused,
        gone = pruned || pictures.gone,
        onBack = onBack,
        onRetry = { pictures.load(id) },
    )
}

/** The page drawn from plain values, in every state it has. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewMembersBody(
    crew: Crew?,
    nights: AppNights?,
    failed: String?,
    gone: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    now: Instant = Instant.now(),
    /** The server said no to this account, in its words: shown as what it is, never as a bad connection. */
    refused: String? = null,
) {
    val hour24 = DateFormat.is24HourFormat(LocalContext.current)
    var profile by remember { mutableStateOf<CrewTester?>(null) }
    var open by remember { mutableStateOf<NightPicture?>(null) }
    var key by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PageBar(crew?.let { tr(R.string.cpage_members_title, crewShown(it.name)) } ?: tr(R.string.cpage_testers), onBack) },
    ) { padding ->
        val page = Modifier.fillMaxSize().padding(padding)
        when {
            gone ->
                Box(page) {
                    RobotState(
                        Prop.Calendar,
                        instantOf(crew?.detailsUntil)?.let { tr(R.string.cpage_cleared_on, shortDate(it)) } ?: tr(R.string.cpage_cleared),
                        tr(R.string.cpage_members_cleared_body),
                        action = backTo(crew),
                        onAction = onBack,
                        failed = true,
                    )
                }
            nights == null && refused != null ->
                Box(page) {
                    RobotState(
                        Prop.Lock,
                        tr(R.string.cpage_members_refused),
                        refused,
                        action = backTo(crew),
                        onAction = onBack,
                        failed = true,
                    )
                }
            nights == null && failed != null -> Box(page) { RobotOffline(tr(R.string.cpage_members_failed), onRetry = onRetry) }
            crew == null || nights == null -> Box(page) { TestersLoading() }
            else -> {
                val finished = crew.phase == CrewPhase.RECORD
                val testers = remember(crew, nights, now, hour24) { testersOf(nights, crew, now, hour24) }
                val tiles = remember(testers, finished) { tileOrder(testers, finished) }
                val today = if (!finished && crew.day in 1..nights.runDays) crew.day else 0
                LazyColumn(page, contentPadding = PaddingValues(top = 8.dp, bottom = Gutter + dockRoom())) {
                    item {
                        Text(
                            summaryOf(testers, nights, crew, finished),
                            Modifier.padding(horizontal = Gutter),
                            style = TextStyles.ButtonWords,
                            fontWeight = FontWeight.SemiBold,
                            color = Tt.colors.text,
                            maxLines = 2,
                        )
                    }
                    item {
                        Box(Modifier.padding(start = Gutter, end = Gutter, top = 12.dp)) {
                            TrackingGrid(
                                nights,
                                testers,
                                finished = finished,
                                today = today,
                                onFace = { profile = it },
                                onKey = { key = true },
                            )
                        }
                    }
                    // Volunteers under their own heading once there are any; otherwise one list as before.
                    val volunteers = tiles.filter { it.volunteer }
                    val settingUp = if (finished) 0 else crew.settingUp
                    val sections =
                        if (volunteers.isEmpty() && settingUp == 0) {
                            listOf(tr(R.string.cpage_testers) to tiles)
                        } else {
                            listOf(
                                tr(R.string.cpage_members) to tiles.filter { !it.volunteer },
                                tr(R.string.cpage_volunteers) to volunteers,
                            )
                        }
                    sections.forEach { (title, list) ->
                        item { CrewHeading(title, list.size.takeIf { it > 0 }?.toString()) }
                        itemsIndexed(list, key = { _, tester -> tester.id }) { index, tester ->
                            Box(Modifier.padding(horizontal = Gutter).padding(bottom = if (index < list.size - 1) 8.dp else 0.dp)) {
                                TesterTile(tester, onFace = { profile = tester }, onPicture = { open = it })
                            }
                        }
                    }
                    if (settingUp > 0) {
                        item(key = "setting-up") {
                            Box(Modifier.padding(horizontal = Gutter).padding(top = if (volunteers.isEmpty()) 0.dp else 8.dp)) {
                                SettingUpTile(settingUp)
                            }
                        }
                    }
                }
                if (key) SquaresKey(finished, notesOf(testers, crew, finished)) { key = false }
            }
        }
    }
    profile?.let { CrewMemberProfile(it) { profile = null } }
    open?.let {
        PictureViewer(PictureSource.Proof(it.ref), title = nightTitle(it), footnote = nightProves(it, hour24)) { open = null }
    }
}

/** The way out of a page with nothing to show. */
private fun backTo(crew: Crew?): String = crew?.let { tr(R.string.cpage_back_to, crewShown(it.name)) } ?: tr(R.string.cpage_back_to_crew)

/** The line over the grid: how many opened the app tonight, or every night of a finished run. */
private fun summaryOf(
    testers: List<CrewTester>,
    nights: AppNights,
    crew: Crew,
    finished: Boolean,
): String {
    val app = nights.appName.ifBlank { crew.mine?.appName.orEmpty() }
    val stillIn = testers.filter { !it.out }
    return if (finished) {
        val every = stillIn.count { tester -> tester.squares.count { it.counted } >= tester.squares.count { it.owed } }
        if (app.isBlank()) {
            tr(R.string.cpage_summary_every_night_your_app, every, stillIn.size)
        } else {
            tr(R.string.cpage_summary_every_night, every, stillIn.size, app)
        }
    } else {
        val opened = stillIn.count { it.openedTonight }
        if (app.isBlank()) {
            tr(R.string.cpage_summary_tonight_your_app, opened, stillIn.size)
        } else {
            tr(R.string.cpage_summary_tonight, opened, stillIn.size, app)
        }
    }
}

/** A night they owed the app: everything but one not owed or before their first. */
private val Square.owed: Boolean get() = this != Square.NOT_OWED && this != Square.BEFORE

/** The notes under the key: who is still in and what Google needs, and how long pictures are kept. */
private fun notesOf(
    testers: List<CrewTester>,
    crew: Crew,
    finished: Boolean,
): List<Pair<ImageVector, String>> {
    if (finished) {
        val until = instantOf(crew.detailsUntil)?.let { weekdayDate(it) }
        return listOf(
            Lucide.Clock to
                if (until != null) {
                    tr(R.string.cpage_note_pictures_until, until)
                } else {
                    tr(R.string.cpage_note_pictures)
                },
        )
    }
    val stillIn = testers.count { !it.out }
    val out = testers.size - stillIn
    return listOfNotNull(
        Lucide.Users to
            if (out > 0) {
                tr(R.string.cpage_note_in_and_left, stillIn, out, CrewRules.FLOOR)
            } else {
                tr(R.string.cpage_note_in, stillIn, CrewRules.FLOOR)
            },
        Lucide.Image to tr(R.string.cpage_note_pictures),
        if (testers.any { it.volunteer }) {
            Lucide.HandHeart to tr(R.string.cpage_note_volunteer)
        } else {
            null
        },
    )
}

/** A day with its weekday on this phone, such as "Fri, Nov 20": where the page says when pictures go. */
private fun weekdayDate(at: Instant): String = at.atZone(ZoneId.systemDefault()).format(dateFormat(R.string.common_date_weekday_month_day))
