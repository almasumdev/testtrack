package com.eazyverse.testtrack.data

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import com.eazyverse.testtrack.ui.opensRestartDialog
import com.google.android.play.core.install.model.InstallStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the pure [AppUpdateService.resolveTier] decision: the path that can lock a user out:
 * with the same cases Sound Scheduler's AppUpdateServiceTest exercises, and the offline replay
 * [AppUpdateService.resolveCachedTier], per the testing checklist in docs/in-app-update-system.md.
 */
class AppUpdateServiceTest {
    private fun tier(
        playUpdateAvailable: Boolean = true,
        availableBuild: Int = 10,
        currentBuild: Int = 6,
        currentMajor: Int = 1,
        latestBuild: Int = 10,
        latestVersionName: String = "1.0.6",
        minSupportedBuild: Int = 0,
        stalenessDays: Int = 5,
        nudgeAfterDays: Int = 3,
    ) = AppUpdateService.resolveTier(
        playUpdateAvailable,
        availableBuild,
        currentBuild,
        currentMajor,
        latestBuild,
        latestVersionName,
        minSupportedBuild,
        stalenessDays,
        nudgeAfterDays,
    )

    @Test
    fun playSaysNothing_isAlwaysNone_evenWithAForcingConfig() {
        assertEquals(
            UpdateTier.NONE,
            tier(playUpdateAvailable = false, minSupportedBuild = 999, latestVersionName = "2.0.0"),
        )
    }

    @Test
    fun unreadableLocalBuild_isNone() {
        assertEquals(UpdateTier.NONE, tier(currentBuild = 0))
    }

    @Test
    fun belowMinSupportedBuild_isBlocked() {
        assertEquals(UpdateTier.BLOCKED, tier(currentBuild = 6, minSupportedBuild = 7))
    }

    @Test
    fun minSupportedBuildZero_blocksNobody() {
        assertEquals(UpdateTier.NUDGE, tier(minSupportedBuild = 0))
    }

    @Test
    fun newMajorPlayCanReach_isBlocked() {
        assertEquals(
            UpdateTier.BLOCKED,
            tier(currentMajor = 1, latestVersionName = "2.0.0", availableBuild = 12, latestBuild = 12),
        )
    }

    @Test
    fun newMajorPlayCannotReach_isNotBlocked() {
        // A 2.0.0 sits on another track; Play can only hand this user an older build, so no block.
        assertEquals(
            UpdateTier.NUDGE,
            tier(currentMajor = 1, latestVersionName = "2.0.0", availableBuild = 8, latestBuild = 12),
        )
    }

    @Test
    fun unreadableCurrentMajor_neverForces() {
        assertEquals(
            UpdateTier.NUDGE,
            tier(currentMajor = 0, latestVersionName = "2.0.0", availableBuild = 12, latestBuild = 12),
        )
    }

    @Test
    fun majorComparedNumericallyNotLexically() {
        // "10" > "9" must force; a lexical compare would wrongly skip it.
        assertEquals(
            UpdateTier.BLOCKED,
            tier(currentMajor = 9, latestVersionName = "10.0.0", availableBuild = 12, latestBuild = 12),
        )
    }

    @Test
    fun stalenessBelowThreshold_isNone() {
        assertEquals(UpdateTier.NONE, tier(stalenessDays = 1, nudgeAfterDays = 3))
    }

    @Test
    fun stalenessAtOrAboveThreshold_isNudge() {
        assertEquals(UpdateTier.NUDGE, tier(stalenessDays = 3, nudgeAfterDays = 3))
    }

    @Test
    fun playSaysUpdate_patchOrMinor_isNudge() {
        assertEquals(UpdateTier.NUDGE, tier(currentMajor = 1, latestVersionName = "1.1.0"))
    }

    private fun cachedTier(
        currentBuild: Int = 6,
        currentMajor: Int = 1,
        cachedAvailableBuild: Int = 10,
        cachedStalenessDays: Int = 5,
        cachedLatestBuild: Int = 10,
        cachedLatestVersionName: String = "1.0.6",
        cachedMinSupportedBuild: Int = 0,
        cachedNudgeAfterDays: Int = 3,
    ) = AppUpdateService.resolveCachedTier(
        currentBuild,
        currentMajor,
        cachedAvailableBuild,
        cachedStalenessDays,
        cachedLatestBuild,
        cachedLatestVersionName,
        cachedMinSupportedBuild,
        cachedNudgeAfterDays,
    )

    @Test
    fun offline_cachedOptionalUpdate_oldApp_isNudge() {
        assertEquals(UpdateTier.NUDGE, cachedTier())
    }

