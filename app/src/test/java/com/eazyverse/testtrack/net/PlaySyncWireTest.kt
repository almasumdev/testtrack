package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.minutesUntil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** The two calls of a sync with Play, and the lists kept on the phone after one. */
class PlaySyncWireTest {
    @Test fun `changes come in the sheet's order and an unknown field is left out`() {
        val text =
            """{"changes":[{"field":"developer","now":"A","play":"B"},{"field":"video","now":"","play":"x"},
            {"field":"icon","now":"","play":"https://a"}],"checked_at":"2027-01-01T00:00:00Z","now_public":true}"""
        val look = Json.decodeFromString<SyncLookOut>(text).toLook()
        assertEquals(listOf(SyncField.ICON, SyncField.DEVELOPER), look.changes.map { it.field })
        assertEquals(true, look.nowPublic)
    }

    @Test fun `keep mine still sends its empty list`() {
        assertEquals("""{"fields":[],"kept":["name"]}""", Api.json.encodeToString(SyncIn(emptyList(), listOf("name"))))
    }

    private val app = ApiApp(id = "one", packageName = "com.a", name = "New", icon = "https://new", developer = "Dev")

    @Test fun `the app's own row takes everything, a seat only the icon`() {
        val apps = """{"apps":[{"id":"one","package_name":"com.a","name":"Old","icon":"https://old","developer":"D"},
            {"id":"two","package_name":"com.b","name":"Other","icon":"https://b"}]}"""
        val rows =
            Json
                .parseToJsonElement(keptWith(apps, app)!!)
                .jsonObject
                .getValue("apps")
                .jsonArray
                .map { it.jsonObject }
        assertEquals("New", rows[0].getValue("name").jsonPrimitive.content)
        assertEquals("https://new", rows[0].getValue("icon").jsonPrimitive.content)
        assertEquals("Dev", rows[0].getValue("developer").jsonPrimitive.content)
        assertEquals("Other", rows[1].getValue("name").jsonPrimitive.content)

        val crews = """{"mine":[{"name":"Crew 63","seats":[{"id":"s","app_name":"Old","package_name":"com.a","icon":"x"}]}]}"""
        val crew =
            Json
                .parseToJsonElement(keptWith(crews, app)!!)
                .jsonObject
                .getValue("mine")
                .jsonArray[0]
                .jsonObject
        assertEquals("Crew 63", crew.getValue("name").jsonPrimitive.content)
        val seat = crew.getValue("seats").jsonArray[0].jsonObject
        // The server keeps the old name on a finished crew, so the phone does not guess.
        assertEquals("Old", seat.getValue("app_name").jsonPrimitive.content)
        assertEquals("https://new", seat.getValue("icon").jsonPrimitive.content)
        assertNull(keptWith("""{"mine":[]}""", app))
    }

    @Test fun `the wait is rounded up, on this phone's clock`() {
        val now = Instant.parse("2027-01-01T10:00:00Z")
        assertEquals(1, minutesUntil("2027-01-01T10:00:20+00:00", now, Duration.ZERO))
        assertEquals(60, minutesUntil("2027-01-01T10:59:30+00:00", now, Duration.ZERO))
        assertEquals(1, minutesUntil("2027-01-01T09:00:00+00:00", now, Duration.ZERO))
        assertEquals(5, minutesUntil("2027-01-01T10:15:00+00:00", now, Duration.ofMinutes(10)))
        assertNull(minutesUntil(null, now, Duration.ZERO))
    }
}
