package org.ascensionassociation.fltr.ui.activity

import java.time.ZoneId
import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.FltrUser
import org.ascensionassociation.fltr.data.ProtectionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AlertFeedTest {
    private val phoenix = ZoneId.of("America/Phoenix")

    private fun bedtime(time: String, user: String) =
        BlockEntry(time = time, user = user, reason = BlockEntry.REASON_BEDTIME)

    @Test
    fun sameBlocksAreOneAlertPerDayWithACount() {
        fun doh(time: String, mac: String = "aa:bb:cc:00:00:09") = BlockEntry(
            time = time, mac = mac, client = "192.168.1.9", host = "doh.cox.net",
            reason = BlockEntry.REASON_BLOCKLIST, list = "FLTR's own list",
        )
        val blocks = listOf(
            doh("2026-12-02T16:00:00Z"),
            doh("2026-12-02T18:30:00Z"),
            doh("2026-12-02T17:00:00Z"),
            doh("2026-12-02T17:05:00Z", mac = "aa:bb:cc:00:00:10"), // another device
            doh("2026-12-03T16:00:00Z"), // the next day
            BlockEntry(time = "2026-12-02T17:10:00Z", reason = BlockEntry.REASON_CHANGE, detail = "a"),
            BlockEntry(time = "2026-12-02T17:11:00Z", reason = BlockEntry.REASON_CHANGE, detail = "a"),
        )
        val feed = alertFeed(blocks, emptyList(), phoenix).filterIsInstance<AlertItem.Block>()
        assertEquals(5, feed.size)
        val rolled = feed.single { it.count == 3 }
        assertEquals("2026-12-02T18:30:00Z", rolled.entry.time) // the newest stands for them
        assertEquals(listOf(1, 1, 1, 1), feed.filter { it !== rolled }.map { it.count }) // changes stay apart
    }

    @Test
    fun bedtimeTriesAreOneAlertPerPersonPerNight() {
        val blocks = listOf(
            bedtime("2026-12-02T08:30:00Z", "ben"), // 1:30 AM Phoenix
            bedtime("2026-12-02T06:15:00Z", "ben"), // 11:15 PM the evening before
            bedtime("2026-12-02T06:45:00Z", "ann"),
            bedtime("2026-12-03T06:15:00Z", "ben"), // the next night
            BlockEntry(time = "2026-12-02T07:00:00Z", user = "ben", reason = BlockEntry.REASON_BLOCKLIST),
        )
        val feed = alertFeed(blocks, emptyList(), phoenix)
        assertEquals(4, feed.size)
        val night = feed.filterIsInstance<AlertItem.Bedtime>().single { it.entries.size == 2 }
        assertEquals("ben", night.entries.first().user)
        assertEquals("2026-12-02T06:15:00Z", night.from.toString())
        assertEquals("2026-12-02T08:30:00Z", night.time.toString())
        assertEquals(3, feed.filterIsInstance<AlertItem.Bedtime>().size)
    }

    @Test
    fun lateNightOffersABedtimeOnlyWithoutOne() {
        val users = listOf(FltrUser(name = "ben"), FltrUser(name = "ann", bedtime = org.ascensionassociation.fltr.data.Bedtime.DEFAULT))
        val action = bedtimeAction(users) {}
        fun night(user: String?) = ProtectionEvent(id = 1, kind = ProtectionEvent.KIND_NIGHT, user = user)
        assertNotNull(action(night("ben")))
        assertNull(action(night("ann")))
        assertNull(action(night(null))) // an older appliance doesn't say who
        assertNull(action(ProtectionEvent(id = 2, kind = ProtectionEvent.KIND_OFFLINE, user = "ben")))
    }

    @Test
    fun alertKinds() {
        fun block(reason: String, category: String? = null) =
            AlertItem.Block(BlockEntry(time = "2026-12-16T20:00:00Z", reason = reason, category = category), 0)
        assertEquals("Adult content", alertKind(block(BlockEntry.REASON_BLOCKLIST, "Adult content")))
        assertEquals("Blocked sites", alertKind(block(BlockEntry.REASON_BLOCKLIST)))
        assertEquals("Screen time", alertKind(block(BlockEntry.REASON_ALLOWANCE)))
        assertEquals("Screen time", alertKind(block(BlockEntry.REASON_BEDTIME)))
        assertEquals("Settings changes", alertKind(block(BlockEntry.REASON_CHANGE)))
        assertEquals("Allowed sites", alertKind(block(BlockEntry.REASON_ALLOWED)))
        assertEquals("Blocked apps", alertKind(block(BlockEntry.REASON_RULE)))
        assertEquals("FLTR alerts", alertKind(AlertItem.Event(ProtectionEvent(id = 1, kind = ProtectionEvent.KIND_OFFLINE))))
    }

    @Test
    fun triesAreBlocksAMinuteApart() {
        fun t(s: String) = java.time.Instant.parse("2026-12-16T$s:00Z")
        // 20:00 over IPv4 and IPv6 is one try; then 20:30 and 21:15.
        val tries = attempts(listOf(t("20:30"), t("20:00"), java.time.Instant.parse("2026-12-16T20:00:20Z"), t("21:15")))
        assertEquals(listOf(t("21:15"), t("20:30"), java.time.Instant.parse("2026-12-16T20:00:20Z")), tries)
    }
}
