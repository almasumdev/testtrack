package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.NightMain
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

/*
 * The top of a crew's night: how tonight stands for this account, the one press that does it, and the
 * feedback still owed at its foot. What the press is comes from [nightOf], as on the Run tab.
 */

@Composable
internal fun RunHero(
    crew: Crew,
    actions: CrewActions,
    /** The app ids in the order the list below shows them, which Open all follows. */
    order: List<String> = emptyList(),
) {
    val night = nightOf(listOf(crew), actions)
    val step = night.step
    val foot = feedbackFoot(night, actions)
    val owed = crew.apps.filter { !it.done && !it.reported }
    val missing = owed.filter { !actions.isInstalled(it.packageName) }
    // On this phone, but its open would be refused: an update past its 24 hours, or not from Play.
    // Nothing to say here while the button itself asks for it.
    val refused = owed.filter { refusedHere(it, actions.copyOf(it.packageName)) }
    val told = refused.takeIf { step.main == NightMain.RUN }.orEmpty()
    val done = owed.isEmpty()
    val last = crew.day >= crew.runDays
    val next = if (last) tr(R.string.run_hero_was_last) else tr(R.string.run_hero_day_begins, crew.ownDay + 1)
    // Put back tonight: nothing is owed, and the list below is there for whoever wants it.
    val optional = crew.apps.isEmpty() && crew.optional.isNotEmpty()
    // A volunteer's first night with little of the day left: theirs to do, and paid, but not owed.
    val firstOptional = crew.volunteer?.optionalNight == true && !done
    // Done with nothing else to say: the night as a grid of its days. A volunteer's keeps the hero, for its paid nights.
    if (done && !optional && crew.volunteer == null) {
        TonightDoneCard(crew, if (crew.apps.isEmpty()) followedBy(R.string.run_hero_nothing_tonight, next) else next, foot)
        return
    }

    // With nothing missed so far the line says that first.
    fun unmissed(said: String) = if (crew.myMisses == 0) tr(R.string.common_join_sentences, tr(R.string.run_hero_no_misses), said) else said
    val line =
        when {
            optional -> followedBy(R.string.run_hero_owe_nothing, next)
            done && crew.apps.isEmpty() -> followedBy(R.string.run_hero_nothing_tonight, next)
            done -> tr(R.string.common_join_sentences, trn(R.plurals.run_hero_all_opened, crew.apps.size), next)
            crew.atRisk -> tr(R.string.run_miss_tonight_too)
            firstOptional -> {
                val all = crew.apps.count { !it.reported }
                trn(R.plurals.vset_run_optional, all, all, trn(R.plurals.common_tix, CrewRules.VOLUNTEER_NIGHT_TIX))
            }
            // Apps not on this phone have their own card under the hero, so the line never says it.
            told.size == 1 && actions.sideloaded(told.first().packageName) ->
                tr(R.string.run_hero_not_from_play, told.first().label)
            told.size == 1 -> tr(R.string.run_hero_needs_update, told.first().label)
            told.isNotEmpty() -> trn(R.plurals.run_hero_need_play, told.size)
            // A volunteer's whole rule, said every night: one app left unopened ends the spot. A reported one is not owed.
            crew.volunteer != null -> trn(R.plurals.run_hero_volunteer_rule, crew.apps.count { !it.reported })
            last -> unmissed(tr(R.string.run_hero_last_tonight))
            else -> unmissed(next)
        }
    CrewHero(
        chip =
            if (crew.atRisk) {
                trn(R.plurals.run_hero_chip_missed, crew.myMisses, crew.ownDay, crew.myMisses)
            } else {
                tr(R.string.run_hero_chip_day, crew.ownDay, crew.ownNights)
            },
        tone =
            if (crew.atRisk) {
                Tone.WARN
            } else if (done) {
                Tone.OK
            } else {
                Tone.ACCENT
            },
        icon =
            if (crew.atRisk) {
                Lucide.TriangleAlert
            } else if (done) {
                Lucide.CircleCheck
            } else {
                Lucide.Clock
            },
        headline =
            when {
                optional || firstOptional -> tr(R.string.run_hero_optional)
                done -> tr(R.string.run_hero_done)
                else -> trn(R.plurals.run_hero_left_tonight, owed.size)
            },
        line = line,
        lineTone = if (crew.atRisk && !done) Tone.WARN else null,
        meter = {
            DayMeter(crew.day, done, from = crew.firstNight, total = crew.runDays)
            val spot = crew.volunteer
            if (spot != null) {
                // Paid nights and what they came to: what a volunteer is here for.
                MeterLabels(trn(R.plurals.run_hero_nights_done, spot.nightsPaid), trn(R.plurals.run_tix_earned, spot.tixEarned))
            } else {
                // Tonight counts as done once it is, so the two sides always add up to this account's run.
                val daysDone = (crew.ownDay - if (done) 0 else 1).coerceIn(0, crew.ownNights)
                MeterLabels(trn(R.plurals.run_hero_days_done, daysDone), trn(R.plurals.run_hero_to_go, crew.ownNights - daysDone))
            }
        },
        extra = {
            val here = step.ids.size
            // None when feedback is the step for an app off tonight: it is not in tonight's list.
            val only = night.apps.singleOrNull()
            NightStepAction(
                night,
                listOf(crew),
                actions,
                runLabel =
                    when {
                        here == 1 && only != null -> tr(R.string.run_open_app, only.label)
                        missing.isEmpty() && refused.isEmpty() -> trn(R.plurals.run_hero_open_all, here)
                        missing.isEmpty() -> trn(R.plurals.run_hero_open_other, here)
                        else -> trn(R.plurals.run_hero_open_on_phone, here)
                    },
            ) { actions.onOpenAllInOrder(crew.id, order) }
        },
        foot = foot,
    )
}

/** The sentence [first], then [next]. */
private fun followedBy(
    first: Int,
    next: String,
): String = tr(R.string.common_join_sentences, tr(first), next)

/** This account's nights are over, and the crew is still on its last: nothing to open. */
@Composable
internal fun NightsDoneHero(crew: Crew) {
    CrewHero(
        chip = trn(R.plurals.run_hero_chip_nights, crew.ownNights, crew.ownNights, crew.ownNights),
        tone = Tone.OK,
        icon = Lucide.CircleCheck,
        headline = tr(R.string.run_hero_finished),
        line = tr(R.string.run_hero_finished_why),
        meter = {
            DayMeter(crew.runDays, done = true, from = crew.firstNight, total = crew.runDays)
            MeterLabels(trn(R.plurals.run_hero_days_done, crew.ownNights), tr(R.string.run_hero_nothing_to_open))
        },
    )
}
