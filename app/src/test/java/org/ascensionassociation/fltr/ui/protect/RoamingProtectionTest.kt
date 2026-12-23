package org.ascensionassociation.fltr.ui.protect

import java.time.Instant
import java.util.Locale
import org.ascensionassociation.fltr.protect.ProtectNumbers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class RoamingProtectionTest {
    private val locale = Locale.getDefault()
    private val now = Instant.parse("2026-12-22T20:00:00Z")

    @Before fun us() = Locale.setDefault(Locale.US)
    @After fun back() = Locale.setDefault(locale)

    @Test
    fun numbersSayWhenTheListsWereUpdated() {
        val n = ProtectNumbers(blockedToday = 1204, blockedSites = mapOf("Malware" to 3), listsUpdated = now.minusSeconds(3 * 3600).epochSecond)
        assertEquals("1,204 blocked today · lists updated 3 h ago", numbersText(n, now))
    }

    @Test
    fun numbersLeaveOutListsNotDownloadedYet() {
        assertEquals("0 blocked today", numbersText(ProtectNumbers(blockedToday = 0, blockedSites = emptyMap(), listsUpdated = 0), now))
    }
}
