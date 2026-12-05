package com.eazyverse.testtrack.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallFixApiTest {
    @Test fun `an older server without the fixed route reads as missing`() {
        assertTrue(fixedMissing(ApiError(404, "unknown", "x")))
        assertTrue(fixedMissing(ApiError(405, "unknown", "x")))
    }

    @Test fun `a refusal with a code of ours is not a missing route`() {
        assertFalse(fixedMissing(ApiError(404, "not_found", "That post is gone.")))
        assertFalse(fixedMissing(ApiError(409, "conflict", "That request is closed.")))
        assertFalse(fixedMissing(ApiError(500, "unknown", "x")))
    }
}
