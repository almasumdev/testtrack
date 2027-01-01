package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleX
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/*
 * An app taken out of a run, from both sides.
 *
 * Its owner asks to get it back before anything else: a new crew is offered only once the team
 * has said no, the run ended without an answer, or the server says it can't be asked back (it was
 * put back once already, it is in another crew now, or the run is over). The card never offers a
 * put back the server would refuse. Everybody else keeps the app on the page under
 * Left the run, owed by nobody, so they know which one it was; a day later, once it is not coming
 * back on a whim, the row offers Android's own uninstall. See docs/crew.md.
 */

/** The owner's card for their own app taken out, at whichever point its appeal is. */
@Composable
internal fun OwnerOutCard(
    crew: Crew,
    actions: CrewActions,
) {
    val mine = crew.mine ?: return
    val appeal = mine.appeal
    val why = mine.outReason.ifBlank { tr(R.string.cpage_out_missed_two) }
    Column {
        when {
            // Put back once after an appeal, and out again: there is no second appeal.
            appeal?.state == "accepted" ->
                CrewHero(
                    chip = tr(R.string.cpage_out_again_chip),
                    tone = Tone.BAD,
                    icon = Lucide.CircleX,
                    headline = tr(R.string.cpage_out_again_title),
                    line = tr(R.string.cpage_out_again_line, why),
                    action = tr(R.string.cpage_out_new_crew),
                    actionBusy = actions.seatBusy,
                    onAction = actions.onTakeSeat,
                )
            appeal == null && !mine.canAppeal ->
                CrewHero(
                    chip = tr(R.string.cpage_your_app_is_out),
                    tone = Tone.BAD,
                    icon = Lucide.CircleX,
                    headline = tr(R.string.cpage_out_title),
                    line = tr(R.string.common_join_sentences, why, mine.appealBlocked.ifBlank { tr(R.string.cpage_out_cannot_ask) }),
                    action = tr(R.string.cpage_out_new_crew),
                    actionBusy = actions.seatBusy,
                    onAction = actions.onTakeSeat,
                )
            appeal == null ->
                CrewHero(
                    chip = tr(R.string.cpage_your_app_is_out),
                    tone = Tone.BAD,
                    icon = Lucide.CircleX,
                    headline = tr(R.string.cpage_out_title),
                    line = tr(R.string.cpage_out_can_ask_line, why),
                    action = tr(R.string.cpage_out_ask),
                    onAction = { actions.onAppeal(mine) },
                )
            appeal.waiting ->
                CrewHero(
                    chip = tr(R.string.cpage_out_asked_chip),
                    tone = Tone.WARN,
                    icon = Lucide.Hourglass,
                    headline = tr(R.string.cpage_out_waiting_title),
                    line = tr(R.string.cpage_out_waiting_line),
                )
            else ->
                CrewHero(
                    chip = tr(R.string.cpage_out_refused_chip),
                    tone = Tone.BAD,
                    icon = Lucide.CircleX,
                    headline = tr(R.string.cpage_out_refused_title),
                    line =
                        if (appeal.state == "closed" || appeal.answer.isBlank()) {
                            tr(R.string.cpage_out_unanswered)
                        } else {
                            tr(R.string.cpage_out_team_said, appeal.answer)
                        },
                    action = tr(R.string.cpage_out_new_crew),
                    actionBusy = actions.seatBusy,
                    onAction = actions.onTakeSeat,
                )
        }
        val line =
            when {
                appeal == null && mine.canAppeal ->
                    tr(R.string.cpage_out_hint)
                appeal != null && appeal.waiting -> tr(R.string.cpage_out_you_wrote, appeal.text)
                else -> seatOutLine(mine)
            }
        QuietNote(line, Modifier.padding(top = 10.dp))
    }
}
