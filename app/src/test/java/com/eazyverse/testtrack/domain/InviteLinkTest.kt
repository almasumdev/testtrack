package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.EnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteLinkTest {
    private val words = EnglishWords()

    private val pkg = "com.eazyverse.testtrack"

    private fun referrerOf(link: String) = link.substringAfter("referrer=").substringBefore("&listing=")

    @Test
    fun linkWithoutCodeIsThePlainListing() {
        assertEquals("https://play.google.com/store/apps/details?id=$pkg", inviteLink(pkg, null))
        assertEquals("https://play.google.com/store/apps/details?id=$pkg", inviteLink(pkg, "  "))
    }

    @Test
    fun linkCarriesTheEncodedReferrerAndParsesBack() {
        val link = inviteLink(pkg, "ABCD2345")
        assertTrue(link.startsWith("https://play.google.com/store/apps/details?id=$pkg&referrer="))
        val referrer = referrerOf(link)
        assertFalse(referrer.contains('='))
        assertFalse(referrer.contains('&'))
        assertTrue(referrer.contains("utm_source%3Dinvite"))
        assertEquals("ABCD2345", inviteCodeFrom(referrer))
    }

    @Test
    fun readsAReferrerThatArrivesStillEncoded() {
        val encoded = "utm_source%3Dinvite%26utm_medium%3Dapp%26tt_invite%3DABCD2345"
        assertEquals("ABCD2345", inviteCodeFrom(encoded))
    }

    @Test
    fun readsTheReferrerPlayHandsOver() {
        val plain = "utm_source=invite&utm_medium=app&utm_campaign=invite_a_developer&tt_invite=ABCD2345"
        assertEquals("ABCD2345", inviteCodeFrom(plain))
    }

    @Test
    fun organicAndEmptyReferrersGiveNoCode() {
        assertNull(inviteCodeFrom("utm_source=google-play&utm_medium=organic"))
        assertNull(inviteCodeFrom(null))
        assertNull(inviteCodeFrom(""))
        assertNull(inviteCodeFrom("   "))
        assertNull(inviteCodeFrom("%3D%"))
    }

    @Test
    fun lowercaseIsNormalised() {
        assertEquals("ABCD2345", inviteCodeFrom("tt_invite=abcd2345"))
    }

    @Test
    fun wrongLengthOrAlphabetGivesNull() {
        assertNull(inviteCodeFrom("tt_invite=ABCD234"))
        assertNull(inviteCodeFrom("tt_invite=ABCD23456"))
        assertNull(inviteCodeFrom("tt_invite=ABCD2340"))
        assertNull(inviteCodeFrom("tt_invite=ABCDI234"))
        assertNull(inviteCodeFrom("tt_invite="))
        assertNull(inviteCodeFrom("other=ABCD2345"))
    }

    @Test
    fun listingParamAppearsOnlyWhenSet() {
        assertTrue(inviteLink(pkg, "ABCD2345").endsWith("&listing=shared-links"))
        assertFalse(inviteLink(pkg, "ABCD2345", listing = " ").contains("listing="))
        assertTrue(inviteLink(pkg, "ABCD2345", listing = "friends").endsWith("&listing=friends"))
        assertFalse(inviteLink(pkg, null, listing = "friends").contains("listing="))
    }

    @Test
    fun shareTextWithRewardNamesTheTixAndTheLink() {
        val link = inviteLink(pkg, "ABCD2345")
        val text = inviteShareText(link, 50)
        assertTrue(text.contains("you get 50 tix when your first crew finishes"))
        assertFalse(text.contains("we both"))
        assertTrue(text.endsWith(link))
    }

    @Test
    fun shareTextNeverPromisesTheSendersReward() {
        val text = inviteShareText(inviteLink(pkg, "ABCD2345"), 50)
        assertFalse(text.contains("we "))
        assertFalse(text.contains("both"))
        assertTrue(text.contains("you get"))
    }

    @Test
    fun shareTextWithoutRewardHasNoTix() {
        val link = inviteLink(pkg, null)
        val text = inviteShareText(link, null)
        assertFalse(text.contains("tix"))
        assertTrue(text.endsWith("Get it here: $link"))
    }

    @Test
    fun shareTextHasNoDashesDotsOrInstall() {
        val link = inviteLink(pkg, "ABCD2345")
        for (text in listOf(inviteShareText(link, 50), inviteShareText(link, null))) {
            assertFalse(text.contains(0x2014.toChar()))
            assertFalse(text.contains(0xB7.toChar()))
            assertFalse(text.lowercase().contains("install"))
        }
    }
}
