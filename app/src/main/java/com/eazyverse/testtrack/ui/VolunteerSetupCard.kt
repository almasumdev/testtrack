package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.SetupRowState
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.OpenSetup
import com.eazyverse.testtrack.viewmodel.SpotState

/**
 * The reader's own volunteer spots, first of all on the Open tab: the one being set up, then the
 * crews they volunteer in. All of it is one item of the list, and none when there is neither, so
 * what counts items to scroll to the volunteer list adds one while [VolunteerSection.hasMine].
 */
internal fun LazyListScope.myVolunteerSpots(section: VolunteerSection) {
    if (!section.hasMine) return
    item(key = "volunteer-mine") {
        Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            section.setup?.let { setup ->
                SetupCard(
                    setup,
                    section.setupView?.takeIf { it.setup.id == setup.id && it.setup.open },
                    section.spots
                        .orEmpty()
                        .firstOrNull { it.crewId == setup.crewId }
                        ?.icons
                        .orEmpty(),
                ) { section.onContinue(setup.id) }
            }
            section.spots.orEmpty().filter { it.state == SpotState.VOLUNTEERING }.forEach { spot ->
                key(spot.crewId) { VolunteerSpotRow(spot, section.onVolunteer, section.onOpen) }
            }
        }
    }
}

/** A setup under way: whose crew, what is left of its time, which apps are in, and the way back to it. */
@Composable
internal fun SetupCard(
    setup: OpenSetup,
    /** The setup's own answer once it is in, which knows each app; until then only [icons] and the counts. */
    view: SetupView?,
    icons: List<String>,
    onContinue: () -> Unit,
) {
    val largeText = LocalDensity.current.fontScale > 1.3f
    val total = view?.total ?: setup.total
    val goOn: @Composable (Modifier) -> Unit = {
        RowPill(tr(R.string.vset_card_continue), PillKind.SOLID, modifier = it, onClick = onContinue)
    }
    CrewCard(padding = PaddingValues(16.dp), onClick = onContinue) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(crewShown(setup.crewName), Modifier.weight(1f), style = tileStyle(18f, 23f, FontWeight.SemiBold), color = Tt.colors.text)
            Spacer(Modifier.width(8.dp))
            SetupClock(view?.setup?.endsAt ?: setup.endsAt, view?.setup?.paused ?: setup.paused, plain = true)
        }
        if (view != null) {
            Spacer(Modifier.height(14.dp))
            SetupIcons(view)
        } else if (icons.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SpotIcons(icons)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f)) {
                StatusChip(tr(R.string.vset_card_chip, view?.installed ?: setup.installed, total), Tone.ACCENT, Lucide.Download)
            }
            if (!largeText) {
                Spacer(Modifier.width(8.dp))
                goOn(Modifier)
            }
        }
        if (largeText) goOn(Modifier.align(Alignment.End))
    }
}

/** The crew's apps in one strip: the ones in by their icons, the rest as places still to fill. */
@Composable
private fun SetupIcons(view: SetupView) {
    CrewAppIconStrip(view.total, trn(R.plurals.common_apps, view.total)) { side ->
        val states = view.rows.associate { it.app.seatId to it.state }
        view.setup.apps.sortedBy { states[it.seatId] != SetupRowState.IN }.forEach { app ->
            key(app.seatId) {
                if (states[app.seatId] == SetupRowState.IN) {
                    AppMark(app.packageName, app.name, app.icon, size = side)
                } else {
                    FreeAppPlace(side)
                }
            }
        }
    }
}
