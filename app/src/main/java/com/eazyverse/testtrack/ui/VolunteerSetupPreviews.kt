package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.eazyverse.testtrack.domain.GroupCheck
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import java.time.Instant

/* The setup's page in Android Studio. Every state of it is drawn by `VolunteerSetupShotsTest`. */

@Preview(name = "Setup, small phone", widthDp = 360)
@Preview(name = "Setup, big text", widthDp = 360, fontScale = 1.5f)
@Preview(name = "Setup, dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SetupPagePreview() =
    TestTrackTheme {
        val apps =
            listOf("Quiet Timer", "Word Ladder", "Plant Diary", "Daily Tasks", "Trail Notes").mapIndexed { i, name ->
                SetupApp("seat-$i", name, "com.example.sample$i", installed = i > 2)
            }
        val setup =
            VolunteerSetup(
                "setup",
                "crew-65",
                "Crew 65",
                SetupState.OPEN,
                endsAt = Instant.now().plusSeconds(8_000),
                groupCheck = GroupCheck.OK,
                day = 6,
                firstNight = 6,
                apps = apps,
            )
        VolunteerSetupBody(SetupView(setup, phone = apps.drop(3).associate { it.packageName to PhoneCopy.FROM_PLAY }, answers = 1))
    }