    @Test
    fun offline_cachedMajorUpdate_oldApp_isBlocked() {
        assertEquals(
            UpdateTier.BLOCKED,
            cachedTier(cachedLatestVersionName = "2.0.0", cachedAvailableBuild = 12, cachedLatestBuild = 12),
        )
    }

    @Test
    fun offline_cachedMinSupportedBuild_oldApp_isBlocked() {
        assertEquals(UpdateTier.BLOCKED, cachedTier(cachedMinSupportedBuild = 7))
    }

    @Test
    fun offline_cachedMajorPlayCouldNotReach_isNotBlocked() {
        assertEquals(
            UpdateTier.NUDGE,
            cachedTier(cachedLatestVersionName = "2.0.0", cachedAvailableBuild = 8, cachedLatestBuild = 12),
        )
    }

    @Test
    fun offline_appReachedCachedAvailableBuild_isNone_evenWithAForcingCache() {
        // The update was installed; the stale cache must release both the block and the nudge.
        assertEquals(
            UpdateTier.NONE,
            cachedTier(
                currentBuild = 12,
                cachedAvailableBuild = 12,
                cachedLatestBuild = 12,
                cachedLatestVersionName = "2.0.0",
                cachedMinSupportedBuild = 12,
            ),
        )
        assertEquals(UpdateTier.NONE, cachedTier(currentBuild = 13, cachedAvailableBuild = 12))
    }

    @Test
    fun offline_noCachedAvailableBuild_isNone() {
        assertEquals(UpdateTier.NONE, cachedTier(cachedAvailableBuild = 0, cachedMinSupportedBuild = 999))
    }

    @Test
    fun offline_unreadableLocalBuild_isNone() {
        assertEquals(UpdateTier.NONE, cachedTier(currentBuild = 0, cachedMinSupportedBuild = 999))
    }

    @Test
    fun offline_cachedStalenessBelowThreshold_isNone() {
        assertEquals(UpdateTier.NONE, cachedTier(cachedStalenessDays = 1, cachedNudgeAfterDays = 3))
    }

    // --- When the restart dialog opens by itself. ---

    @Test
    fun restartDialogOpensByItself_onlyWhenEveryRuleHolds() {
        fun opens(
            started: Boolean = true,
            downloaded: Boolean = true,
            asked: Boolean = false,
            onMainScreen: Boolean = true,
            nothingOnTop: Boolean = true,
        ) = opensRestartDialog(started, downloaded, asked, onMainScreen, nothingOnTop)

        assertTrue(opens())
        // Left on disk from an earlier session.
        assertFalse(opens(started = false))
        assertFalse(opens(downloaded = false))
        // Already shown, by itself or from a tap: Later is respected.
        assertFalse(opens(asked = true))
        assertFalse(opens(onMainScreen = false))
        assertFalse(opens(nothingOnTop = false))
    }

    // --- A download the listener lost sight of, asked about on the next refresh. ---

    @Test
    fun downloadCameToNothing_onlyWhenOneWasShownAndPlayHasNone() {
        for (status in listOf(InstallStatus.FAILED, InstallStatus.CANCELED, InstallStatus.UNKNOWN)) {
            assertTrue(AppUpdateService.downloadCameToNothing(true, status))
        }
        for (status in listOf(InstallStatus.PENDING, InstallStatus.DOWNLOADING, InstallStatus.DOWNLOADED, InstallStatus.INSTALLING)) {
            assertFalse(AppUpdateService.downloadCameToNothing(true, status))
        }
        // Play's sheet accepted, the download not begun yet: the start still stands.
        assertFalse(AppUpdateService.downloadCameToNothing(false, InstallStatus.UNKNOWN))
    }

    // --- The icon tap, the only way an optional update is offered. ---

    @Test
    fun iconTap_playCannotDownloadInApp_fallsBackToStore_andMarksNoDownload() {
        // Nothing from Play yet (an offline replay looks the same): no in-app download to start, so
        // the caller opens the store listing, and nothing was started that could ask to restart.
        val launcher =
            object : ActivityResultLauncher<IntentSenderRequest>() {
                override val contract: ActivityResultContract<IntentSenderRequest, *>
                    get() = ActivityResultContracts.StartIntentSenderForResult()

                override fun launch(
                    input: IntentSenderRequest,
                    options: ActivityOptionsCompat?,
                ) = throw AssertionError("Play's flow must not start without an in-app download")

                override fun unregister() {}
            }
        assertFalse(AppUpdateService.canDownloadInApp)
        assertFalse(AppUpdateService.startUserUpdate(launcher))
        assertFalse(AppUpdateService.userStartedUpdate.value)
    }
}
