package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme

/** A volunteer spot this account can take now: what a night pays, and the way to it. */
internal class VolunteerOffer(
    val nightTix: Int,
    val onOpen: () -> Unit,
)

/** Null while no running crew needs a volunteer, and outside the app's own pages. */
internal val LocalVolunteerOffer = staticCompositionLocalOf<VolunteerOffer?> { null }

/** The spot as it was when the page showed, so a row neither comes nor goes under a finger. */
@Composable
internal fun rememberVolunteerOffer(): VolunteerOffer? {
    val offer = LocalVolunteerOffer.current
    return remember { offer }
}

/** "Earn tix as a volunteer", for where tix are short. */
@Composable
internal fun VolunteerRow(
    offer: VolunteerOffer,
    modifier: Modifier = Modifier,
) = AskRow(
    tr(R.string.card_volunteer_row),
    tr(R.string.card_volunteer_row_note, offer.nightTix),
    offer.onOpen,
    modifier,
    icon = Lucide.HandHeart,
    lines = Int.MAX_VALUE,
)

@Preview(name = "Light", widthDp = 360)
@Preview(name = "Dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Text 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun VolunteerRowPreview() =
    TestTrackTheme {
        CompositionLocalProvider(LocalVolunteerOffer provides VolunteerOffer(20) {}) {
            rememberVolunteerOffer()?.let { VolunteerRow(it) }
        }
    }
