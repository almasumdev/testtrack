package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt

/** Which way the dialog was reached: it decides the ways out. */
internal enum class CommunityFace {
    /** It came by itself and will come again: "Don't show again" and "Later". */
    ASKED,

    /** The last time it comes by itself: no "Later", since nothing follows. Back and a tap outside still close it. */
    LAST,

    /** Opened from the card: nothing to put off, only a way to close it. */
    OPENED,
}

/** "Join our community": where to talk to us and other developers, one tile each. */
@Composable
internal fun CommunityAsk(
    face: CommunityFace,
    /** A place was opened: nothing asks again. */
    onPlace: () -> Unit,
    onNever: () -> Unit,
    onDismiss: () -> Unit,
) = Ask(
    title = tr(R.string.card_community_title),
    body = tr(R.string.card_community_body),
    onDismiss = onDismiss,
    dismiss =
        when (face) {
            CommunityFace.ASKED -> tr(R.string.sys_move_later)
            CommunityFace.LAST -> null
            CommunityFace.OPENED -> tr(R.string.common_close)
        },
    alt = if (face == CommunityFace.OPENED) null else tr(R.string.sys_move_hide),
    onAlt = onNever,
    altQuiet = true,
    // On the dark card the quiet ink is hard to read.
    altInk = if (Tt.colors.isDark) Tt.colors.text3 else null,
) {
    CommunityGrid(COMMUNITY.filter { it.use == CommunityUse.ASK }) { onPlace() }
}

@Preview(name = "Light", widthDp = 360, heightDp = 480)
@Preview(name = "Dark", widthDp = 360, heightDp = 480, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Text 1.5", widthDp = 360, heightDp = 640, fontScale = 1.5f)
@Composable
private fun CommunityAskPreview() = TestTrackTheme { CommunityAsk(CommunityFace.ASKED, {}, {}, {}) }
