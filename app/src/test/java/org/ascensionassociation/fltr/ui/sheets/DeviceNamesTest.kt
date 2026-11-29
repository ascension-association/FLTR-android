package org.ascensionassociation.fltr.ui.sheets

import org.ascensionassociation.fltr.data.DeviceBody
import org.ascensionassociation.fltr.data.SeenDevice
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceNamesTest {

    private val ipad = SeenDevice(ip = "192.168.1.20", mac = "aa:bb:cc:dd:ee:01", name = "Alice's iPad")
    private val phone = SeenDevice(ip = "192.168.1.21", mac = "aa:bb:cc:dd:ee:02")
    private val seen = listOf(ipad, phone)

    @Test
    fun savesOnlyNewOrChangedNamesForSelectedDevices() {
        val manual = DeviceBody("ip", "192.168.1.50")
        val selected = listOf(ipad.toBody(), phone.toBody(), manual)
        val names = mapOf(
            ipad.toBody() to "Alice's iPad",          // unchanged: skip
            phone.toBody() to "  Bob's phone  ",      // new: trimmed
            manual to "   ",                          // blank: skip
            DeviceBody("mac", "ff:ff:ff:ff:ff:ff") to "Not selected",
        )
        assertEquals(mapOf(phone.toBody() to "Bob's phone"), namesToSave(seen, selected, names))
    }

    @Test
    fun renamingASeenDeviceIsSaved() {
        val names = mapOf(ipad.toBody() to "Alice's tablet")
        assertEquals(names, namesToSave(seen, listOf(ipad.toBody()), names))
    }

    @Test
    fun manualDevicesAreNamedByTheirAddress() {
        val manual = DeviceBody("mac", "11:22:33:44:55:66")
        assertEquals(mapOf(manual to "TV"), namesToSave(seen, listOf(manual), mapOf(manual to "TV")))
    }

    @Test
    fun aSeenDeviceAddedByIpKeepsItsUnchangedName() {
        val byIp = ipad.toBody(preferMac = false)
        assertEquals(emptyMap<DeviceBody, String>(), namesToSave(seen, listOf(byIp), mapOf(byIp to "Alice's iPad")))
    }

    @Test
    fun typedNamesAreCleaned() {
        assertEquals("ab", cleanDeviceName("a\nb"))
        assertEquals(MAX_DEVICE_NAME, cleanDeviceName("x".repeat(100)).length)
    }
}
