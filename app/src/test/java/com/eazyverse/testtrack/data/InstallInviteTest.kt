package com.eazyverse.testtrack.data

import com.android.installreferrer.api.InstallReferrerClient.InstallReferrerResponse
import org.junit.Assert.assertEquals
import org.junit.Test

/** How a Play answer about the install referrer is kept, so sign-in never depends on Play being up. */
class InstallInviteTest {
    private val invited = "utm_source=invite&utm_medium=app&tt_invite=ABCD2345"

    @Test
    fun `an answered referrer with a code keeps the code`() {
        assertEquals(
            InstallInvite.Reading.Done("ABCD2345"),
            InstallInvite.readingFor(InstallReferrerResponse.OK) { invited },
        )
    }

    @Test
    fun `an organic install is answered with no code`() {
        assertEquals(
            InstallInvite.Reading.Done(null),
            InstallInvite.readingFor(InstallReferrerResponse.OK) { "utm_source=google-play&utm_medium=organic" },
        )
    }

    @Test
    fun `a phone that cannot answer is settled with no code`() {
        assertEquals(
            InstallInvite.Reading.Done(null),
            InstallInvite.readingFor(InstallReferrerResponse.FEATURE_NOT_SUPPORTED) { error("not asked") },
        )
        assertEquals(
            InstallInvite.Reading.Done(null),
            InstallInvite.readingFor(InstallReferrerResponse.DEVELOPER_ERROR) { error("not asked") },
        )
    }

    @Test
    fun `an unavailable service or a failed read is tried again later`() {
        assertEquals(
            InstallInvite.Reading.Retry,
            InstallInvite.readingFor(InstallReferrerResponse.SERVICE_UNAVAILABLE) { error("not asked") },
        )
        assertEquals(
            InstallInvite.Reading.Retry,
            InstallInvite.readingFor(InstallReferrerResponse.OK) { error("remote failure") },
        )
    }
}
