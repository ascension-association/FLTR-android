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
}
