package org.ascensionassociation.fltr.ui.appliance

import org.ascensionassociation.fltr.data.SiteCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckSiteTest {

    @Test
    fun aListedSiteSaysWhyAndCanBeAllowed() {
        val c = SiteCheck("bet365.com", blocked = true, list = "HaGeZi Gambling", category = "Gambling")
        assertEquals(SiteVerdict("bet365.com is blocked", listOf("Gambling, on HaGeZi Gambling.")), siteVerdict(c))
        assertTrue(c.canAllow)
        val allowed = c.copy(blocked = false, allowed = true)
        assertEquals("bet365.com is allowed by you", siteVerdict(allowed).title)
        assertFalse(allowed.canAllow)
    }

    @Test
    fun whatAllowingCannotOpenIsNotOffered() {
        val adult = SiteCheck("adult.example", blocked = true, locked = true, list = "OISD NSFW", category = "Adult content")
        assertFalse(adult.canAllow)
        assertTrue(siteVerdict(adult).details.last().contains("can't be allowed"))
        val abroad = SiteCheck("abroad.example", blocked = true, addressBlocked = true)
        assertFalse(abroad.canAllow)
        assertEquals(1, siteVerdict(abroad).details.size)
    }

    @Test
    fun anOpenSiteSaysWhatFltrDoesWithIt() {
        assertEquals(SiteVerdict("school.example isn't blocked", listOf("Counts toward screen time.")), siteVerdict(SiteCheck("school.example")))
        val youtube = SiteCheck("youtube.com", safeSearch = true, app = "YouTube", screenTime = true)
        assertEquals(
            listOf("Safe search or restricted mode is always on there.", "Counts toward screen time, as YouTube."),
            siteVerdict(youtube).details,
        )
        // Only an app the parent left out doesn't count.
        assertEquals(
            listOf("Doesn't count toward screen time, because WhatsApp is unticked in Screen time categories."),
            siteVerdict(SiteCheck("whatsapp.com", app = "WhatsApp", screenTime = false)).details,
        )
    }

    @Test
    fun doubtIsNotShownAsOpen() {
        assertEquals("typo.example may not open", siteVerdict(SiteCheck("typo.example", noAddress = true)).title)
        val allowed = siteVerdict(SiteCheck("bet365.com", allowed = true, noAddress = true, category = "Gambling"))
        assertEquals("bet365.com may not open", allowed.title)
        assertTrue(allowed.details.any { it.startsWith("You allowed it, but") })
        assertEquals("x.example isn't on FLTR's lists", siteVerdict(SiteCheck("x.example", unknown = true)).title)
        assertTrue(siteVerdict(SiteCheck("x.example", loading = true)).details.last().contains("still loading"))
    }
}
