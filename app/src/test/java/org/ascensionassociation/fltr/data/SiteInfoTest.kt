package org.ascensionassociation.fltr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteInfoTest {
    @Test
    fun knowsCommonSites() {
        assertEquals("Google: pictures, such as YouTube thumbnails and profile photos", siteInfo("ggpht.com"))
        assertEquals("Huion: drawing tablets and pen displays", siteInfo("huion.cn"))
        assertEquals("Google: pictures, such as YouTube thumbnails and profile photos", siteInfo("yt3.GGPHT.com."))
        assertEquals("Reddit", siteInfo("reddit.com"))
        // The longest name that's known wins.
        assertEquals("Google: YouTube's servers for apps", siteInfo("youtubei.googleapis.com"))
        assertEquals("Google: services many apps are built on", siteInfo("maps.googleapis.com"))
    }

    @Test
    fun doesNotGuess() {
        assertNull(siteInfo("unknown.example"))
        assertNull(siteInfo("notggpht.com"))
        assertEquals("A server reached by its address, without a name", siteInfo("17.253.144.10"))
        assertEquals("A server reached by its address, without a name", siteInfo("2606:4700::1111"))
    }
}
