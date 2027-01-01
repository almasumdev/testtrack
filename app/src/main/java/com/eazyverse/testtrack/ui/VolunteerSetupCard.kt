package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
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

/**
 * The spot the reader is setting up, over the crew taking seats: its time is running. One item of the
 * list, and none without a setup, which is what [CrewOpenTab] counts on to scroll to it. The crews
 * they volunteer in already are under the heading with the others: see [volunteerSpots].
 */
internal fun LazyListScope.volunteerSetup(section: VolunteerSection) {
    val setup = section.setup ?: return
    item(key = "volunteer-setup") {
        Box(Modifier.padding(horizontal = Gutter)) {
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

/** The crew's apps in the grid every crew tile uses: the ones in by their icons, the rest as places still to fill. */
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
