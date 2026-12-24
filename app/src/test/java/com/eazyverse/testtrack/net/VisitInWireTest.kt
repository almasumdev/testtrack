package com.eazyverse.testtrack.net

import org.junit.Assert.assertTrue
import org.junit.Test

class VisitInWireTest {
    @Test fun picturesIsAlwaysOnTheWire() {
        val body = Api.json.encodeToString(VisitIn(12_000, pictures = true))
        assertTrue(body, body.contains("\"pictures\":true"))
    }
}
