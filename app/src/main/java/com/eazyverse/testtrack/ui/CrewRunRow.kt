package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.StripList

/**
 * A running crew: the reader's app, their work, and the testers opening their app. The chat mark
 * opens its chat. Without [showApp] the app line at the foot is left out (the app's own page) and
 * the chat mark moves up into the heading.
 */
@Composable
fun CrewListRow(
    crew: Crew,
    onChat: () -> Unit = {},
    showApp: Boolean = true,
    /** Its feedback picture is on its way, so the app no longer asks for it. */
    feedbackGoing: (CrewApp) -> Boolean = { false },
    onOpen: () -> Unit,
) {
    val mine = crew.mine
    val spot = crew.volunteer
    val tone =
        when {
            crew.out -> Tone.BAD
            crew.atRisk && crew.owed > 0 -> Tone.WARN
            crew.optionalLeft -> Tone.ACCENT
            crew.nightsDone || crew.owed == 0 -> Tone.OK
            else -> Tone.ACCENT
        }
    CrewCard(padding = PaddingValues(16.dp), onClick = onOpen) {
        CrewTileHeading(
            crewShown(crew.name),
            tr(R.string.run_row_night, crew.day.coerceIn(0, crew.runDays), crew.runDays),
            trailing = headingChat(crew, showApp, onChat),
        )
        // The crew's apps on every night, also when tonight owes nothing; faded once the reader's app is out.
        val showOpens = crew.strip.isNotEmpty()
        // Tonight's apps whose opens count again only once their feedback is in.
        val asking =
            if (crew.out || crew.nightsDone) {
                emptySet()
            } else {
                crew.apps.filter { it.feedbackLate && !it.done && !it.reported && !feedbackGoing(it) }.mapTo(HashSet()) { it.id }
            }
        if (showOpens) {
            Spacer(Modifier.height(14.dp))
            CrewRunAppIcons(crew, quiet = crew.out, asking = asking)
        }
        Spacer(Modifier.height(if (showOpens) 12.dp else 14.dp))
        CardStanding(
            when {
                spot?.ended == true -> tr(R.string.run_row_out)
                // Under a minute it is its own whole sentence.
                crew.volunteerWaiting && crew.startsIn < 60_000L -> tr(R.string.run_row_starts_any_moment)
                crew.volunteerWaiting -> tr(R.string.run_row_starts_in, untilStart(crew.startsIn))
                crew.out -> tr(R.string.run_row_app_out)
                crew.nightsDone -> tr(R.string.run_nights_done)
                crew.optionalLeft -> tr(R.string.run_hero_optional)
                crew.owed == 0 -> tr(R.string.run_row_done_tonight)
                else -> trn(R.plurals.run_row_apps_left, crew.owed)
            },
            if (tone == Tone.ACCENT) Tt.colors.text else tone.ink(),
            when {
                crew.out -> null
                // A volunteer has no app of their own here, so it is one or the other.
                spot != null -> trn(R.plurals.run_tix_earned, spot.tixEarned)
                mine != null && crew.testers.isNotEmpty() ->
                    trn(R.plurals.run_row_opened_yours, crew.openedMineTonight, crew.openedMineTonight, crew.testers.size)
                else -> null
            },
        )
        if (asking.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            IconLine(
                Lucide.MessageSquareText,
                Tt.colors.warn,
                AnnotatedString(trn(R.plurals.night_row_first, asking.size)),
                TextStyles.PageLine.copy(fontWeight = FontWeight.SemiBold),
                Tt.colors.warn,
            )
        }
        if (crew.atRisk && !crew.out && crew.owed > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                tr(R.string.run_row_missed),
                style = TextStyles.SmallNote,
                color = Tone.WARN.ink(),
            )
        }
        if (showApp && spot != null) {
            CrewTileVolunteer(crew) { CrewChatTileButton(crew, onChat) }
        } else if (showApp) {
            CrewTileApp(mine) { CrewChatTileButton(crew, onChat) }
        }
    }
}

/** The chat mark for a tile's heading, only when the app line that usually holds it is left out. */
internal fun headingChat(
    crew: Crew,
    showApp: Boolean,
    onChat: () -> Unit,
): (@Composable () -> Unit)? = if (showApp || chatEntryOf(crew) == ChatEntry.NONE) null else ({ CrewChatTileButton(crew, onChat) })

/** [index] is its place in the list, for how many apps the crew there had at the last load. */
@Composable
internal fun CrewRunRowLoading(index: Int = 0) {
    CrewCard(padding = PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Skeleton(width = 78.dp, height = 21.5.dp)
            Skeleton(width = 65.dp, height = 17.dp)
        }
        Spacer(Modifier.height(14.dp))
        CrewAppIconStripLoading(knownStrip(StripList.RUN, index, CrewRules.NIGHTLY))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Skeleton(height = 18.dp, modifier = Modifier.weight(1f))
            Skeleton(height = 17.dp, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Skeleton(width = 28.dp, height = 28.dp, corner = 8.dp)
            Spacer(Modifier.width(8.dp))
            Skeleton(width = 130.dp, height = 18.dp)
        }
    }
}
