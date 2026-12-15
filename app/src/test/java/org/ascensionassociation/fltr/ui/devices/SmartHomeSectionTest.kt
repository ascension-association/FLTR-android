package org.ascensionassociation.fltr.ui.devices

import org.ascensionassociation.fltr.data.BlockEntry
import org.ascensionassociation.fltr.data.SeenDevice
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartHomeSectionTest {
    @Test
    fun blocksOfTheDeviceByDomainNewestFirst() {
        val doorbell = SeenDevice(ip = "192.168.1.30", mac = "68:54:5a:54:01:23", smartHome = true, allowedSites = listOf("nest.com"))
        fun block(time: String, host: String, mac: String? = "68:54:5A:54:01:23", client: String = "fd00::30", list: String = "Smart home lock") =
            BlockEntry(time = time, mac = mac, client = client, host = host, reason = BlockEntry.REASON_BLOCKLIST, list = list, category = "Not its usual sites")
        val entries = listOf(
            block("2026-12-14T10:00:00Z", "fw.ring.com"),
            block("2026-12-14T12:00:00Z", "fw.ring.com"),
            block("2026-12-14T11:00:00Z", "cdn.ring.com", mac = null, client = "192.168.1.30"), // by address
            block("2026-12-14T13:00:00Z", "nest.com"), // allowed since
            block("2026-12-14T14:00:00Z", "tiktok.com", mac = "aa:bb:cc:00:00:50", client = "192.168.1.50"), // another device
            BlockEntry(time = "2026-12-14T15:00:00Z", mac = "68:54:5a:54:01:23", reason = BlockEntry.REASON_BEDTIME),
        )
        val got = blocksOf(doorbell, entries)
        assertEquals(listOf("fw.ring.com" to 2, "cdn.ring.com" to 1), got.map { it.domain to it.count })
        assertEquals("Smart home lock", got[0].list)
    }
}
