package org.ascensionassociation.fltr.alerts

import org.ascensionassociation.fltr.data.SeenDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewDevicesTest {
    private val router = SeenDevice(ip = "192.168.19.1", mac = "6c:cd:d6:1d:68:2c", router = true)
    private val phone = SeenDevice(ip = "192.168.19.4", mac = "D6:AC:1C:E8:DB:E6")
    private val pc = SeenDevice(ip = "192.168.19.5", mac = "aa:bb:cc:dd:ee:05")
    private val noMac = SeenDevice(ip = "192.168.19.9")

    @Test
    fun firstCheckNotifiesNothingAndRemembersAllButTheRouter() {
        val (new, keys) = ProtectionAlerts.newDevices(listOf(router, phone, pc), known = null)
        assertTrue(new.isEmpty())
        assertEquals(setOf("d6:ac:1c:e8:db:e6", "aa:bb:cc:dd:ee:05"), keys)
    }

    @Test
    fun onlyDevicesNotKnownAreNew() {
        val known = setOf("d6:ac:1c:e8:db:e6")
        val (new, keys) = ProtectionAlerts.newDevices(listOf(router, phone, pc, noMac), known)
        assertEquals(listOf(pc, noMac), new)
        assertEquals(setOf("d6:ac:1c:e8:db:e6", "aa:bb:cc:dd:ee:05", "192.168.19.9"), keys)
    }

    @Test
    fun aDeviceThatLeftAndCameBackIsNewAgain() {
        // Removed from the list (or gone 30 days): it's no longer remembered.
        val (_, keys) = ProtectionAlerts.newDevices(listOf(phone), setOf("d6:ac:1c:e8:db:e6", "aa:bb:cc:dd:ee:05"))
        val (new, _) = ProtectionAlerts.newDevices(listOf(phone, pc), keys)
        assertEquals(listOf(pc), new)
    }
}
