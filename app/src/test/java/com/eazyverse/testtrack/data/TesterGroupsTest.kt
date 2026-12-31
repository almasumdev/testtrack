package com.eazyverse.testtrack.data

import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiErrorBody
import com.eazyverse.testtrack.net.ApiTesterGroup
import com.eazyverse.testtrack.net.ApiTesterGroups
import com.eazyverse.testtrack.net.GroupRefusal
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the app takes from the server about testers groups, and what it keeps of an older build's yes. */
class TesterGroupsTest {
    private val email = "our-testers@googlegroups.com"
    private val page = "https://groups.google.com/g/our-testers"

    private fun group(
        key: String = "g1",
        email: String = this.email,
        url: String = page,
        state: String = "current",
    ) = ApiTesterGroup(key, email, url, state)

    @Test
    fun aGroupPageHasToBeHttpsOnGoogleGroupsAndMatchTheAddress() {
        assertTrue(isGroupPage(page, email))
        listOf(
            "http://groups.google.com/g/our-testers",
            "https://groups.google.com.example.com/g/our-testers",
            "https://someone@groups.google.com/g/our-testers",
            "https://groups.google.com:8443/g/our-testers",
            "https://groups.google.com/g/another-group",
            "https://groups.google.com/g/our-testers/members",
            "https://groups.google.com/g/our-testers?next=x",
            "https://groups.google.com/g/our-testers#x",
            "not an address",
        ).forEach { assertFalse(it, isGroupPage(it, email)) }
    }

    @Test
    fun onlyAGoogleGroupsAddressIsAGroup() {
        assertEquals("our-testers", groupName(email))
        assertEquals(page, groupPage(email))
        listOf("", "our-testers", "a@example.com", "@googlegroups.com", "a/b@googlegroups.com").forEach {
            assertNull(it, groupName(it))
            assertEquals("", groupPage(it))
        }
    }

    @Test
    fun aListIsTakenWholeOrNotAtAll() {
        val next = group("g2", "new@googlegroups.com", "https://groups.google.com/g/new", "current")
        val good = ApiTesterGroups("g2", listOf(group(state = "active"), next))
        assertEquals(good, trustedGroups(good))
        assertNull(trustedGroups(ApiTesterGroups("g2", listOf(group()))))
        assertNull(trustedGroups(ApiTesterGroups("g1", emptyList())))
        assertNull(trustedGroups(ApiTesterGroups("g1", listOf(group(), group()))))
        assertNull(trustedGroups(ApiTesterGroups("g1", listOf(group(), next.copy(url = "https://example.com/g/new")))))
    }

    @Test
    fun aRetiredGroupIsLeftOutAndIsNeverCurrent() {
        val old = group("g0", "gone@googlegroups.com", "https://groups.google.com/g/gone", "retired")
        assertEquals(listOf(group()), trustedGroups(ApiTesterGroups("g1", listOf(old, group())))?.groups)
        assertNull(trustedGroups(ApiTesterGroups("g0", listOf(old, group()))))
    }

    @Test
    fun theOldSingleYesBecomesTheFirstGroup() {
        assertEquals(setOf("g1"), rememberedGroups(stored = null, oldYes = true))
        assertEquals(emptySet<String>(), rememberedGroups(stored = null, oldYes = false))
    }

    @Test
    fun whatIsStoredPerGroupWinsOverTheOldYes() {
        assertEquals(setOf("g2"), rememberedGroups(stored = setOf("g2"), oldYes = true))
        assertEquals(emptySet<String>(), rememberedGroups(stored = emptySet(), oldYes = true))
    }

    @Test
    fun aPayloadWithoutAGroupMeansTheFirst() {
        val bare = """{"id":"1","package_name":"a.b","name":"App"}"""
        assertEquals("g1", Api.json.decodeFromString<ApiApp>(bare).testerGroup)
        val named = """{"id":"1","package_name":"a.b","name":"App","tester_group":"g2"}"""
        assertEquals("g2", Api.json.decodeFromString<ApiApp>(named).testerGroup)
    }

    @Test
    fun onlyARefusalThatNamesAGroupOpensTheSheet() {
        val named =
            ApiErrorBody(
                code = "not_allowed",
                message = "Join first.",
                details = mapOf("reason" to JsonPrimitive("not_in_group"), "group_key" to JsonPrimitive("g2")),
            )
        assertEquals(GroupRefusal.Refused("g2", ""), GroupRefusal.read(named))
        // Today's server: the same refusal with no key.
        assertNull(GroupRefusal.read(named.copy(details = mapOf("reason" to JsonPrimitive("not_in_group")))))
        assertNull(GroupRefusal.read(ApiErrorBody(code = "conflict", message = "Taken.")))
    }
}
