package org.ascensionassociation.fltr.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BlockEntryTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun showsIPv4WhenKnown() {
        val e = json.decodeFromString<BlockEntry>(
            """{"time":"2026-12-07T12:00:00Z","client":"fd00::31","client_v4":"192.168.1.31","reason":"blocklist"}""",
        )
        assertEquals("192.168.1.31", e.clientAddress)
        assertEquals("fd00::31", e.client)
    }

    @Test
    fun fallsBackToClient() {
        assertEquals("fd00::32", BlockEntry(time = "t", client = "fd00::32").clientAddress)
        assertEquals("192.168.1.30", BlockEntry(time = "t", client = "192.168.1.30", clientV4 = "").clientAddress)
    }

    @Test
    fun namesDeviceThenIPv4ThenIPv6() {
        val phone = SeenDevice(ip = "192.168.1.31", mac = "aa:bb:cc:00:00:31", deviceName = "Pixel 9")
        val e = BlockEntry(time = "t", client = "fd00::31", mac = "AA:BB:CC:00:00:31", reason = BlockEntry.REASON_CHANGE)
        // The name given in the app, from the appliance, comes first.
        assertEquals("Mom's phone", e.copy(clientName = "Mom's phone").deviceLabel(listOf(phone)))
        // Else the device's own name, matched by MAC address.
        assertEquals("Pixel 9", e.deviceLabel(listOf(phone)))
        // Else its IPv4 address, and its IPv6 address only as a last resort.
        assertEquals("192.168.1.31", e.copy(clientV4 = "192.168.1.31").deviceLabel())
        assertEquals("fd00::31", e.deviceLabel())
        // Without a MAC address, matched by IP address.
        assertEquals("Pixel 9", BlockEntry(time = "t", client = "192.168.1.31").deviceLabel(listOf(phone.copy(mac = null))))
    }
}
