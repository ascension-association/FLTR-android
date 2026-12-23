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
    private val updated = now.minusSeconds(3 * 3600).epochSecond

    @Before fun us() = Locale.setDefault(Locale.US)
    @After fun back() = Locale.setDefault(locale)

    @Test
    fun numbersSayHowManySitesTheListsBlock() {
        assertEquals(
            "1,204 blocked today\n1,234,567 sites on its lists, updated 3 h ago",
            numbersText(ProtectNumbers(blockedToday = 1204, domains = 1_234_567, listsUpdated = updated), now),
        )
    }

    @Test
    fun numbersLeaveOutListsNotDownloadedYet() {
        assertEquals("0 blocked today", numbersText(ProtectNumbers(blockedToday = 0, domains = 0, listsUpdated = 0), now))
    }
}
