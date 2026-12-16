package org.ascensionassociation.fltr.util

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {

    @Test
    fun uptimes() {
        assertEquals("57m", formatUptime(57 * 60))
        assertEquals("23h 59m", formatUptime(86_399))
        assertEquals("1 day", formatUptime(86_400 + 59 * 60))
        assertEquals("1 day 2h", formatUptime(26 * 3_600 + 30))
        assertEquals("3 days 5h", formatUptime(3 * 86_400 + 5 * 3_600))
    }

    @Test
    fun durations() {
        assertEquals("0m", formatDuration(0))
        assertEquals("0m", formatDuration(-5))
        assertEquals("<1m", formatDuration(30))
        assertEquals("45m", formatDuration(45 * 60))
        assertEquals("2h", formatDuration(7200))
        assertEquals("1h 47m", formatDuration(6420))
        assertEquals("24h", formatDuration(86400))
    }

    @Test
    fun relativeTimes() {
        val now = Instant.parse("2026-11-14T15:00:00Z")
        val utc = ZoneOffset.UTC
        assertEquals("just now", formatRelative(now.minusSeconds(20), now, utc))
        assertEquals("5 min ago", formatRelative(now.minusSeconds(300), now, utc))
        assertEquals("3 h ago", formatRelative(now.minusSeconds(3 * 3600), now, utc))
        assertEquals("yesterday", formatRelative(Instant.parse("2026-11-13T01:00:00Z"), now, utc))
    }

    @Test
    fun userNames() {
        assertTrue(isValidUserName("alice"))
        assertTrue(isValidUserName("kid_2.tablet-1"))
        assertFalse(isValidUserName("Alice Smith"))
        assertFalse(isValidUserName(""))
        assertFalse(isValidUserName("é"))
        assertEquals("Alice", displayName("alice"))
    }

    @Test
    fun deviceValues() {
        assertEquals("192.168.1.23", displayDeviceValue("ip", "192.168.1.23/32"))
        assertEquals("192.168.1.0/28", displayDeviceValue("ip", "192.168.1.0/28"))
        assertTrue(isIpRange("ip", "192.168.1.0/28"))
        assertFalse(isIpRange("ip", "192.168.1.23/32"))
        assertFalse(isIpRange("mac", "aa:bb:cc:dd:ee:ff"))
    }

    @Test
    fun sharedDeviceNames() {
        assertEquals("Living_room_TV", sharedUserName("  Living room  TV "))
        assertEquals("Moms_iPad", sharedUserName("Mom's iPad"))
        assertEquals("", sharedUserName("📺"))
        assertEquals(32, sharedUserName("a".repeat(40)).length)
        assertEquals("Living room TV", displayName("Living_room_TV"))
        assertEquals("Ben", displayName("ben"))
    }
}
